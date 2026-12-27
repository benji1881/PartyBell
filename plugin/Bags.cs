using System.Collections.Generic;
using System.Linq;
using FFXIVClientStructs.FFXIV.Client.Game;
using Sheets = Lumina.Excel.Sheets;

namespace PartyBell;

internal sealed record BagItem(uint Id, bool High, uint Icon, bool Coffer);

// Reads the gear and the gear coffers lying in the bags and the armoury chest.
internal static unsafe class Bags
{
    private static readonly InventoryType[] Containers =
    [
        InventoryType.Inventory1, InventoryType.Inventory2, InventoryType.Inventory3, InventoryType.Inventory4,
        InventoryType.ArmoryMainHand, InventoryType.ArmoryOffHand, InventoryType.ArmoryHead, InventoryType.ArmoryBody, InventoryType.ArmoryHands,
        InventoryType.ArmoryLegs, InventoryType.ArmoryFeets, InventoryType.ArmoryEar, InventoryType.ArmoryNeck, InventoryType.ArmoryWrist, InventoryType.ArmoryRings,
    ];

    public static List<BagItem> Read()
    {
        var found = new List<BagItem>();
        var items = Services.DataManager.GetExcelSheet<Sheets.Item>();
        foreach (var type in Containers)
        {
            var container = InventoryManager.Instance()->GetInventoryContainer(type);
            if (container == null)
                continue;
            for (var i = 0; i < (int)container->Size; i++)
            {
                var slot = container->GetInventorySlot(i);
                if (slot == null || slot->GetBaseItemId() is not (not 0 and var id) || items.GetRowOrDefault(id) is not { } item)
                    continue;
                var coffer = item.ItemAction.RowId == Coffer.Action;
                if (coffer || item.EquipSlotCategory.RowId != 0)
                    found.AddRange(Enumerable.Repeat(new BagItem(id, slot->Flags.HasFlag(InventoryItem.ItemFlags.HighQuality), item.Icon, coffer), (int)slot->Quantity));
            }
        }
        return found;
    }
}
