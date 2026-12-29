using System;
using System.Collections.Generic;

namespace PartyBell;

internal sealed record Cost(uint Item, int Count);

// Breaks the price of a piece down to what is paid in the end, using up the pieces and upgrade items the character already has.
internal sealed class Pricing(Func<uint, int, IReadOnlyList<Cost>?> recipe, Func<uint, int> held)
{
    public const int Piece = 0;
    private const int Depth = 3;
    private readonly Dictionary<uint, int> used = [];

    public static int Weeks(int missing, int cap, int left) =>
        missing <= 0 || cap <= 0 ? 0 : missing <= left ? 1 : 1 + (missing - left + cap - 1) / cap;

    public Dictionary<uint, int> Of(uint piece)
    {
        var total = new Dictionary<uint, int>();
        if (recipe(piece, Piece) is { } costs)
            Add(costs, total, Depth);
        return total;
    }

    private void Add(IReadOnlyList<Cost> costs, Dictionary<uint, int> total, int depth)
    {
        foreach (var cost in costs)
        {
            if ((depth > 0 ? recipe(cost.Item, costs.Count) : null) is not { } made)
            {
                total[cost.Item] = total.GetValueOrDefault(cost.Item) + cost.Count;
                continue;
            }
            var spare = Math.Min(cost.Count, held(cost.Item) - used.GetValueOrDefault(cost.Item));
            used[cost.Item] = used.GetValueOrDefault(cost.Item) + spare;
            for (var i = spare; i < cost.Count; i++)
                Add(made, total, depth - 1);
        }
    }
}
