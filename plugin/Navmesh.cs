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
    private const string StopGate = "MappingTheRealm.Stop";

    public static bool Ready => Ipc.Ask<bool>(ReadyGate) == true && !Building;

    public static bool Building => Ipc.Ask<(uint Territory, bool Ground, bool Flight, bool Jumps, bool Building, float Progress)>(MeshGate)?.Building == true;

    public static bool? Moving => Ipc.Ask<bool>(PathingGate);

    public static bool MoveTo(Vector3 place) => Ipc.Try(() =>
    {
        Services.PluginInterface.GetIpcSubscriber<Vector3, bool, Task>(MoveGate).InvokeFunc(place, false).ContinueWith(move => move.Exception, TaskContinuationOptions.OnlyOnFaulted);
        return true;
    }) == true;

    public static void Stop() => Ipc.Tell(StopGate);
}
