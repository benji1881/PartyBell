using System;
using System.Collections.Generic;
using System.Linq;
using System.Threading;
using System.Threading.Tasks;
using static PartyBell.Frames;

namespace PartyBell;

// Takes the character to a materia melder and opens their melding window.
internal static class MelderTrip
{
    private const float Range = 3f;
    private const int Walks = 2;
    private static readonly TimeSpan Step = TimeSpan.FromSeconds(5);
    private static readonly TimeSpan Arrive = TimeSpan.FromSeconds(60);
    private static readonly TimeSpan Settle = TimeSpan.FromSeconds(15);
    private static readonly TimeSpan MeshLoad = TimeSpan.FromSeconds(15);
    private static readonly TimeSpan MeshBuild = TimeSpan.FromMinutes(3);
    private static readonly TimeSpan Walk = TimeSpan.FromMinutes(3);
    private static readonly TimeSpan Open = TimeSpan.FromSeconds(10);
    private static readonly string[] Windows = ["SelectString", "SelectIconString", "SelectYesno", "Talk", "MateriaAttach", "MateriaAttachDialog"];

    public static string? Blocked(bool asked) =>
        !asked ? Reason.NeedsMelder
        : !ExtractWindow.Unlocked ? Reason.MelderLocked
        : Lifestream.Busy is not { } teleporting ? Reason.NoLifestream
        : Navmesh.Moving is not { } walking ? Reason.NoNavmesh
        : teleporting || walking || GameState.Busy() ? Reason.NotReady
        : null;

    public static bool AtStone(Melder melder, uint here) => melder.Shard != 0 && melder.Town.Contains(here) && Lifestream.AtAetheryte;

    public static async Task<string?> Go(IReadOnlyCollection<Meld> melds, uint town, MateriaResult result, Action<bool> travelling, CancellationToken stop)
    {
        var map = await Melders.Map;
        var (melder, other) = await Game(() => MelderPick.Choose(Melders.Reachable(map), Services.ClientState.TerritoryType, town));
        if (melder == null)
            return Reason.NoMelder;
        if (!await Game(() => MelderFees.Covered(melds.First(), melder)))
            return Reason.NoGil;
        travelling(true);
        try
        {
            if (!await Travel(melder, map.Npcs, stop))
            {
                await Halt();
                return Reason.Unreachable;
            }
            result.Closest = other;
            return await Talk(map.Npcs, stop);
        }
        catch (Exception)
        {
            await Halt();
            throw;
        }
        finally
        {
            travelling(false);
        }
    }

    private static async Task<bool> Travel(Melder melder, HashSet<uint> npcs, CancellationToken stop)
    {
        if (await Game(() => Services.ClientState.TerritoryType) != melder.Territory && !(await Teleport(melder, stop) && await Aethernet(melder, stop)))
            return false;
        var loaded = DateTime.UtcNow + MeshLoad;
        await Until(() => Navmesh.Ready || (!Navmesh.Building && DateTime.UtcNow >= loaded), MeshBuild, stop);
        if (!await Game(() => Navmesh.Ready))
            return Lost("waiting for the map's routes");
        var until = DateTime.UtcNow + Walk;
        for (var walk = 0; walk < Walks && !await Game(() => MelderNpc.InRange(npcs)); walk++)
        {
            if (await Game(() => Navmesh.MoveTo(MelderNpc.Place(npcs) ?? melder.Position)) is not { } route)
                continue;
            if (!await Until(() => route.IsCompleted && Navmesh.Moving != true, until - DateTime.UtcNow, stop))
                return Lost("walking to the melder");
        }
        return await Game(() => MelderNpc.InRange(npcs)) || Lost("getting in range of the melder");
    }

    private static async Task<bool> Teleport(Melder melder, CancellationToken stop)
    {
        stop.ThrowIfCancellationRequested();
        var here = await Game(() => Services.ClientState.TerritoryType);
        if (await Game(() => AtStone(melder, here)))
            return true;
        if (!await Game(() => Lifestream.Teleport(melder.Aetheryte)))
            return Lost("asking Lifestream to teleport");
        if (here == melder.Hub && !await Until(() => GameState.BetweenAreas, Arrive, stop))
            return Lost("waiting for the teleport to start");
        return await Until(() => Services.ClientState.TerritoryType == melder.Hub && !GameState.Busy(), Arrive, stop) || Lost("waiting to arrive at the aetheryte");
    }

    private static async Task<bool> Aethernet(Melder melder, CancellationToken stop)
    {
        stop.ThrowIfCancellationRequested();
        if (melder.Shard != 0 && await Game(() => Lifestream.Aethernet(melder.Shard)) && !await Until(() => Lifestream.Busy != true, Arrive, stop))
            return Lost("waiting for the aethernet");
        return await Until(() => Services.ClientState.TerritoryType == melder.Territory && !GameState.Busy(), Settle, stop) || Lost("waiting to arrive near the melder");
    }

    private static bool Lost(string step)
    {
        Services.Log.Warning("The trip to the materia melder stopped while {Step}.", step);
        return false;
    }

    private static async Task<string?> Talk(HashSet<uint> npcs, CancellationToken stop)
    {
        if (!await Until(() => !GameState.Busy(), Step, stop) || !await Game(() => MelderNpc.Interact(npcs)))
            return Reason.Unreachable;
        if (await Until(() => MeldWindow.Settled || MelderNpc.Asking, Open, stop) && (await Game(() => MeldWindow.Settled) || (await Game(MelderNpc.Answer) && await Until(() => MeldWindow.Settled, Open, stop))))
            return null;
        await Game(() => Services.Log.Warning($"The materia melder's window did not open. Open windows: {string.Join(", ", Windows.Where(Addons.Open))}"));
        return Reason.NoWindow;
    }

    private static async Task Halt()
    {
        await Game(() =>
        {
            Navmesh.Stop();
            Lifestream.Abort();
        });
    }
}
