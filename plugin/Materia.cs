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

    private int running;
    private CancellationTokenSource? stopping;
    private volatile bool away;
    private volatile bool owned;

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

    public void Enforce()
    {
        if (!owned && (!config.AllowPhoneMateria || (away && !config.AllowPhoneTravel)))
            Stop();
    }

    private void Publish(bool on, bool travelling)
    {
        away = travelling;
        feed.SetMeldRun(Messages.MeldRun(on, travelling));
    }

    private async Task<string?> MeldAll(MateriaResult result, MeldRequest request, CancellationToken stop)
    {
        if (await Game(GameState.Busy))
            return Reason.NotReady;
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
        return await Game(() => MelderTrip.Blocked(request.Travel && (owned || config.AllowPhoneTravel)))
            ?? await MelderTrip.Go(left, request.Town, result, travelling => Publish(true, travelling), stop)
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
        if (!await Game(() => MeldWindow.PickPiece(meld)) || !await Until(() => MeldWindow.Settled && MeldWindow.PiecePicked(meld), Step, stop))
            return false;
        await Task.Delay(Pause, stop);
        if (!await Game(() => MeldWindow.PickMateria(meld)) || !await Until(() => MeldWindow.Asking && MeldWindow.MateriaPicked(meld), Step, stop))
            return false;
        await Task.Delay(Pause, stop);
        if (!await Game(() => MeldWindow.Confirm(meld)))
            return false;
        var accepted = false;
        var done = await Until(() =>
        {
            accepted = accepted || MeldWindow.Accept();
            return Melded(meld.Slot) > before && !Services.Condition[ConditionFlag.MeldingMateria];
        }, Work, stop);
        if (!done || !await Until(() => MeldWindow.Settled && !MeldWindow.Asking, Step, stop))
            return false;
        await Task.Delay(Pause, stop);
        return true;
    }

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
        var unlocked = MeldWindow.Unlocked;
        var crafter = Crafter.Level();
        foreach (var (slot, id) in equipped.OrderBy(e => e.Key))
        {
            if (items.GetRowOrDefault(id) is not { } item)
                continue;
            var left = wanted.GetValueOrDefault(slot) is { } piece && piece.Item == id
                ? MeldPlan.Left(piece.Melds, melded.GetValueOrDefault(slot) ?? [], item.MateriaSlotCount)
                : loose.GetValueOrDefault(slot) ?? [];
            var alone = MeldPlan.Alone(unlocked, crafter, item.LevelEquip);
            pending.AddRange(left.Select(materia => new Meld(slot, id, materia, alone)));
        }
        return pending;
    }

    private async Task<string?> Run(Func<Task<string?>> job, bool owner = false)
    {
        if (!owner && !config.AllowPhoneMateria)
            return Reason.Disabled;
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
