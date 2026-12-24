using FFXIVClientStructs.FFXIV.Client.Game;
using FFXIVClientStructs.FFXIV.Client.UI;
using FFXIVClientStructs.FFXIV.Client.UI.Agent;
using FFXIVClientStructs.FFXIV.Component.GUI;

namespace PartyBell;

// Drives the game's materia extraction window.
internal static unsafe class ExtractWindow
{
    private const string Window = "Materialize";
    private const string Dialog = "MaterializeDialog";
    private const uint Action = 14;
    private const uint Quest = 66174;
    private const int PickTab = 1;
    private const int PickRow = 2;
    private const int EquippedTab = 0;

    private static AgentMaterialize* Agent => AgentMaterialize.Instance();

    public static bool Unlocked => QuestManager.IsQuestComplete(Quest);

    public static bool BagsFull => InventoryManager.Instance()->GetEmptySlotsInBag() == 0;

    public static bool Settled => Addons.Ready(Window) != null && Agent->UpdateState == 0;

    public static bool OnEquipped => Settled && Agent->Category == EquippedTab;

    public static void Show()
    {
        if (Addons.Ready(Window) == null)
            ActionManager.Instance()->UseAction(ActionType.GeneralAction, Action);
    }

    public static void ShowEquipped() => Addons.Fire(Addons.Ready(Window), PickTab, EquippedTab);

    // Asks the game to extract from the first equipped piece that is ready.
    public static bool Extract()
    {
        if (!OnEquipped || Agent->ItemArraySorted == null)
            return false;
        for (var row = 0; row < Agent->ItemCount; row++)
        {
            var entry = Agent->ItemArraySorted[row];
            if (entry == null || entry->Item == null || entry->Item->Container != InventoryType.EquippedItems || entry->Item->SpiritbondOrCollectability != Gear.SpiritbondFull)
                continue;
            var values = stackalloc AtkValue[2];
            values[0] = new AtkValue { Type = AtkValueType.Int, Int = PickRow };
            values[1] = new AtkValue { Type = AtkValueType.UInt, UInt = (uint)row };
            Addons.Ready(Window)->FireCallback(2, values, true);
            return true;
        }
        return false;
    }

    public static bool Confirm()
    {
        var dialog = Addons.Ready(Dialog);
        return dialog != null && Addons.Click(dialog, ((AddonMaterializeDialog*)dialog)->YesButton);
    }

    public static void Close()
    {
        Addons.Close(Dialog);
        Addons.Close(Window);
    }
}
