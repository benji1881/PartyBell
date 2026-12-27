using System;
using System.Numerics;
using System.Threading.Tasks;

namespace PartyBell;

// Walks the character through the MappingTheRealm plugin.
internal static class Navmesh
{
    private const string ReadyGate = "MappingTheRealm.IsReady";
    private const string MeshGate = "MappingTheRealm.GetMeshStatus";
    private const string MoveGate = "MappingTheRealm.MoveTo";
    private const string PathingGate = "MappingTheRealm.IsPathing";
    private const string SearchGate = "MappingTheRealm.IsPathfinding";
    private const string StopGate = "MappingTheRealm.Stop";

    public static bool Ready => Ipc.Ask<bool>(ReadyGate) == true && !Building;

    public static bool Building => Ipc.Ask<(uint Territory, bool Ground, bool Flight, bool Jumps, bool Building, float Progress)>(MeshGate)?.Building == true;

    public static bool? Moving => Ipc.Ask<bool>(PathingGate) is { } walking ? walking || Ipc.Ask<bool>(SearchGate) == true : null;

    public static Task? MoveTo(Vector3 place)
    {
        try
        {
            var walk = Services.PluginInterface.GetIpcSubscriber<Vector3, bool, Task>(MoveGate).InvokeFunc(place, false);
            walk.ContinueWith(failed => Services.Log.Warning(failed.Exception, "The walk to the materia melder failed."), TaskContinuationOptions.OnlyOnFaulted);
            return walk;
        }
        catch (Exception refused)
        {
            Services.Log.Warning(refused, "MappingTheRealm did not start the walk to the materia melder.");
            return null;
        }
    }

    public static void Stop() => Ipc.Tell(StopGate);
}
