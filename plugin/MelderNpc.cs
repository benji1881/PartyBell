using System.Collections.Generic;
using System.Linq;
using System.Numerics;
using FFXIVClientStructs.FFXIV.Client.Game.Control;
using FFXIVClientStructs.FFXIV.Client.Game.Event;
using FFXIVClientStructs.FFXIV.Client.Game.Object;
using ObjectKind = Dalamud.Game.ClientState.Objects.Enums.ObjectKind;

namespace PartyBell;

// The materia melder standing near the character.
internal static unsafe class MelderNpc
{
    private const byte Talk = 1;
    private const int Meld = 0;
    private const float Gap = 1.5f;
    private static readonly string[] Menus = ["SelectString", "SelectIconString"];

    public static bool Asking => Menus.Any(Addons.Open);

    public static bool Answer()
    {
        var menu = Menus.FirstOrDefault(Addons.Open);
        if (menu != null)
            Addons.Fire(Addons.Ready(menu), Meld);
        return menu != null;
    }

    public static Vector3 Front(Vector3 at, float turn) => at + new Vector3(float.Sin(turn), 0, float.Cos(turn)) * Gap;

    public static bool InRange(HashSet<uint> npcs)
    {
        var player = Player;
        var npc = Find(npcs);
        return player != null && npc != null && EventFramework.Instance()->CheckInteractRange(player, npc, Talk, false);
    }

    public static Vector3? Place(HashSet<uint> npcs)
    {
        var npc = Find(npcs);
        return npc == null ? null : Front(npc->Position, npc->Rotation);
    }

    public static bool Interact(HashSet<uint> npcs)
    {
        var npc = Find(npcs);
        if (npc == null)
            return false;
        TargetSystem.Instance()->InteractWithObject(npc, false);
        return true;
    }

    private static GameObject* Player => (GameObject*)(Services.ObjectTable.LocalPlayer?.Address ?? 0);

    private static GameObject* Find(HashSet<uint> npcs)
    {
        var player = Player;
        if (player == null)
            return null;
        Vector3 from = player->Position;
        var nearest = Services.ObjectTable
            .Where(o => o.ObjectKind == ObjectKind.EventNpc && o.IsTargetable && npcs.Contains(o.BaseId))
            .MinBy(o => Vector3.Distance(o.Position, from));
        return (GameObject*)(nearest?.Address ?? 0);
    }
}
