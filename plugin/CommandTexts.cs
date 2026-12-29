namespace PartyBell;

// Everything the plugin says in the game chat about its chat command.
internal static class CommandTexts
{
    public const string Tag = "PartyBell";
    public const string Help = "Open PartyBell. /partybell automeld melds all best-in-slot materia, /partybell stop stops melding.";
    public const string ProbeOn = "Probe on.";
    public const string ProbeOff = "Probe off.";
    public const string Usage = "Usage: /partybell, /partybell automeld, /partybell stop";
    public const string NoSet = "The best-in-slot set could not be read. Open the Character tab in the app once.";
    public const string NoRun = "No meld is running.";

    public static string Melded(string? reason, int count, int skipped) =>
        reason == null ? skipped > 0 ? $"Melded {count} materia, {skipped} still to meld." : $"Melded {count} materia."
        : reason == Reason.Nothing && skipped > 0 ? "The materia to meld isn't in your inventory."
        : count > 0 ? $"Melded {count} materia. {Why(reason)}"
        : Why(reason);

    private static string Why(string reason) => reason switch
    {
        Reason.Nothing => "Nothing to meld into the gear you're wearing.",
        Reason.Stopped => "Melding stopped.",
        Reason.Busy => "Already working on your materia.",
        Reason.NotReady => "You can't do that right now.",
        Reason.NoWindow => "The game didn't open the window.",
        Reason.MelderLocked => "You haven't unlocked materia melders.",
        Reason.NoGil => "Not enough gil for the materia melder.",
        Reason.NoLifestream => "The Lifestream plugin isn't installed.",
        Reason.NoNavmesh => "The MappingTheRealm plugin isn't installed.",
        Reason.NoMelder => "No materia melder near an aetheryte you've attuned to.",
        Reason.Unreachable => "Couldn't get to the materia melder.",
        _ => "Melding failed.",
    };
}
