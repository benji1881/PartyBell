using System;
using System.Collections.Generic;
using System.Globalization;
using System.Linq;
using System.Text.Json;
using System.Text.RegularExpressions;
using System.Threading.Tasks;

namespace PartyBell;

// Reads a gear set from etro.gg.
internal static partial class Etro
{
    private const string Api = "https://etro.gg/api/";
    private const string Site = "https://etro.gg/gearset/";
    private const int RelicParams = 6;

    private static readonly (string Key, int Slot, string Side)[] SlotKeys =
    [
        ("weapon", 0, ""), ("offHand", 1, ""), ("head", 2, ""), ("body", 3, ""), ("hands", 4, ""), ("legs", 6, ""), ("feet", 7, ""),
        ("ears", 8, ""), ("neck", 9, ""), ("wrists", 10, ""), ("fingerL", 11, "L"), ("fingerR", 12, "R"),
    ];

    public static string? Id(string link) => GearsetLink().Match(link.Trim()) is { Success: true } match ? match.Groups[1].Value.ToLowerInvariant() : null;

    public static string Link(string id) => Site + id;

    public static async Task<GearSet?> Fetch(string id)
    {
        using var set = await Get($"gearsets/{id}/");
        if (set == null)
            return null;
        var root = set.RootElement;
        var materia = root.TryGetProperty("materia", out var melds) && melds.ValueKind == JsonValueKind.Object ? melds : default;
        var slots = new Dictionary<int, BisPiece>();
        foreach (var (key, slot, side) in SlotKeys)
        {
            if (root.TryGetProperty(key, out var item) && item.ValueKind == JsonValueKind.Number)
                slots[slot] = new BisPiece(item.GetUInt32(), Sockets(materia, item.GetUInt32().ToString(CultureInfo.InvariantCulture), side), BisPiece.NoRelic);
            else if (root.TryGetProperty("relics", out var relics) && relics.ValueKind == JsonValueKind.Object &&
                     relics.TryGetProperty(key, out var relic) && relic.ValueKind == JsonValueKind.String && await Relic(relic.GetString()!) is { } piece)
                slots[slot] = piece;
        }
        var food = root.TryGetProperty("food", out var foodId) && foodId.ValueKind == JsonValueKind.Number ? await FoodItem(foodId.GetUInt32()) : 0;
        return new GearSet(root.GetProperty("job").GetUInt32(), root.GetProperty("name").GetString() ?? "", slots, food, []);
    }

    // Etro keeps a relic apart from the other gear, with its picked substats as up to six param and value pairs.
    private static async Task<BisPiece?> Relic(string id)
    {
        using var relic = await Get($"relic/{Uri.EscapeDataString(id)}/");
        if (relic == null || !relic.RootElement.TryGetProperty("baseItem", out var item) || !item.TryGetProperty("id", out var itemId))
            return null;
        var stats = new Dictionary<uint, int>();
        for (var i = 0; i < RelicParams; i++)
        {
            if (relic.RootElement.TryGetProperty($"param{i}", out var param) && param.ValueKind == JsonValueKind.Number &&
                relic.RootElement.TryGetProperty($"param{i}Value", out var value) && value.ValueKind == JsonValueKind.Number && value.GetInt32() > 0)
                stats[param.GetUInt32()] = value.GetInt32();
        }
        return new BisPiece(itemId.GetUInt32(), [], stats);
    }

    private static async Task<uint> FoodItem(uint id)
    {
        using var food = await Get($"food/{id}/");
        return food?.RootElement.GetProperty("item").GetUInt32() ?? 0;
    }

    private static List<uint> Sockets(JsonElement materia, string id, string side) =>
        materia.ValueKind == JsonValueKind.Object && (materia.TryGetProperty(id + side, out var sockets) || materia.TryGetProperty(id, out sockets)) && sockets.ValueKind == JsonValueKind.Object
            ? sockets.EnumerateObject().OrderBy(s => s.Name, StringComparer.Ordinal).Where(s => s.Value.ValueKind == JsonValueKind.Number).Select(s => s.Value.GetUInt32()).ToList()
            : [];

    private static Task<JsonDocument?> Get(string path) => GearSets.Get(Api + path);

    [GeneratedRegex(@"^(?:https?://)?(?:www\.)?etro\.gg/gearset/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})/?(?:[?#].*)?$", RegexOptions.IgnoreCase)]
    private static partial Regex GearsetLink();
}
