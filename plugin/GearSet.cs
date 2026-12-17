using System;
using System.Collections.Generic;
using System.Net.Http;
using System.Text.Json;
using System.Threading.Tasks;

namespace PartyBell;

internal sealed record GearSet(uint Job, string Name, IReadOnlyDictionary<int, BisPiece> Slots, uint Food, IReadOnlyList<(BisChoice Choice, GearSet Set)> Choices);

// Relics have no materia: their substats are picked instead, keyed by base param.
// Crafted pieces are wanted high quality unless the set asks for normal quality.
internal sealed record BisPiece(uint Item, IReadOnlyList<uint> Melds, IReadOnlyDictionary<uint, int> Relic, bool Nq = false)
{
    public static readonly IReadOnlyDictionary<uint, int> NoRelic = new Dictionary<uint, int>();
}

internal sealed record BisChoice(string Name, string Link, double Gcd, IReadOnlyList<BisStat> Stats);

// Picks the site a saved best in slot link belongs to: a bare id is Etro, a full link is xivgear.
internal static class GearSets
{
    private const int MaxSize = 16 * 1024 * 1024;
    private static readonly HttpClient Http = CreateClient();

    public static string? Key(string link) => Etro.Id(link) ?? XivGear.Key(link);

    public static string Link(string key) => XivGear.Owns(key) ? key : Etro.Link(key);

    public static Task<GearSet?> Fetch(string key) => XivGear.Owns(key) ? XivGear.Fetch(key) : Etro.Fetch(key);

    public static async Task<JsonDocument?> Get(string url)
    {
        using var response = await Http.GetAsync(url);
        return response.IsSuccessStatusCode ? JsonDocument.Parse(await response.Content.ReadAsStringAsync()) : null;
    }

    private static HttpClient CreateClient()
    {
        var client = new HttpClient { Timeout = TimeSpan.FromSeconds(10), MaxResponseContentBufferSize = MaxSize };
        client.DefaultRequestHeaders.UserAgent.ParseAdd("PartyBell");
        return client;
    }
}
