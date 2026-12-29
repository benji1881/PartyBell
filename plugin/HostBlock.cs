using System;
using System.Threading.Tasks;
using FFXIVClientStructs.FFXIV.Client.UI.Agent;
using FFXIVClientStructs.FFXIV.Client.UI.Info;
using FFXIVClientStructs.FFXIV.Component.GUI;
using Sheets = Lumina.Excel.Sheets;

namespace PartyBell;

internal sealed record Host(ulong Account, ulong Content);

// Adds the host of a listing to the game's blacklist, through the listing's own menu in the Party Finder.
internal sealed unsafe class HostBlock
{
    private const string Window = "LookingForGroup";
    private const string Menu = "ContextMenu";
    private const uint Label = 59;
    private const int OpenMenu = 11;
    private const int Flag = 1;
    private const int Choose = 0;
    private const int Yes = 0;
    private const int FirstEntry = 8;
    private const byte Clear = 0;
    private const byte Solid = 255;
    private static readonly TimeSpan Timeout = TimeSpan.FromSeconds(10);

    private enum Stage
    {
        Find,
        Pick,
        Confirm,
        Check,
    }

    private TaskCompletionSource<string?>? running;
    private ulong listing;
    private Host host = new(0, 0);
    private Action? done;
    private Stage stage;
    private int tried;
    private bool opened;
    private bool frame;
    private bool popup;
    private bool question;
    private DateTime by;

    private static AgentContext* Context => AgentContext.Instance();

    public Task<string?> Start(ulong id, Host? target, Action blocked)
    {
        var reason = running != null ? Reason.Busy
            : GameState.FinderBlocked() ?? (target == null ? Reason.NotFound : Addons.AnyPrompt() || Addons.Open(Menu) ? Reason.WindowOpen : null);
        if (reason != null)
            return Task.FromResult<string?>(reason);
        opened = !Addons.Open(Window);
        if (opened)
            AgentModule.Instance()->GetAgentByInternalId(AgentId.LookingForGroup)->Show();
        running = new TaskCompletionSource<string?>();
        listing = id;
        host = target!;
        done = blocked;
        stage = Stage.Find;
        tried = 0;
        by = DateTime.UtcNow + Timeout;
        return running.Task;
    }

    public void Step(DateTime now)
    {
        if (running == null)
            return;
        if (now > by)
        {
            Finish(stage == Stage.Find ? Reason.NotFound : Reason.Timeout);
            return;
        }
        Veil();
        switch (stage)
        {
            case Stage.Find:
                Find();
                break;
            case Stage.Pick:
                Pick();
                break;
            case Stage.Confirm:
                Confirm();
                break;
            default:
                if (Listed())
                    Finish(null);
                break;
        }
    }

    public void Reset() => Finish(Reason.NotReady);

    private void Find()
    {
        var window = Addons.Ready(Window);
        var agent = AgentLookingForGroup.Instance();
        if (window == null || agent == null || Addons.AnyPrompt() || Addons.Open(Menu))
            return;
        int shown = agent->NumberOfListingsDisplayed;
        var first = agent->Listings.ListingIds.IndexOf(listing);
        if (first < 0 || first >= shown)
            return;
        if (tried >= shown)
        {
            Finish(Reason.NotFound);
            return;
        }
        Addons.Fire(window, OpenMenu, (first + tried) % shown, Flag);
        stage = Stage.Pick;
    }

    private void Pick()
    {
        var menu = Addons.Ready(Menu);
        if (menu == null)
            return;
        if (Context->TargetContentId != host.Content)
        {
            Addons.Close(Menu);
            tried++;
            stage = Stage.Find;
            return;
        }
        var entry = Entry(menu);
        if (entry < 0)
        {
            Finish(Reason.Refused);
            return;
        }
        Addons.Fire(menu, Choose, entry, 0, 0, 0);
        stage = Stage.Confirm;
    }

    private void Confirm()
    {
        var prompt = Addons.Prompt(Context->YesNoAddon);
        if (prompt == null)
            return;
        if (Context->YesNoTargetContentId != host.Content)
        {
            Finish(Reason.Refused);
            return;
        }
        prompt->FireCallbackInt(Yes);
        stage = Stage.Check;
    }

    private void Veil()
    {
        if (opened)
            Dim(Addons.Find(Window), ref frame);
        Dim(Addons.Find(Menu), ref popup);
        if (stage >= Stage.Confirm)
            Dim(Addons.Prompt(Context->YesNoAddon), ref question);
    }

    private void Unveil()
    {
        Show(Addons.Find(Window), ref frame);
        Show(Addons.Find(Menu), ref popup);
        Show(Addons.Prompt(Context->YesNoAddon), ref question);
    }

    private static void Dim(AtkUnitBase* addon, ref bool dimmed)
    {
        if (addon == null || addon->RootNode == null)
            return;
        dimmed = true;
        addon->SetAlpha(Clear);
    }

    private static void Show(AtkUnitBase* addon, ref bool dimmed)
    {
        if (dimmed && addon != null && addon->RootNode != null)
            addon->SetAlpha(Solid);
        dimmed = false;
    }

    private bool Listed()
    {
        var blacklist = InfoProxyBlacklist.Instance();
        return blacklist != null && blacklist->GetBlockResultType(host.Account, host.Content) != InfoProxyBlacklist.BlockResultType.NotBlocked;
    }

    private static int Entry(AtkUnitBase* menu)
    {
        var label = Services.DataManager.GetExcelSheet<Sheets.Addon>().GetRowOrDefault(Label)?.Text.ExtractText() ?? "";
        var values = menu->AtkValuesSpan;
        var count = values.Length > 0 && values[0].Type == AtkValueType.UInt ? (int)values[0].UInt : 0;
        for (var entry = 0; label.Length > 0 && entry < count && FirstEntry + entry < values.Length; entry++)
        {
            if (Addons.Named(values[FirstEntry + entry], label))
                return entry;
        }
        return -1;
    }

    private void Finish(string? reason)
    {
        var task = running;
        if (task == null)
            return;
        running = null;
        if (stage == Stage.Pick)
            Addons.Close(Menu);
        if (opened)
            Addons.Close(Window);
        Unveil();
        if (reason == null)
            done?.Invoke();
        task.TrySetResult(reason);
    }
}
