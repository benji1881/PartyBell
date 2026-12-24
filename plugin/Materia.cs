using System;
using System.Collections.Generic;
using System.Linq;
using System.Threading;
using System.Threading.Tasks;
using Dalamud.Game.ClientState.Conditions;
using Sheets = Lumina.Excel.Sheets;

namespace PartyBell;

internal sealed class MateriaResult
{
    public int Count;
    public int Skipped;
}

// Extracts and melds materia for a phone, one request at a time.
internal sealed class Materia(Configuration config, BestInSlot bis)
{
    private static readonly TimeSpan Step = TimeSpan.FromSeconds(5);
    private static readonly TimeSpan Work = TimeSpan.FromSeconds(10);
    private static readonly TimeSpan Interval = TimeSpan.FromMilliseconds(100);
    private static readonly TimeSpan Pause = TimeSpan.FromMilliseconds(400);

    private int running;

    // Extracts from every equipped piece that is fully spiritbound.
    public Task<string?> Extract(MateriaResult result) => Run(async () =>
    {
        var blocked = await Game(() => GameState.Busy() ? Reason.NotReady : !ExtractWindow.Unlocked ? Reason.Locked : Gear.Bonded() == 0 ? Reason.Nothing : null);
        if (blocked != null)
            return blocked;
        try
        {
            await Game(ExtractWindow.Show);
            if (!await Until(() => ExtractWindow.Settled, Step))
                return Reason.NoWindow;
            if (!await Game(() => ExtractWindow.OnEquipped))
            {
                await Game(ExtractWindow.ShowEquipped);
                if (!await Until(() => ExtractWindow.OnEquipped, Step))
                    return Reason.Failed;
            }
            await Task.Delay(Pause);
            for (var left = await Game(Gear.Bonded); left > 0; left--)
            {
                if (await Game(() => ExtractWindow.BagsFull))
                    return Reason.BagsFull;
                var before = await Game(Gear.Bonded);
                if (before == 0)
                    break;
                if (!await Game(ExtractWindow.Extract))
                    return Reason.Failed;
                var confirmed = false;
                var done = await Until(() =>
                {
                    confirmed = confirmed || ExtractWindow.Confirm();
                    return Gear.Bonded() < before;
                }, Work);
                if (!done)
                    return Reason.Failed;
                result.Count++;
                if (!await Until(() => ExtractWindow.Settled && !Services.Condition[ConditionFlag.Occupied39], Work))
                    return Reason.Failed;
                await Task.Delay(Pause);
            }
            return null;
        }
        finally
        {
            await Game(ExtractWindow.Close);
        }
    });

    // Melds the materia the best in slot set still wants into the pieces already worn, guaranteed slots only.
    public Task<string?> Meld(MateriaResult result, Action<int> melding, Action attached) => Run(async () =>
    {
        var blocked = await Game(() => GameState.Busy() ? Reason.NotReady : !MeldWindow.Unlocked ? Reason.Locked : null);
        if (blocked != null)
            return blocked;
        if (await Game(Next) == null)
        {
            result.Skipped = await Game(() => Pending().Count);
            return Reason.Nothing;
        }
        try
        {
            await Game(MeldWindow.Show);
            if (!await Until(() => MeldWindow.Settled, Step))
                return Reason.NoWindow;
            if (!await Game(() => MeldWindow.OnEquipped))
            {
                await Game(MeldWindow.ShowEquipped);
                if (!await Until(() => MeldWindow.OnEquipped, Step))
                    return Reason.Failed;
            }
            await Task.Delay(Pause);
            while (await Game(Next) is { } meld)
            {
                melding(meld.Slot);
                if (!await Attach(meld))
                    return result.Count > 0 ? null : Reason.Failed;
                result.Count++;
                await Game(attached);
            }
            return null;
        }
        finally
        {
            await Game(MeldWindow.Close);
            result.Skipped = await Game(() => Pending().Count);
        }
    });

    private static async Task<bool> Attach(Meld meld)
    {
        var before = await Game(() => Melded(meld.Slot));
        if (!await Game(() => MeldWindow.PickPiece(meld)) || !await Until(() => MeldWindow.Settled && MeldWindow.PiecePicked(meld), Step))
            return false;
        await Task.Delay(Pause);
        if (!await Game(() => MeldWindow.PickMateria(meld)) || !await Until(() => MeldWindow.Asking && MeldWindow.MateriaPicked(meld), Step))
            return false;
        await Task.Delay(Pause);
        if (!await Game(() => MeldWindow.Confirm(meld)))
            return false;
        if (!await Until(() => Melded(meld.Slot) > before && !Services.Condition[ConditionFlag.MeldingMateria], Work))
            return false;
        if (!await Until(() => MeldWindow.Settled && !MeldWindow.Asking, Step))
            return false;
        await Task.Delay(Pause);
        return true;
    }

    private static int Melded(int slot) => Gear.Melded().GetValueOrDefault(slot)?.Count ?? 0;

    private Meld? Next() => Pending().FirstOrDefault(m => MeldWindow.Has(m.Materia));

    // Every meld the set still wants on a worn piece that has a free guaranteed slot.
    private List<Meld> Pending()
    {
        var pending = new List<Meld>();
        if (bis.Wanted() is not { } wanted)
            return pending;
        var items = Services.DataManager.GetExcelSheet<Sheets.Item>();
        var equipped = Gear.Ids();
        var melded = Gear.Melded();
        foreach (var (slot, piece) in wanted.OrderBy(w => w.Key))
        {
            if (equipped.GetValueOrDefault(slot) != piece.Item || items.GetRowOrDefault(piece.Item) is not { } item)
                continue;
            var now = melded.GetValueOrDefault(slot) ?? [];
            var left = piece.Melds.ToList();
            if (now.Any(id => !left.Remove(id)))
                continue;
            pending.AddRange(left.Take(Math.Max(0, item.MateriaSlotCount - now.Count)).Select(id => new Meld(slot, piece.Item, id)));
        }
        return pending;
    }

    private async Task<string?> Run(Func<Task<string?>> job)
    {
        if (!config.AllowPhoneMateria)
            return Reason.Disabled;
        if (Interlocked.Exchange(ref running, 1) == 1)
            return Reason.Busy;
        try
        {
            return await job();
        }
        finally
        {
            Volatile.Write(ref running, 0);
        }
    }

    private static Task<T> Game<T>(Func<T> read) => Services.Framework.RunOnFrameworkThread(read);

    private static Task Game(Action act) => Services.Framework.RunOnFrameworkThread(act);

    private static async Task<bool> Until(Func<bool> done, TimeSpan limit)
    {
        for (var until = DateTime.UtcNow + limit; ; await Task.Delay(Interval))
        {
            if (await Game(done))
                return true;
            if (DateTime.UtcNow >= until)
                return false;
        }
    }
}
