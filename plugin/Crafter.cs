using System.Linq;
using FFXIVClientStructs.FFXIV.Client.Game.UI;
using Sheets = Lumina.Excel.Sheets;

namespace PartyBell;

// The character's highest level in a crafting class.
internal static unsafe class Crafter
{
    private const uint Crafting = 33;

    public static int Level()
    {
        var player = PlayerState.Instance();
        return Services.DataManager.GetExcelSheet<Sheets.ClassJob>()
            .Where(job => job.ClassJobCategory.RowId == Crafting)
            .Select(job => (int)player->GetClassJobLevel((int)job.RowId, false))
            .DefaultIfEmpty()
            .Max();
    }
}
