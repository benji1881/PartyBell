using System.Numerics;

namespace PartyBell;

// Walks the character through the vnavmesh plugin.
internal static class Navmesh
{
    private const string ReadyGate = "vnavmesh.Nav.IsReady";
    private const string BuildGate = "vnavmesh.Nav.BuildProgress";
    private const string MoveGate = "vnavmesh.SimpleMove.PathfindAndMoveCloseTo";
    private const string PathfindGate = "vnavmesh.SimpleMove.PathfindInProgress";
    private const string RunningGate = "vnavmesh.Path.IsRunning";
    private const string StopGate = "vnavmesh.Path.Stop";

    public static bool Ready => Ipc.Ask<bool>(ReadyGate) == true;

    public static bool Building => Ipc.Ask<float>(BuildGate) >= 0;

    public static bool Pathfinding => Ipc.Ask<bool>(PathfindGate) == true;

    public static bool? Moving => Ipc.Ask<bool>(PathfindGate) is { } pathfinding && Ipc.Ask<bool>(RunningGate) is { } running ? pathfinding || running : null;

    public static bool MoveCloseTo(Vector3 place, float range) =>
        Ipc.Try(() => Services.PluginInterface.GetIpcSubscriber<Vector3, bool, float, bool>(MoveGate).InvokeFunc(place, false, range)) == true;

    public static void Stop() => Ipc.Tell(StopGate);
}
