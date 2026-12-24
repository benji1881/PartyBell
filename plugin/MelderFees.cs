using System.Collections.Generic;
using System.Linq;
using FFXIVClientStructs.FFXIV.Client.Game;
using Sheets = Lumina.Excel.Sheets;

namespace PartyBell;

// What a materia melder charges, from the game's own fee table, and what the teleport to them costs.
internal static unsafe class MelderFees
{
    public static bool Covered(Meld meld) => InventoryManager.Instance()->GetGil() >= Fee(meld);

    public static bool Covered(Meld meld, Melder melder)
    {
        var here = Services.ClientState.TerritoryType;
        var fare = melder.Territory == here || MelderTrip.AtStone(melder, here) ? 0 : Services.AetheryteList.FirstOrDefault(a => a.AetheryteId == melder.Aetheryte)?.GilCost ?? 0;
        return InventoryManager.Instance()->GetGil() >= Fee(meld) + fare;
    }

    private static long Fee(Meld meld)
    {
        var fees = Services.DataManager.GetExcelSheet<Sheets.MateriaGrade>().ToDictionary(grade => (int)grade.RowId, grade => (uint)grade.MeldFee);
        return MeldPlan.Fee([Melds.Grades.GetValueOrDefault(meld.Materia, -1)], fees);
    }
}
