using System.Text.Json;

namespace PartyBell;

// What a meld all run was asked for: the town of the materia melder to go to, or 0 for the closest, and whether to go to one at all.
internal sealed record MeldRequest(uint Town, bool Travel)
{
    public const string Type = "meld";

    public static MeldRequest Closest { get; } = new(0, true);

    public static MeldRequest Read(JsonElement root) => new(
        root.TryGetProperty("town", out var town) ? town.GetUInt32() : 0,
        !root.TryGetProperty("travel", out var travel) || travel.GetBoolean());
}
