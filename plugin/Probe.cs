using System;
using System.Text;
using Dalamud.Hooking;
using FFXIVClientStructs.FFXIV.Client.UI.Agent;
using FFXIVClientStructs.FFXIV.Component.GUI;

namespace PartyBell;

// Writes to the log what the Party Finder and its menus send to the game while switched on.
internal sealed unsafe class Probe : IDisposable
{
    private static readonly string[] Watched = ["LookingForGroup", "LookingForGroupDetail", "ContextMenu", "SelectYesno"];

    private Hook<AtkUnitBase.Delegates.FireCallback>? hook;

    public bool Toggle()
    {
        if (hook != null)
        {
            Dispose();
            return false;
        }
        hook = Services.GameInteropProvider.HookFromAddress<AtkUnitBase.Delegates.FireCallback>(AtkUnitBase.MemberFunctionPointers.FireCallback, OnFire);
        hook.Enable();
        return true;
    }

    public void Dispose()
    {
        hook?.Dispose();
        hook = null;
    }

    private bool OnFire(AtkUnitBase* addon, uint count, AtkValue* values, bool close)
    {
        var name = addon->NameString;
        var watched = Array.IndexOf(Watched, name) >= 0;
        if (watched)
            Services.Log.Information($"probe {name} sends {Values(values, count)} close {close} window {Values(addon->AtkValues, addon->AtkValuesCount)}");
        var result = hook!.Original(addon, count, values, close);
        if (watched)
            Services.Log.Information($"probe {name} after {Menu()}");
        return result;
    }

    private static string Menu()
    {
        var agent = AgentContext.Instance();
        var menu = agent->CurrentContextMenu;
        return $"owner {agent->OwnerAddon} target {agent->TargetContentId != 0} yesno {agent->YesNoAddon} event {agent->YesNoEventId}"
            + (menu == null ? "" : $" menu {menu->CurrentEventIndex} {menu->CurrentEventId} {menu->SelectedContextItemIndex}");
    }

    private static string Values(AtkValue* values, uint count)
    {
        var text = new StringBuilder();
        for (var i = 0; values != null && i < count; i++)
        {
            var value = values[i];
            text.Append(i).Append(':').Append(value.Type switch
            {
                AtkValueType.Int => $"i{value.Int}",
                AtkValueType.UInt => $"u{value.UInt}",
                AtkValueType.Bool => $"b{value.Byte}",
                AtkValueType.String or AtkValueType.ManagedString or AtkValueType.ConstString => $"s{value.String}",
                _ => value.Type.ToString(),
            }).Append(' ');
        }
        return text.ToString();
    }
}
