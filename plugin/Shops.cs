using System;
using System.Collections.Generic;
using System.Linq;
using FFXIVClientStructs.FFXIV.Client.Game;
using Sheets = Lumina.Excel.Sheets;

namespace PartyBell;

internal sealed record BisCost(string Name, uint Icon, int Count);

internal sealed record BisNeed(string Name, uint Icon, int Need, int Have, int Weeks, int Cap, int Left);

// Reads what the game's exchange shops ask for an item, and how much of that the character has.
internal static unsafe class Shops
{
    private const byte ItemShop = 2;
    private const byte TomestoneShop = 4;
    private const int Weekly = 1;
    private const uint Token = 61;

    private static readonly Lazy<Dictionary<uint, Sheets.TomestonesItem>> Tomestones = new(() => Services.DataManager.GetExcelSheet<Sheets.TomestonesItem>()
        .Where(t => t.Tomestones.RowId != 0)
        .ToDictionary(t => t.Tomestones.RowId));

    private static readonly Lazy<HashSet<uint>> Currency = new(() =>
        [.. Currencies.All.Select(c => c.Id), .. Tomestones.Value.Values.Select(t => t.Item.RowId)]);

    private static readonly Lazy<Dictionary<uint, List<IReadOnlyList<Cost>>>> Recipes = new(() =>
    {
        var recipes = new Dictionary<uint, List<IReadOnlyList<Cost>>>();
        foreach (var shop in Services.DataManager.GetExcelSheet<Sheets.SpecialShop>())
        {
            foreach (var entry in shop.Item)
            {
                var costs = entry.ItemCosts.Where(c => c.CurrencyCost > 0 && c.ItemCost.RowId != 0).Select(c => new Cost(Paid(shop, c.ItemCost.RowId), (int)c.CurrencyCost)).ToList();
                if (costs.Count == 0)
                    continue;
                foreach (var item in entry.ReceiveItems.Where(r => r.Item.RowId != 0 && r.ReceiveCount == 1))
                {
                    if (!recipes.TryGetValue(item.Item.RowId, out var list))
                        recipes[item.Item.RowId] = list = [];
                    list.Add(costs);
                }
            }
        }
        return recipes;
    });

    public static IReadOnlyList<Cost>? Recipe(uint item, int parts)
    {
        if (!Recipes.Value.TryGetValue(item, out var recipes))
            return null;
        if (parts == Pricing.Piece || Services.DataManager.GetExcelSheet<Sheets.Item>().GetRowOrDefault(item)?.EquipSlotCategory.RowId is > 0)
            return recipes[0];
        return parts > 1 ? recipes.Find(r => r.Count == 1 && !Currency.Value.Contains(r[0].Item)) : null;
    }

    public static List<BisCost> Named(IReadOnlyDictionary<uint, int> costs) => Items(costs).Select(c => new BisCost(c.Item.Name.ExtractText(), c.Item.Icon, c.Count)).ToList();

    public static List<BisNeed> Needs(IReadOnlyDictionary<uint, int> costs) => Items(costs).Select(c =>
    {
        var have = (int)Currencies.Count(c.Item.RowId);
        var (cap, left) = Limit(c.Item);
        return new BisNeed(c.Item.Name.ExtractText(), c.Item.Icon, c.Count, have, Pricing.Weeks(c.Count - have, cap, left), cap > Weekly ? cap : 0, cap > Weekly ? left : 0);
    }).ToList();

    private static IEnumerable<(Sheets.Item Item, int Count)> Items(IReadOnlyDictionary<uint, int> costs)
    {
        var items = Services.DataManager.GetExcelSheet<Sheets.Item>();
        return costs.OrderBy(c => c.Key).Where(c => items.HasRow(c.Key)).Select(c => (items.GetRow(c.Key), c.Value));
    }

    private static (int Cap, int Left) Limit(Sheets.Item item)
    {
        if (item.ItemUICategory.RowId == Token)
            return (Weekly, Weekly);
        if (!Tomestones.Value.Values.Any(t => t.Item.RowId == item.RowId && t.Tomestones.Value.WeeklyLimit > 0))
            return (0, 0);
        var cap = InventoryManager.GetLimitedTomestoneWeeklyLimit();
        return (cap, Math.Max(0, cap - InventoryManager.Instance()->GetWeeklyAcquiredTomestoneCount()));
    }

    private static uint Paid(Sheets.SpecialShop shop, uint cost) =>
        shop.UseCurrencyType is ItemShop or TomestoneShop && Tomestones.Value.TryGetValue(cost, out var tomestone) ? tomestone.Item.RowId : cost;
}
