using System.Text.Json;

namespace PartyBell;

// What a meld all run was asked for: the town of the materia melder to go to, or 0 for the closest, whether to go to one at all, the gear slot to take the wrong materia out of first or AllFix for every slot, and whether the character's own crafters meld what they can.
internal sealed record MeldRequest(uint Town, bool Travel, int Fix = MeldRequest.NoFix, bool Crafters = true)
{
    public const string Type = "meld";
    public const int NoFix = -1;
    public const int AllFix = -2;

    public static MeldRequest Closest { get; } = new(0, true);

    public static MeldRequest Read(JsonElement root) => new(
        root.TryGetProperty("town", out var town) ? town.GetUInt32() : 0,
        !root.TryGetProperty("travel", out var travel) || travel.GetBoolean(),
        root.TryGetProperty("fix", out var fix) ? fix.GetInt32() : NoFix,
        !root.TryGetProperty("crafters", out var crafters) || crafters.GetBoolean());
}
