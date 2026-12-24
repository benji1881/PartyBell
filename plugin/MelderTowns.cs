using System.Collections.Generic;
using System.Linq;
using System.Threading.Tasks;
using Sheets = Lumina.Excel.Sheets;
using static PartyBell.Frames;

namespace PartyBell;

internal sealed record MelderTown(uint Id, string Name);

// The towns with a materia melder the character can get to, by the name the game gives them.
internal static class MelderTowns
{
    public static async Task<IReadOnlyList<MelderTown>> Read()
    {
        var map = await Melders.Map;
        return await Game(() =>
        {
            var territories = Services.DataManager.GetExcelSheet<Sheets.TerritoryType>();
            return Melders.Reachable(map)
                .Select(p => new MelderTown(p.Territory, territories.GetRowOrDefault(p.Territory)?.PlaceName.ValueNullable?.Name.ExtractText() ?? ""))
                .Where(t => t.Name.Length > 0)
                .ToList();
        });
    }
}
