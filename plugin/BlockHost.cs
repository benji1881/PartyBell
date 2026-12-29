using System.Text.Json;

namespace PartyBell;

internal sealed record BlockHost(ulong Id)
{
    public const string Type = "block";

    public static BlockHost Read(JsonElement root) => new(ulong.Parse(root.GetProperty("id").GetString() ?? ""));
}
