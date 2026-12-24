namespace PartyBell;

// Teleports the character through the Lifestream plugin.
internal static class Lifestream
{
    private const string BusyGate = "Lifestream.IsBusy";
    private const string TeleportGate = "Lifestream.Teleport";
    private const string AbortGate = "Lifestream.Abort";
    private const string AethernetGate = "Lifestream.AethernetTeleportById";
    private const string ActiveGate = "Lifestream.GetActiveAetheryte";

    public static bool? Busy => Ipc.Ask<bool>(BusyGate);

    public static bool Teleport(uint aetheryte) =>
        Ipc.Try(() => Services.PluginInterface.GetIpcSubscriber<uint, byte, bool>(TeleportGate).InvokeFunc(aetheryte, 0)) == true;

    public static bool AtAetheryte => Ipc.Ask<uint>(ActiveGate) > 0;

    public static bool Aethernet(uint shard) =>
        Ipc.Try(() => Services.PluginInterface.GetIpcSubscriber<uint, bool>(AethernetGate).InvokeFunc(shard)) == true;

    public static void Abort() => Ipc.Tell(AbortGate);
}
