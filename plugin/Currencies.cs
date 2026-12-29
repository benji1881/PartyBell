using System;
using System.Collections.Generic;
using System.Linq;
using FFXIVClientStructs.FFXIV.Client.Game;
using Sheets = Lumina.Excel.Sheets;

namespace PartyBell;

internal sealed record Currency(uint Id, string Name, long Count);

internal sealed record CurrencyItem(uint Id, string Name, uint Icon);

internal static unsafe class Currencies
{
    private const uint SortCategory = 3;

    private static readonly Lazy<List<CurrencyItem>> Items = new(() => Services.DataManager.GetExcelSheet<Sheets.Item>()
        .Where(item => item.ItemSortCategory.RowId == SortCategory && !item.Name.IsEmpty)
        .Select(item => new CurrencyItem(item.RowId, item.Name.ExtractText(), item.Icon))
        .ToList());

    public static IReadOnlyList<CurrencyItem> All => Items.Value;

    public static List<Currency> Owned()
    {
        var owned = new List<Currency>();
        if (InventoryManager.Instance() == null)
            return owned;
        foreach (var item in All)
        {
            var count = Count(item.Id);
            if (count > 0)
                owned.Add(new Currency(item.Id, item.Name, count));
        }
        return owned;
    }

    public static long Count(uint item)
    {
        long count = InventoryManager.Instance()->GetInventoryItemCount(item);
        var currency = CurrencyManager.Instance();
        return count == 0 && currency != null ? currency->GetItemCount(item) : count;
    }
}
