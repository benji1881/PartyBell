using System;
using System.Collections.Generic;
using System.Linq;

namespace PartyBell;

// Decides which pieces the character melds alone, and what a materia melder charges for the rest.
internal static class MeldPlan
{
    public static bool Alone(bool unlocked, int crafterLevel, int pieceLevel) => unlocked && crafterLevel >= pieceLevel;

    public static List<T> Held<T>(IEnumerable<T> melds, Func<T, uint> materia, Func<uint, int> held) =>
        melds.GroupBy(materia).SelectMany(wanted => wanted.Take(held(wanted.Key))).ToList();

    public static long Fee(IEnumerable<int> grades, IReadOnlyDictionary<int, uint> fees) => grades.Sum(grade => (long)fees.GetValueOrDefault(grade));
}
