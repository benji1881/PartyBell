using System.Collections.Generic;
using System.Globalization;
using System.Linq;
using System.Text.RegularExpressions;

namespace PartyBell;

// Tells from a gear coffer's icon and English name whether it gives a piece: the slot, the item level and the set have to match.
internal static partial class Coffer
{
    public const uint Action = 388;

    private static readonly Dictionary<uint, int[]> Slots = new()
    {
        [26557] = [0, 1], [26558] = [2], [26559] = [3], [26560] = [4], [26561] = [6], [26562] = [7],
        [26564] = [8], [26565] = [9], [26566] = [10], [26567] = [11, 12],
    };

    public static bool Gives(uint icon, string coffer, int slot, string piece, int level) =>
        Slots.TryGetValue(icon, out var slots) && slots.Contains(slot) &&
        Level().Match(coffer).Groups[1].Value == level.ToString(CultureInfo.InvariantCulture) &&
        Set(coffer).Length > 0 && Set(coffer) == Set(piece);

    private static string Set(string name) => name.Split(' ', 2)[0];

    [GeneratedRegex(@"(\d+)\D*$")]
    private static partial Regex Level();
}
