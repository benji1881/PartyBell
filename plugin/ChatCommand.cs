using System;

namespace PartyBell;

internal enum ChatCommandKind
{
    Toggle,
    AutoMeld,
    Stop,
    Probe,
    Usage,
}

// Reads what was typed after the plugin's chat command.
internal static class ChatCommand
{
    public const string Name = "/partybell";
    public const string Alias = "/ptb";
    private const string AutoMeld = "automeld";
    private const string Stop = "stop";
    private const string Probe = "probe";

    public static ChatCommandKind Parse(string arguments)
    {
        var word = arguments.Trim();
        return word.Length == 0 ? ChatCommandKind.Toggle
            : word.Equals(AutoMeld, StringComparison.OrdinalIgnoreCase) ? ChatCommandKind.AutoMeld
            : word.Equals(Stop, StringComparison.OrdinalIgnoreCase) ? ChatCommandKind.Stop
            : word.Equals(Probe, StringComparison.OrdinalIgnoreCase) ? ChatCommandKind.Probe
            : ChatCommandKind.Usage;
    }
}
