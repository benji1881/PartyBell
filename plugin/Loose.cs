using System.Collections.Generic;
using System.Linq;
using Sheets = Lumina.Excel.Sheets;

namespace PartyBell;

// Picks the materia for the worn pieces that no best in slot set covers: whatever held materia adds the most damage, and the most of its stat where the damage comes out the same.
internal static class Loose
{
    private const double Spare = 0.001;
    private static readonly uint[] Params = [CurrentStats.Critical, CurrentStats.Determination, CurrentStats.DirectHit];

    public static Dictionary<int, List<uint>> Picks(IReadOnlyDictionary<int, BisPiece> set)
    {
        var picks = new Dictionary<int, List<uint>>();
        if (Services.PlayerState.ClassJob.ValueNullable is not { Role: not 0 })
            return picks;
        var items = Services.DataManager.GetExcelSheet<Sheets.Item>();
        var stats = Melds.Stats;
        var grades = Melds.Grades;
        var held = stats.Where(s => Params.Contains(s.Value.Param)).ToDictionary(s => s.Key, s => MeldWindow.Held(s.Key));
        var equipped = Gear.Ids();
        var melded = Gear.Melded();
        var high = Gear.HighQuality();
        var worn = Gear.Stats();
        var loose = new List<(int Slot, Sheets.Item Item, List<uint> Now)>();
        foreach (var (slot, id) in equipped.OrderBy(e => e.Key))
        {
            if (items.GetRowOrDefault(id) is { } item && set.GetValueOrDefault(slot)?.Item != id)
                loose.Add((slot, item, melded.GetValueOrDefault(slot) ?? []));
        }
        foreach (var (slot, piece) in set)
        {
            var now = equipped.GetValueOrDefault(slot) == piece.Item ? melded.GetValueOrDefault(slot) ?? [] : [];
            foreach (var materia in MeldPlan.Left(piece.Melds, now, piece.Melds.Count).Where(held.ContainsKey))
                held[materia]--;
        }
        foreach (var (slot, item, now) in loose.Where(l => worn.ContainsKey(l.Slot)))
        {
            var fits = held.Keys.Where(m => items.GetRowOrDefault(m) is { } materia && materia.LevelItem.RowId <= item.LevelItem.RowId).ToList();
            fits = MeldPlan.Top(fits, grades);
            double Score(IReadOnlyList<uint> added)
            {
                var totals = ItemStats.Totals(item, high.Contains(slot), now.Concat(added).Where(stats.ContainsKey).Select(m => (stats[m].Param, stats[m].Value)));
                var damage = Damage.Estimate(new Dictionary<int, PieceStats>(worn) { [slot] = new(totals, worn[slot].Weapon) }.Values);
                return damage > 0 ? damage + Spare * Params.Sum(totals.GetValueOrDefault) : 0;
            }
            if (MeldPlan.Fill(item.MateriaSlotCount - now.Count, fits, held, Score) is { Count: > 0 } picked)
                picks[slot] = picked;
        }
        return picks;
    }
}
