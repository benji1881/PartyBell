using System.Collections.Generic;
using System.Linq;
using FFXIVClientStructs.FFXIV.Client.Game;
using Sheets = Lumina.Excel.Sheets;

namespace PartyBell;

internal sealed record BagItem(uint Id, bool High, uint Icon, bool Coffer, string Place);

// Reads the gear and the gear coffers lying in the armoury chest, the inventory and any other bag the game holds.
internal static unsafe class Bags
{
    private static readonly InventoryType[] Chest =
    [
        InventoryType.ArmoryMainHand, InventoryType.ArmoryOffHand, InventoryType.ArmoryHead, InventoryType.ArmoryBody, InventoryType.ArmoryHands,
        InventoryType.ArmoryLegs, InventoryType.ArmoryFeets, InventoryType.ArmoryEar, InventoryType.ArmoryNeck, InventoryType.ArmoryWrist, InventoryType.ArmoryRings,
    ];

    private static readonly InventoryType[] Pack = [InventoryType.Inventory1, InventoryType.Inventory2, InventoryType.Inventory3, InventoryType.Inventory4];

    public static List<BagItem> Carried() => [.. Read(Chest, Place.Armory), .. Read(Pack, Place.Inventory)];

    public static List<BagItem> Read(InventoryType[] types, string place)
    {
        var found = new List<BagItem>();
        var items = Services.DataManager.GetExcelSheet<Sheets.Item>();
        foreach (var type in types)
        {
            var container = InventoryManager.Instance()->GetInventoryContainer(type);
            if (container == null || container->Items == null)
                continue;
            for (var i = 0; i < container->Size; i++)
            {
                var slot = container->GetInventorySlot(i);
                if (slot == null || slot->GetBaseItemId() is not (not 0 and var id) || items.GetRowOrDefault(id) is not { } item)
                    continue;
                var coffer = item.ItemAction.RowId == Coffer.Action;
                if (coffer || item.EquipSlotCategory.RowId != 0)
                    found.AddRange(Enumerable.Repeat(new BagItem(id, slot->Flags.HasFlag(InventoryItem.ItemFlags.HighQuality), item.Icon, coffer, place), (int)slot->Quantity));
            }
        }
        return found;
    }
}
