using System;
using System.Collections.Generic;
using System.Linq;

namespace PartyBell;

// Decides which materia a piece still gets, which pieces the character melds alone, and what a materia melder charges for the rest.
internal static class MeldPlan
{
    public static bool Alone(bool unlocked, int crafterLevel, int pieceLevel) => unlocked && crafterLevel >= pieceLevel;

    public static List<T> Held<T>(IEnumerable<T> melds, Func<T, uint> materia, Func<uint, int> held) =>
        melds.GroupBy(materia).SelectMany(wanted => wanted.Take(held(wanted.Key))).ToList();

    public static List<uint> Left(IEnumerable<uint> wanted, IReadOnlyList<uint> now, int slots)
    {
        var left = wanted.ToList();
        return now.Any(id => !left.Remove(id)) ? [] : left.Take(Math.Max(0, slots - now.Count)).ToList();
    }

    public static int Pulls(IEnumerable<uint> wanted, IReadOnlyList<uint> now)
    {
        var left = wanted.ToList();
        return now.Count - now.TakeWhile(left.Remove).Count();
    }

    public static List<uint> Top(IReadOnlyCollection<uint> fits, IReadOnlyDictionary<uint, int> grades) =>
        fits.Where(m => grades.GetValueOrDefault(m) == fits.Max(f => grades.GetValueOrDefault(f))).ToList();

    public static List<uint> Fill(int free, IReadOnlyList<uint> options, IDictionary<uint, int> left, Func<IReadOnlyList<uint>, double> score)
    {
        var picked = new List<uint>();
        for (; free > 0; free--)
        {
            var best = score(picked);
            uint? pick = null;
            foreach (var option in options.Where(o => left[o] > 0))
            {
                if (score([.. picked, option]) is var with && with > best)
                    (best, pick) = (with, option);
            }
            if (pick is not { } materia)
                break;
            picked.Add(materia);
            left[materia]--;
        }
        return picked;
    }

    public static long Fee(IEnumerable<int> grades, IReadOnlyDictionary<int, uint> fees) => grades.Sum(grade => (long)fees.GetValueOrDefault(grade));
}
