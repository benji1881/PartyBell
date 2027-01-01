using System;
using System.Collections.Generic;
using System.Linq;
using System.Threading;
using System.Threading.Tasks;
using Dalamud.Game.ClientState.Conditions;
using Sheets = Lumina.Excel.Sheets;
using static PartyBell.Frames;

namespace PartyBell;

internal sealed class MateriaResult
{
    public int Count;
    public int Skipped;
    public int Pieces;
    public bool Closest;
}

// Extracts and melds materia for a phone, one request at a time.
internal sealed class Materia(Configuration config, BestInSlot bis, Feed feed)
{
    private const int NoSlot = -1;
    private static readonly TimeSpan Step = TimeSpan.FromSeconds(5);
    private static readonly TimeSpan Work = TimeSpan.FromSeconds(10);
    private static readonly TimeSpan Pause = TimeSpan.FromMilliseconds(400);
    private static readonly TimeSpan Retry = TimeSpan.FromSeconds(2);
    private const int Tries = 3;

    private int running;
    private CancellationTokenSource? stopping;
    private volatile bool owned;
    private volatile bool crafters = true;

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

    // Melds into the pieces already worn, guaranteed slots only: what the best in slot set wants, and on other pieces whatever adds the most damage.
    public Task<string?> Meld(MateriaResult result, MeldRequest request, bool owner = false) => Run(async () =>
    {
        var stop = (stopping = new CancellationTokenSource()).Token;
        Publish(true, false);
        try
        {
            var reason = await MeldAll(result, request, stop);
            return reason == Reason.Failed && result.Count > 0 ? null : reason;
        }
        catch (OperationCanceledException)
        {
            return Reason.Stopped;
        }
        finally
        {
            stopping = null;
            feed.Broadcast(Messages.Melding(NoSlot));
            Publish(false, false);
            await Game(MeldWindow.Close);
            result.Skipped = await Game(() => Pending().Count);
        }
    }, owner);

    public bool Stop()
    {
        var run = stopping;
        run?.Cancel();
        return run != null;
    }

    private uint Town(uint asked)
    {
        var character = Services.PlayerState.ContentId;
        var kept = config.MelderTowns.GetValueOrDefault(character);
        if (owned)
            return kept;
        if (kept != asked)
            config.SetMelderTown(character, asked);
        return asked;
    }

    private void Publish(bool on, bool travelling)
    {
        feed.SetMeldRun(Messages.MeldRun(on, travelling));
    }

    private async Task<string?> MeldAll(MateriaResult result, MeldRequest request, CancellationToken stop)
    {
        var town = await Game(() => Town(request.Town));
        if (await Game(GameState.Busy))
            return Reason.NotReady;
        crafters = request.Crafters;
        var fixes = await Game(() => Fixes(request.Fix));
        if (await Game(() => fixes.All(Alone) ? null : MelderTrip.Blocked(request.Travel)) is { } blocked)
            return blocked;
        if (await Retrieve(fixes, stop) is { } stuck)
            return stuck;
        if (await Game(() => Next(true) ?? Next(false)) == null)
            return Reason.Nothing;
        if (await Game(() => Next(true)) != null)
        {
            await Game(MeldWindow.Show);
            if (await Attach(true, result, stop) is { } failed)
                return failed;
            await Game(MeldWindow.Close);
        }
        var left = await Game(() => MeldPlan.Held(Pending().Where(m => !m.Alone), m => m.Materia, MeldWindow.Held));
        if (left.Count == 0)
            return null;
        result.Pieces = left.Select(m => m.Slot).Distinct().Count();
        await Until(() => !GameState.Busy(), Step, stop);
        return await Game(() => MelderTrip.Blocked(request.Travel))
            ?? await MelderTrip.Go(left, town, result, travelling => Publish(true, travelling), stop)
            ?? await Attach(false, result, stop);
    }

    private async Task<string?> Attach(bool alone, MateriaResult result, CancellationToken stop)
    {
        if (!await Until(() => MeldWindow.Settled, Step, stop))
            return Reason.NoWindow;
        if (!await Game(() => MeldWindow.OnEquipped))
        {
            await Game(MeldWindow.ShowEquipped);
            if (!await Until(() => MeldWindow.OnEquipped, Step, stop))
                return Reason.Failed;
        }
        await Task.Delay(Pause, stop);
        while (await Game(() => Next(alone)) is { } meld)
        {
            if (!alone && !await Game(() => MelderFees.Covered(meld)))
                return Reason.NoGil;
            feed.Broadcast(Messages.Melding(meld.Slot));
            if (!await Attach(meld, stop))
                return Reason.Failed;
            result.Count++;
            await Game(() => feed.SetBis(bis.Message()));
        }
        return null;
    }

    private static async Task<bool> Attach(Meld meld, CancellationToken stop)
    {
        var before = await Game(() => Melded(meld.Slot));
        if (!await Until(() => MeldWindow.Settled && !Working(), Work, stop))
            return await Stalled("waiting for the melding window", meld);
        var confirmed = false;
        for (var tries = 0; tries < Tries && !confirmed; tries++)
        {
            await Game(MeldWindow.Dismiss);
            if (!await Until(() => MeldWindow.Settled && !MeldWindow.Asking, Step, stop))
                return await Stalled("closing the meld dialog", meld);
            await Task.Delay(Pause, stop);
            if (!await Picked(() => MeldWindow.PickPiece(meld), () => MeldWindow.Settled && MeldWindow.PiecePicked(meld), stop))
                return await Stalled("picking the piece", meld);
            await Task.Delay(Pause, stop);
            if (!await Picked(() => MeldWindow.PickMateria(meld), () => MeldWindow.Asking && MeldWindow.MateriaPicked(meld), stop))
                return await Stalled("picking the materia", meld);
            await Task.Delay(Pause, stop);
            confirmed = await Until(() => MeldWindow.Confirm(meld), Retry, stop);
        }
        if (!confirmed)
            return await Stalled("confirming the meld", meld);
        var accepted = false;
        var done = await Until(() =>
        {
            accepted = accepted || MeldWindow.Accept();
            return Melded(meld.Slot) > before && !Working();
        }, Work, stop);
        if (!done)
            return await Stalled("waiting for the meld", meld);
        if (await Game(() => Gear.Melded().GetValueOrDefault(meld.Slot)?.LastOrDefault()) != meld.Materia)
            return await Stalled("checking the melded materia", meld);
        if (!await Until(() => MeldWindow.Settled && !MeldWindow.Asking, Step, stop))
            return await Stalled("waiting for the melding window to settle", meld);
        await Task.Delay(Pause, stop);
        return true;
    }

    private static async Task<bool> Picked(Func<bool> pick, Func<bool> picked, CancellationToken stop)
    {
        for (var tries = 0; tries < Tries; tries++)
        {
            if (await Game(() => picked() || pick()) && await Until(picked, Retry, stop))
                return true;
        }
        return false;
    }

    private static async Task<bool> Stalled(string step, Meld meld)
    {
        Services.Log.Warning("Melding stopped while {Step}, gear slot {Slot}, materia {Materia}, window {Window}.", step, meld.Slot, meld.Materia, await Game(() => MeldWindow.Seen(meld)));
        return false;
    }

    // Takes materia out of a worn best in slot piece, from the last one melded down to the first that the set does not meld there.
    private async Task<string?> Retrieve(IReadOnlyList<int> slots, CancellationToken stop)
    {
        if (slots.Count == 0)
            return null;
        try
        {
            await Game(RetrieveWindow.Show);
            if (!await Until(() => RetrieveWindow.Shown, Step, stop))
                return Reason.NoWindow;
            foreach (var slot in slots)
            {
                feed.Broadcast(Messages.Melding(slot));
                if (await Retrieve(slot, stop) is { } stuck)
                    return stuck;
            }
            return null;
        }
        finally
        {
            await Game(RetrieveWindow.Close);
        }
    }

    private async Task<string?> Retrieve(int slot, CancellationToken stop)
    {
        while (await Game(() => Pulls(slot)) > 0)
        {
            if (await Game(() => ExtractWindow.BagsFull))
                return Reason.BagsFull;
            var before = await Game(() => Melded(slot));
            await Game(() => RetrieveWindow.Open(slot));
            if (!await Until(() => RetrieveWindow.Listed(slot), Step, stop))
                return Reason.NoWindow;
            await Task.Delay(Pause, stop);
            if (!await Game(() => RetrieveWindow.Pick(slot)))
                return Reason.NoRetrieval;
            if (!await Until(() => RetrieveWindow.Asking, Step, stop))
                return Reason.NoWindow;
            await Task.Delay(Pause, stop);
            if (!await Game(RetrieveWindow.Begin) || !await Until(() => Melded(slot) < before && !Working(), Work, stop))
                return Reason.Failed;
            await Task.Delay(Pause, stop);
        }
        return null;
    }

    private List<int> Fixes(int fix) =>
        (bis.Wanted()?.Keys ?? []).Where(slot => (fix == MeldRequest.AllFix || slot == fix) && Pulls(slot) > 0).Order().ToList();

    private int Pulls(int slot) =>
        bis.Wanted()?.GetValueOrDefault(slot) is { } piece && Gear.Ids().GetValueOrDefault(slot) == piece.Item
            ? MeldPlan.Pulls(piece.Melds, Gear.Melded().GetValueOrDefault(slot) ?? [])
            : 0;

    private bool Alone(int slot) => Services.DataManager.GetExcelSheet<Sheets.Item>().GetRowOrDefault(Gear.Ids().GetValueOrDefault(slot)) is { } item && Alone(item);

    private bool Alone(Sheets.Item item) => crafters && MeldPlan.Alone(MeldWindow.Unlocked, Crafter.Level(), item.LevelEquip);

    private static bool Working() => Services.Condition[ConditionFlag.MeldingMateria] || Services.Condition[ConditionFlag.Occupied39];

    private static int Melded(int slot) => Gear.Melded().GetValueOrDefault(slot)?.Count ?? 0;

    private Meld? Next(bool alone) => Pending().FirstOrDefault(m => m.Alone == alone && MeldWindow.Has(m.Materia));

    // Every meld still to do on a worn piece that has a free guaranteed slot.
    private List<Meld> Pending()
    {
        var pending = new List<Meld>();
        if (bis.Wanted() is not { } wanted)
            return pending;
        var items = Services.DataManager.GetExcelSheet<Sheets.Item>();
        var equipped = Gear.Ids();
        var melded = Gear.Melded();
        var loose = Loose.Picks(wanted);
        foreach (var (slot, id) in equipped.OrderBy(e => e.Key))
        {
            if (items.GetRowOrDefault(id) is not { } item)
                continue;
            var left = wanted.GetValueOrDefault(slot) is { } piece && piece.Item == id
                ? MeldPlan.Left(piece.Melds, melded.GetValueOrDefault(slot) ?? [], item.MateriaSlotCount)
                : loose.GetValueOrDefault(slot) ?? [];
            var alone = Alone(item);
            pending.AddRange(left.Select(materia => new Meld(slot, id, materia, alone)));
        }
        return pending;
    }

    private async Task<string?> Run(Func<Task<string?>> job, bool owner = false)
    {
        if (Interlocked.Exchange(ref running, 1) == 1)
            return Reason.Busy;
        owned = owner;
        try
        {
            return await job();
        }
        finally
        {
            Volatile.Write(ref running, 0);
        }
    }
}
