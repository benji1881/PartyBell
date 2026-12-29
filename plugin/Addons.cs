using FFXIVClientStructs.FFXIV.Client.UI;
using FFXIVClientStructs.FFXIV.Client.UI.Agent;
using FFXIVClientStructs.FFXIV.Component.GUI;

namespace PartyBell;

internal static unsafe class Addons
{
    private const string YesNo = "SelectYesno";
    private const int PromptSlots = 4;

    public static AtkUnitBase* Find(string name, int slot = 1) => (AtkUnitBase*)Services.GameGui.GetAddonByName(name, slot).Address;

    public static AtkUnitBase* Ready(string name, int slot = 1)
    {
        var addon = Find(name, slot);
        return addon != null && addon->IsReady && addon->IsVisible ? addon : null;
    }

    public static bool Open(string name) => Ready(name) != null;

    // The open yes or no window that the given part of the game asked for.
    public static AtkUnitBase* Prompt(AgentId owner)
    {
        var agent = AgentModule.Instance()->GetAgentByInternalId(owner);
        for (var slot = 1; slot <= PromptSlots; slot++)
        {
            var addon = Ready(YesNo, slot);
            if (addon != null && Owner(addon) == agent)
                return addon;
        }
        return null;
    }

    public static AtkUnitBase* Prompt(uint id)
    {
        for (var slot = 1; id != 0 && slot <= PromptSlots; slot++)
        {
            var addon = Ready(YesNo, slot);
            if (addon != null && addon->Id == id)
                return addon;
        }
        return null;
    }

    public static bool Named(AtkValue entry, string label) =>
        entry.Type is AtkValueType.String or AtkValueType.ManagedString or AtkValueType.ConstString && entry.String.HasValue && entry.String.ToString() == label;

    public static bool AnyPrompt()
    {
        for (var slot = 1; slot <= PromptSlots; slot++)
        {
            if (Ready(YesNo, slot) != null)
                return true;
        }
        return false;
    }

    private static AgentInterface* Owner(AtkUnitBase* addon)
    {
        var id = addon->ParentId == 0 ? addon->Id : addon->ParentId;
        return RaptureAtkModule.Instance()->AddonCallbackMapping.TryGetValuePointer(id, out var entry) ? entry->AgentInterface : null;
    }

    public static void Centre(AtkUnitBase* addon)
    {
        var stage = AtkStage.Instance();
        if (stage == null)
            return;
        ushort width, height;
        addon->GetSize(&width, &height, true);
        addon->SetPosition((short)((stage->ScreenSize.Width - width) / 2), (short)((stage->ScreenSize.Height - height) / 2));
    }

    public static void Fire(AtkUnitBase* addon, params int[] values)
    {
        if (addon == null)
            return;
        var sent = stackalloc AtkValue[values.Length];
        for (var i = 0; i < values.Length; i++)
            sent[i] = new AtkValue { Type = AtkValueType.Int, Int = values[i] };
        addon->FireCallback((uint)values.Length, sent, true);
    }

    public static void Close(string name)
    {
        var addon = Ready(name);
        if (addon != null)
            addon->Close(true);
    }

    public static bool Click(AtkUnitBase* addon, AtkComponentButton* button)
    {
        if (button == null || button->AtkComponentBase.OwnerNode == null)
            return false;
        for (var evt = button->AtkComponentBase.OwnerNode->AtkResNode.AtkEventManager.Event; evt != null; evt = evt->NextEvent)
        {
            if (evt->State.EventType != AtkEventType.ButtonClick)
                continue;
            var data = new AtkEventData();
            addon->ReceiveEvent(AtkEventType.ButtonClick, (int)evt->Param, evt, &data);
            return true;
        }
        return false;
    }
}
