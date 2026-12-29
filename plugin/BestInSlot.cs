using System;
using System.Collections.Concurrent;
using System.Collections.Generic;
using System.Linq;
using System.Net.Http;
using System.Text.Json;
using System.Threading.Tasks;
using Sheets = Lumina.Excel.Sheets;

namespace PartyBell;

internal sealed record BisSlot(int Slot, string Name, int Level, uint Icon, bool Done, IReadOnlyList<BisMeld> Now, IReadOnlyList<BisMeld> Bis, IReadOnlyList<BisStat> Relic, double Gain, string Held, IReadOnlyList<BisCost> Cost);

internal sealed record BisItem(string Name, uint Icon);

internal sealed record BisStat(string Name, int Value);

internal sealed record BisPlan(int Slot, string Name, int Level, uint Icon, IReadOnlyList<BisMeld> Now, IReadOnlyList<BisMeld> Bis);

internal sealed record BisView(string Name, IReadOnlyList<BisSlot> Slots, BisItem? Food, double Gcd, IReadOnlyList<BisStat> Stats, double Gain, IReadOnlyList<BisNeed> Needs);

// Keeps a best in slot set per job and compares it with what is equipped.
internal sealed class BestInSlot(Configuration config)
{
    private const string WrongJob = "wrong job";
    private const string Pick = "pick";
    private const string HqSuffix = " (HQ)";
    private const string NqSuffix = " (NQ)";
    private static readonly TimeSpan Retry = TimeSpan.FromMinutes(1);
    private static readonly int[] Rings = [11, 12];
    private static readonly Dictionary<int, BisPiece> NoSet = [];

    private readonly ConcurrentDictionary<string, GearSet> sets = new();
    private readonly ConcurrentDictionary<string, DateTime> loading = new();
    private readonly ConcurrentDictionary<string, bool> failed = new();
    private readonly ConcurrentDictionary<string, GearSet> picks = new();

    public async Task<(string? Reason, IReadOnlyList<BisChoice> Choices)> Link(string link)
    {
        var job = await Services.Framework.RunOnFrameworkThread(() => Services.PlayerState.IsLoaded ? Services.PlayerState.ClassJob.RowId : 0);
        if (job == 0)
            return (Reason.NotReady, []);
        if (link.Trim().Length == 0)
        {
            await Save(job, null);
            return (null, []);
        }
        if (GearSets.Key(link) is not { } id)
            return (Reason.Invalid, []);
        var set = picks.TryRemove(id, out var picked) ? sets[id] = picked : await Load(id);
        if (set == null)
            return (Reason.NotFound, []);
        if (set.Choices.Count > 0)
        {
            var options = set.Choices.Where(c => c.Set.Job == job).ToList();
            if (options.Count == 0)
                return (WrongJob, []);
            if (options.Count == 1)
            {
                sets[options[0].Choice.Link] = options[0].Set;
                await Save(job, options[0].Choice.Link);
                return (null, []);
            }
            picks.Clear();
            foreach (var (choice, choiceSet) in options)
                picks[choice.Link] = choiceSet;
            return (Pick, options.Select(c => c.Choice).ToList());
        }
        if (set.Job != job)
            return (WrongJob, []);
        await Save(job, id);
        return (null, []);
    }

    public string Message()
    {
        if (!Services.PlayerState.IsLoaded)
            return Messages.Bis(null, null);
        if (!config.BestInSlot.TryGetValue(Services.PlayerState.ClassJob.RowId, out var id))
            return Messages.Bis(null, null, false, Plan(NoSet));
        if (sets.TryGetValue(id, out var set))
            return Messages.Bis(GearSets.Link(id), View(set), false, Plan(Placed(set.Slots, Gear.Ids())));
        if (DateTime.UtcNow >= loading.GetValueOrDefault(id))
            _ = Load(id);
        return Messages.Bis(GearSets.Link(id), null, failed.ContainsKey(id));
    }

    // The pieces of the current job's set by the slot they belong in, none without a set, null while the set is not read. Runs on the game thread.
    public IReadOnlyDictionary<int, BisPiece>? Wanted()
    {
        if (!Services.PlayerState.IsLoaded)
            return null;
        if (!config.BestInSlot.TryGetValue(Services.PlayerState.ClassJob.RowId, out var id))
            return NoSet;
        return sets.TryGetValue(id, out var set) ? Placed(set.Slots, Gear.Ids()) : null;
    }

    public async Task<bool> Ready()
    {
        var id = await Services.Framework.RunOnFrameworkThread(() => Services.PlayerState.IsLoaded ? config.BestInSlot.GetValueOrDefault(Services.PlayerState.ClassJob.RowId) : null);
        return id == null || sets.ContainsKey(id) || await Load(id) != null;
    }

    private async Task<GearSet?> Load(string id)
    {
        loading[id] = DateTime.UtcNow + Retry;
        try
        {
            if (await GearSets.Fetch(id) is { } set)
            {
                failed.TryRemove(id, out _);
                return sets[id] = set;
            }
        }
        catch (Exception e) when (e is HttpRequestException or TaskCanceledException or JsonException or KeyNotFoundException or InvalidOperationException or FormatException)
        {
            Services.Log.Warning(e, "Could not read the best in slot set.");
        }
        failed[id] = true;
        return null;
    }

    private Task Save(uint job, string? id) => Services.Framework.RunOnFrameworkThread(() => config.SetBestInSlot(job, id));

    private static List<BisPlan> Plan(IReadOnlyDictionary<int, BisPiece> wanted)
    {
        var items = Services.DataManager.GetExcelSheet<Sheets.Item>();
        var equipped = Gear.Ids();
        var melded = Gear.Melded();
        var names = Melds.Names;
        var plan = new List<BisPlan>();
        foreach (var (slot, picks) in Loose.Picks(wanted).OrderBy(p => p.Key))
        {
            if (items.GetRowOrDefault(equipped[slot]) is { } item)
            {
                var now = melded.GetValueOrDefault(slot) ?? [];
                plan.Add(new BisPlan(slot, item.Name.ExtractText(), (int)item.LevelItem.RowId, item.Icon, Named(now, names), Named(now.Concat(picks), names)));
            }
        }
        return plan;
    }

    private static BisView View(GearSet set)
    {
        var items = Services.DataManager.GetExcelSheet<Sheets.Item>();
        var equipped = Gear.Ids();
        var melded = Gear.Melded();
        var high = Gear.HighQuality();
        var names = Melds.Names;
        var worn = Gear.Stats();
        var now = Damage.Estimate(worn.Values);
        var full = new Dictionary<int, PieceStats>(worn);
        var stash = new Stash([.. Bags.Carried(), .. Storage.Items()]);
        var slots = new List<BisSlot>();
        var pricing = new Pricing(Shops.Recipe, item => (int)Currencies.Count(item));
        var needs = new Dictionary<uint, int>();
        foreach (var (slot, piece) in Placed(set.Slots, equipped).OrderBy(s => s.Key))
        {
            if (items.GetRowOrDefault(piece.Item) is { } item)
            {
                var stats = Stats(slot, piece, item);
                full[slot] = stats;
                var swapped = new Dictionary<int, PieceStats>(worn) { [slot] = stats };
                var wearing = equipped.GetValueOrDefault(slot) == piece.Item;
                var current = wearing ? Named(melded.GetValueOrDefault(slot) ?? [], names) : [];
                var quality = !item.CanBeHq || high.Contains(slot) != piece.Nq;
                var name = item.Name.ExtractText() + (wearing && !quality ? piece.Nq ? NqSuffix : HqSuffix : "");
                var relic = piece.Relic.Select(r => new BisStat(ItemStats.Name(r.Key), r.Value)).ToList();
                var held = wearing && quality ? Place.None : stash.Take(slot, piece, item);
                var cost = wearing || held != Place.None ? [] : pricing.Of(piece.Item);
                foreach (var (currency, count) in cost)
                    needs[currency] = needs.GetValueOrDefault(currency) + count;
                slots.Add(new BisSlot(slot, name, (int)item.LevelItem.RowId, item.Icon, wearing && quality, current, Named(piece.Melds, names), relic, Damage.Gain(now, Damage.Estimate(swapped.Values)), held, Shops.Named(cost)));
            }
        }
        var food = items.GetRowOrDefault(set.Food) is { } meal ? new BisItem(meal.Name.ExtractText(), meal.Icon) : null;
        return new BisView(set.Name, slots, food, CurrentStats.Gcd(), CurrentStats.Read(), Damage.Gain(now, Damage.Estimate(full.Values)), Shops.Needs(needs));
    }

    private static PieceStats Stats(int slot, BisPiece piece, Sheets.Item item)
    {
        var high = item.CanBeHq && !piece.Nq;
        var meldStats = Melds.Stats;
        var melds = piece.Melds.Where(meldStats.ContainsKey).Select(id => (meldStats[id].Param, meldStats[id].Value));
        var totals = ItemStats.Totals(item, high, melds);
        foreach (var (param, value) in piece.Relic)
            totals[param] = totals.GetValueOrDefault(param) + value;
        return new PieceStats(totals, slot == 0 ? ItemStats.WeaponDamage(item, high) : 0);
    }

    private static Dictionary<int, BisPiece> Placed(IReadOnlyDictionary<int, BisPiece> slots, IReadOnlyDictionary<int, uint> equipped)
    {
        var placed = slots.Where(s => !Rings.Contains(s.Key)).ToDictionary();
        var rings = Rings.Where(slots.ContainsKey).Select(r => slots[r]).ToList();
        var open = new List<int>();
        foreach (var ring in Rings)
        {
            if (rings.Find(r => r.Item == equipped.GetValueOrDefault(ring)) is { } worn)
            {
                rings.Remove(worn);
                placed[ring] = worn;
            }
            else
                open.Add(ring);
        }
        foreach (var (ring, item) in open.Zip(rings))
            placed[ring] = item;
        return placed;
    }

    private static List<BisMeld> Named(IEnumerable<uint> ids, Dictionary<uint, BisMeld> names) =>
        ids.Where(names.ContainsKey).Select(id => names[id]).ToList();
}
