using FFXIVClientStructs.FFXIV.Client.Game;
using FFXIVClientStructs.FFXIV.Client.UI.Agent;
using FFXIVClientStructs.FFXIV.Component.GUI;
using Sheets = Lumina.Excel.Sheets;

namespace PartyBell;

// Drives the game's materia retrieval for a worn piece, through the piece's own menu.
internal static unsafe class RetrieveWindow
{
    private const string Owner = "Character";
    private const string Menu = "ContextMenu";
    private const string Dialog = "MateriaRetrieveDialog";
    private const uint MenuLabel = 5484;
    private const uint BeginLabel = 11337;
    private const int Choose = 0;
    private const int FirstComponent = 1000;

    private static bool opened;

    private static AgentInventoryContext* Agent => AgentInventoryContext.Instance();

    public static bool Shown => Addons.Open(Owner);

    public static void Show()
    {
        opened = !Shown;
        if (opened)
            AgentModule.Instance()->GetAgentByInternalId(AgentId.Status)->Show();
    }

    public static bool Asking => Addons.Ready(Dialog) != null;

    public static bool Listed(int slot) =>
        Addons.Ready(Menu) != null && Agent->ContextItemCount > 0 && Agent->TargetInventoryId == InventoryType.EquippedItems && Agent->TargetInventorySlotId == slot;

    public static void Open(int slot)
    {
        var owner = Addons.Ready(Owner);
        if (owner != null)
            Agent->OpenForItemSlot(InventoryType.EquippedItems, slot, 0, owner->Id);
    }

    public static bool Pick(int slot)
    {
        var label = Label(MenuLabel);
        for (var row = 0; Listed(slot) && label.Length > 0 && row < Agent->ContextItemCount; row++)
        {
            var entry = Agent->EventParams[Agent->ContexItemStartIndex + row];
            if (!Named(entry, label) || (Agent->ContextItemDisabledMask & 1u << row) != 0)
                continue;
            Addons.Fire(Addons.Ready(Menu), Choose, row, 0, 0, 0);
            return true;
        }
        return false;
    }

    public static bool Begin()
    {
        var dialog = Addons.Ready(Dialog);
        var label = Label(BeginLabel);
        for (var index = 0; dialog != null && label.Length > 0 && index < dialog->UldManager.NodeListCount; index++)
        {
            var node = dialog->UldManager.NodeList[index];
            if (node == null || (int)node->Type < FirstComponent)
                continue;
            var component = ((AtkComponentNode*)node)->Component;
            if (component == null || component->GetComponentType() != ComponentType.Button)
                continue;
            var button = (AtkComponentButton*)component;
            if (button->ButtonTextNode != null && button->ButtonTextNode->NodeText.ToString() == label)
                return Addons.Click(dialog, button);
        }
        return false;
    }

    public static void Close()
    {
        Addons.Close(Dialog);
        Addons.Close(Menu);
        if (opened)
            Addons.Close(Owner);
        opened = false;
    }

    private static bool Named(AtkValue entry, string label) =>
        entry.Type is AtkValueType.String or AtkValueType.ManagedString or AtkValueType.ConstString && entry.String.HasValue && entry.String.ToString() == label;

    private static string Label(uint row) => Services.DataManager.GetExcelSheet<Sheets.Addon>().GetRowOrDefault(row)?.Text.ExtractText() ?? "";
}
