using System;

namespace PartyBell;

// Stand-ins for the parts of the plugin that only exist inside the game.
internal static class Services
{
    public static Log Log { get; } = new();
}

internal sealed class Log
{
    public void Warning(Exception error, string message) => Console.WriteLine($"{message} {error.Message}");
}

internal static class PartyReader
{
    public const int GroupSize = 8;
}
