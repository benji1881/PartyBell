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
    private const int StillPolls = 3;
    private static readonly TimeSpan Step = TimeSpan.FromSeconds(5);
    private static readonly TimeSpan Arrive = TimeSpan.FromSeconds(60);
    private static readonly TimeSpan Settle = TimeSpan.FromSeconds(15);
    private static readonly TimeSpan MeshLoad = TimeSpan.FromSeconds(15);
    private static readonly TimeSpan MeshBuild = TimeSpan.FromMinutes(3);
    private static readonly TimeSpan Walk = TimeSpan.FromMinutes(3);
    private static readonly TimeSpan Open = TimeSpan.FromSeconds(10);
    private static readonly string[] Windows = ["SelectString", "SelectIconString", "SelectYesno", "Talk", "MateriaAttach", "MateriaAttachDialog"];

    public static string? Blocked(bool allowed) =>
        !allowed ? Reason.NeedsMelder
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
            return false;
        var until = DateTime.UtcNow + Walk;
        for (var walk = 0; walk < Walks && !await Game(() => MelderNpc.InRange(npcs)); walk++)
        {
            if (!await Game(() => Navmesh.MoveCloseTo(melder.Position, Range)))
                continue;
            var still = 0;
            if (!await Until(() => (still = Navmesh.Moving == true ? 0 : still + 1) >= StillPolls, until - DateTime.UtcNow, stop))
                return false;
        }
        return await Game(() => MelderNpc.InRange(npcs));
    }

    private static async Task<bool> Teleport(Melder melder, CancellationToken stop)
    {
        stop.ThrowIfCancellationRequested();
        var here = await Game(() => Services.ClientState.TerritoryType);
        if (await Game(() => AtStone(melder, here)))
            return true;
        if (!await Game(() => Lifestream.Teleport(melder.Aetheryte)))
            return false;
        if (here == melder.Hub && !await Until(() => GameState.BetweenAreas, Arrive, stop))
            return false;
        return await Until(() => Services.ClientState.TerritoryType == melder.Hub && !GameState.Busy(), Arrive, stop);
    }

    private static async Task<bool> Aethernet(Melder melder, CancellationToken stop)
    {
        stop.ThrowIfCancellationRequested();
        if (melder.Shard != 0 && await Game(() => Lifestream.Aethernet(melder.Shard)) && !await Until(() => Lifestream.Busy != true, Arrive, stop))
            return false;
        return await Until(() => Services.ClientState.TerritoryType == melder.Territory && !GameState.Busy(), Settle, stop);
    }

    private static async Task<string?> Talk(HashSet<uint> npcs, CancellationToken stop)
    {
        if (!await Until(() => !GameState.Busy(), Step, stop) || !await Game(() => MelderNpc.Interact(npcs)))
            return Reason.Unreachable;
        if (await Until(() => MeldWindow.Settled, Open, stop))
            return null;
        await Game(() => Services.Log.Warning($"The materia melder's window did not open. Open windows: {string.Join(", ", Windows.Where(Addons.Open))}"));
        return Reason.NoWindow;
    }

    private static async Task Halt()
    {
        var pathfinding = await Game(() =>
        {
            var pending = Navmesh.Pathfinding;
            Navmesh.Stop();
            Lifestream.Abort();
            return pending;
        });
        if (pathfinding && await Until(() => !Navmesh.Pathfinding, Step))
            await Game(Navmesh.Stop);
    }
}
