using System.Text.Json;

namespace PartyBell;

// An Etro or xivgear link the phone sets as the current job's best in slot, or an empty one to clear it.
internal sealed record BisLink(string Link)
{
    public const string Type = "bislink";
    private const int MaxLength = 2000;

    public bool TooLong => Link.Length > MaxLength;

    public static BisLink Read(JsonElement root) => new(root.GetProperty("link").GetString() ?? "");
}
