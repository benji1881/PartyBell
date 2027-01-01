using FFXIVClientStructs.FFXIV.Client.Game;
using FFXIVClientStructs.FFXIV.Client.Game.UI;
using FFXIVClientStructs.FFXIV.Client.UI.Agent;

namespace PartyBell;

internal sealed record Meld(int Slot, uint Item, uint Materia, bool Alone);

// Drives the game's materia melding window.
internal static unsafe class MeldWindow
{
    private const string Window = "MateriaAttach";
    private const string Dialog = "MateriaAttachDialog";
    private const uint MeldingAction = 12;
    private const uint AdvancedMeldingAction = 13;
    private const uint MeldingUnlock = 11;
    private const uint AdvancedMeldingUnlock = 12;
    private const uint MeldButton = 35;
    private const int PickTab = 0;
    private const int PickPieceRow = 1;
    private const int PickMateriaRow = 2;
    private const int Yes = 0;

    private delegate bool Wanted(InventoryItem* item);

    private static AgentMateriaAttach* Agent => AgentMateriaAttach.Instance();

    public static bool Unlocked => UIState.Instance()->IsUnlockLinkUnlocked(MeldingUnlock);

    public static bool Settled => Addons.Ready(Window) != null && Agent->UpdateState == 0 && Agent->Data != null;

    public static bool OnEquipped => Settled && Agent->Category == AgentMateriaAttach.FilterCategory.Equipped;

    public static bool Asking => Addons.Ready(Dialog) != null;

    public static bool Has(uint materia) => Held(materia) > 0;

    public static int Held(uint materia) => InventoryManager.Instance()->GetInventoryItemCount(materia);

    public static void Show()
    {
        if (Addons.Ready(Window) == null)
            ActionManager.Instance()->UseAction(ActionType.GeneralAction, UIState.Instance()->IsUnlockLinkUnlocked(AdvancedMeldingUnlock) ? AdvancedMeldingAction : MeldingAction);
    }

    public static void ShowEquipped() => Addons.Fire(Addons.Ready(Window), PickTab, (int)AgentMateriaAttach.FilterCategory.Equipped);

    public static bool PickPiece(Meld meld) =>
        Settled && Pick(PickPieceRow, Agent->Data->ItemArraySorted, Agent->ItemCount, item => IsPiece(item, meld));

    public static bool PiecePicked(Meld meld) =>
        Agent->Data != null && IsPiece(Picked(Agent->Data->ItemArraySorted, Agent->SelectedItemIndex, Agent->ItemCount), meld);

    public static bool PickMateria(Meld meld) =>
        Settled && Pick(PickMateriaRow, Agent->Data->MateriaArraySorted, Agent->MateriaCount, item => item->ItemId == meld.Materia);

    public static bool MateriaPicked(Meld meld) =>
        Agent->Data != null && Picked(Agent->Data->MateriaArraySorted, Agent->SelectedMateriaIndex, Agent->MateriaCount) is var item && item != null && item->ItemId == meld.Materia;

    // Checks the picks again, so the wrong piece or materia is never confirmed.
    public static bool Confirm(Meld meld)
    {
        var dialog = Addons.Ready(Dialog);
        return dialog != null && PiecePicked(meld) && MateriaPicked(meld) && Addons.Click(dialog, dialog->GetComponentButtonById(MeldButton));
    }

    public static string Seen(Meld meld)
    {
        var dialog = Addons.Find(Dialog);
        return $"settled {Settled}, dialog {dialog != null} ready {Asking}, piece {PiecePicked(meld)}, materia {MateriaPicked(meld)}, button {dialog != null && dialog->GetComponentButtonById(MeldButton) != null}";
    }

    public static bool Accept()
    {
        var prompt = Addons.Prompt(AgentId.MateriaAttach);
        Addons.Fire(prompt, Yes);
        return prompt != null;
    }

    public static void Dismiss() => Addons.Close(Dialog);

    public static void Close()
    {
        Dismiss();
        Addons.Close(Window);
    }

    private static bool IsPiece(InventoryItem* item, Meld meld) =>
        item != null && item->Container == InventoryType.EquippedItems && item->Slot == meld.Slot && item->GetBaseItemId() == meld.Item;

    private static InventoryItem* Picked(AgentMateriaAttach.MateriaAttachEntry** rows, int row, int count) =>
        rows != null && row >= 0 && row < count && rows[row] != null ? rows[row]->Item : null;

    private static bool Pick(int list, AgentMateriaAttach.MateriaAttachEntry** rows, int count, Wanted wanted)
    {
        for (var row = 0; row < count; row++)
        {
            var item = Picked(rows, row, count);
            if (item == null || !wanted(item))
                continue;
            Addons.Fire(Addons.Ready(Window), list, row, 1, 0);
            return true;
        }
        return false;
    }
}
