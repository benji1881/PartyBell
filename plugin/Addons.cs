using FFXIVClientStructs.FFXIV.Client.UI;
using FFXIVClientStructs.FFXIV.Client.UI.Agent;
using FFXIVClientStructs.FFXIV.Component.GUI;

namespace PartyBell;

internal static unsafe class Addons
{
    private const string YesNo = "SelectYesno";
    private const int PromptSlots = 4;

    public static AtkUnitBase* Ready(string name, int slot = 1)
    {
        var addon = (AtkUnitBase*)Services.GameGui.GetAddonByName(name, slot).Address;
        return addon != null && addon->IsReady && addon->IsVisible ? addon : null;
    }

    // The open yes or no window that belongs to the ready check, or the first one that doesn't.
    public static AtkUnitBase* Prompt(bool readyCheck)
    {
        for (var slot = 1; slot <= PromptSlots; slot++)
        {
            var addon = Ready(YesNo, slot);
            if (addon != null && IsReadyCheck(addon) == readyCheck)
                return addon;
        }
        return null;
    }

    private static bool IsReadyCheck(AtkUnitBase* addon)
    {
        var agent = AgentModule.Instance()->GetAgentByInternalId(AgentId.ReadyCheck);
        var id = addon->ParentId == 0 ? addon->Id : addon->ParentId;
        return RaptureAtkModule.Instance()->AddonCallbackMapping.TryGetValuePointer(id, out var entry) && entry->AgentInterface == agent;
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
