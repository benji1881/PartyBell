using System.Collections.Generic;
using Dalamud.Game;
using Sheets = Lumina.Excel.Sheets;

namespace PartyBell;

// Hands what lies in the bags to the best in slot pieces that are not worn, each bag item to one piece, a weapon coffer to both hands.
internal sealed class Stash(List<BagItem> left)
{
    public const string None = "";
    private const string Piece = "bags";
    private const string Box = "coffer";
    private const int Main = 0;

    public string Take(int slot, BisPiece piece, Sheets.Item item)
    {
        var high = item.CanBeHq && !piece.Nq;
        var own = left.Find(b => b.Id == piece.Item && b.High == high);
        var held = own ?? left.Find(b => b.Coffer && Coffer.Gives(b.Icon, Name(b.Id), slot, Name(piece.Item), (int)item.LevelItem.RowId));
        if (held == null)
            return None;
        if (own != null || slot != Main)
            left.Remove(held);
        return own == null ? Box : Piece;
    }

    private static string Name(uint id) =>
        Services.DataManager.GetExcelSheet<Sheets.Item>(ClientLanguage.English).GetRowOrDefault(id)?.Name.ExtractText() ?? "";
}
