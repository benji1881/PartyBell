using System;
using System.Collections.Generic;
using System.Linq;

namespace PartyBell;

// Picks the materia melder to go to.
internal static class MelderPick
{
    public static List<Melder> Reachable(IEnumerable<Melder> places, uint here, Func<uint, bool> attuned) =>
        places.Where(p => p.Territory == here || (p.Aetheryte != 0 && attuned(p.Aetheryte))).ToList();

    public static (Melder? Melder, bool Other) Choose(IReadOnlyCollection<Melder> reachable, uint here, uint asked)
    {
        var picked = reachable.FirstOrDefault(p => p.Territory == asked);
        return (picked ?? Closest(reachable, here), asked != 0 && picked == null);
    }

    private static Melder? Closest(IReadOnlyCollection<Melder> reachable, uint here) =>
        reachable.FirstOrDefault(p => p.Territory == here)
        ?? reachable.Where(p => p.Town.Contains(here)).MinBy(p => p.Distance)
        ?? reachable.MinBy(p => p.Distance);
}
