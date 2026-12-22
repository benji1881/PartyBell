using System;
using System.Collections.Generic;
using System.Threading.Tasks;
using Dalamud.Hooking;
using FFXIVClientStructs.FFXIV.Client.UI.Agent;
using FFXIVClientStructs.FFXIV.Component.GUI;

namespace PartyBell;

internal sealed unsafe class ReadyCheck : IDisposable
{
    private static readonly TimeSpan MaxDuration = TimeSpan.FromSeconds(35);
    private static readonly TimeSpan StartDelay = TimeSpan.FromMilliseconds(500);
    private static readonly TimeSpan CheckTime = TimeSpan.FromSeconds(30);
    private static readonly TimeSpan ResultTime = TimeSpan.FromSeconds(15);
    private const int MinMembers = 2;
    private const string Command = "/readycheck";

    private readonly Feed feed;
    private readonly Configuration config;
    private readonly PartyTracker tracker;
    private readonly Hook<AgentReadyCheck.Delegates.InitiateReadyCheck>? startHook;
    private readonly Hook<AgentReadyCheck.Delegates.EndReadyCheck>? endHook;
    private bool started;
    private bool running;
    private DateTime startedAt;
    private DateTime resultUntil;
    private bool shown;
    private bool answerable;
    private ReadyCheckStatus own;

    public ReadyCheck(Feed feed, Configuration config, PartyTracker tracker)
    {
        this.feed = feed;
        this.config = config;
        this.tracker = tracker;
        try
        {
            startHook = Services.GameInteropProvider.HookFromAddress<AgentReadyCheck.Delegates.InitiateReadyCheck>(AgentReadyCheck.MemberFunctionPointers.InitiateReadyCheck, OnStart);
            endHook = Services.GameInteropProvider.HookFromAddress<AgentReadyCheck.Delegates.EndReadyCheck>(AgentReadyCheck.MemberFunctionPointers.EndReadyCheck, OnEnd);
            startHook.Enable();
            endHook.Enable();
        }
        catch (Exception e)
        {
            Services.Log.Error(e, "Ready checks are not available.");
        }
    }

    public void Dispose()
    {
        startHook?.Dispose();
        endHook?.Dispose();
    }

    public void Update()
    {
        if (started)
        {
            if (DateTime.UtcNow - startedAt < StartDelay)
                return;
            started = false;
            if (!InParty || Members() < MinMembers)
                return;
            running = true;
            own = OwnStatus();
            feed.Publish(Messages.ReadyCheck(own == ReadyCheckStatus.AwaitingResponse));
            Show();
            return;
        }
        if (!running)
        {
            if (DateTime.UtcNow > resultUntil)
                Hide();
            return;
        }
        if (!InParty)
        {
            Reset();
            return;
        }
        if (DateTime.UtcNow - startedAt > MaxDuration)
        {
            Finish();
            return;
        }

        var status = OwnStatus();
        if (status == own && answerable == config.AllowPhoneReadyCheck)
            return;
        if (own == ReadyCheckStatus.AwaitingResponse && status is ReadyCheckStatus.Ready or ReadyCheckStatus.NotReady)
            feed.Broadcast(Messages.Answered(status == ReadyCheckStatus.Ready, new Outcome(null)));
        own = status;
        Show();
    }

    public void Reset()
    {
        Hide();
        if (!started && !running)
            return;
        started = false;
        running = false;
        feed.Broadcast(Messages.Dismiss(AlertKind.ReadyCheck));
    }

    public Task<string?> Answer(bool ready) => PhoneGate.Run(config.AllowPhoneReadyCheck, () => Click(ready), () => !running || OwnStatus() != ReadyCheckStatus.AwaitingResponse);

    public Task<string?> Start() => PhoneGate.Run(config.AllowPhoneStartReadyCheck, Begin, () => started || running);

    private void OnStart(AgentReadyCheck* agent)
    {
        startHook!.Original(agent);
        started = true;
        startedAt = DateTime.UtcNow;
    }

    private void OnEnd(AgentReadyCheck* agent)
    {
        endHook!.Original(agent);
        started = false;
        if (running)
            Finish();
    }

    private bool InParty => tracker.Current is { Members.Count: >= MinMembers };

    private void Finish()
    {
        running = false;
        if (!InParty || Members() < MinMembers)
        {
            Hide();
            feed.Broadcast(Messages.Dismiss(AlertKind.ReadyCheck));
            return;
        }
        var notReady = 0;
        var names = new List<string>();
        foreach (var entry in AgentReadyCheck.Instance()->ReadyCheckEntries)
        {
            if (entry.ContentId == 0 || entry.Status == ReadyCheckStatus.Ready)
                continue;
            notReady++;
            if (PartyReader.NameOf(entry.ContentId) is { } name)
                names.Add(name);
        }
        feed.Publish(Messages.ReadyCheckDone(notReady, names));
        resultUntil = DateTime.UtcNow + ResultTime;
        Show(new ReadyCheckView(ReadyCheckView.Done, Unix(resultUntil), false, notReady, names));
    }

    private string? Begin()
    {
        if (!Services.PlayerState.IsLoaded)
            return Reason.NotReady;
        if (tracker.Current is not { Members.Count: >= MinMembers } party)
            return Reason.NoParty;
        if (started || running)
            return Reason.Busy;
        if (startHook is not { IsEnabled: true })
            return Reason.Unsupported;
        return party.LedBy(Services.PlayerState.CharacterName) ? GameCommand.Run(Command) : Reason.NotLeader;
    }

    private void Show()
    {
        var state = own switch
        {
            ReadyCheckStatus.AwaitingResponse => ReadyCheckView.Asking,
            ReadyCheckStatus.Ready => ReadyCheckView.Ready,
            ReadyCheckStatus.NotReady => ReadyCheckView.NotReady,
            _ => ReadyCheckView.Waiting,
        };
        answerable = config.AllowPhoneReadyCheck;
        Show(new ReadyCheckView(state, Unix(startedAt + CheckTime), answerable, 0, []));
    }

    private void Show(ReadyCheckView view)
    {
        shown = true;
        feed.SetReadyCheck(Messages.ReadyState(view));
    }

    private void Hide()
    {
        if (!shown)
            return;
        shown = false;
        feed.SetReadyCheck(Messages.ReadyState(null));
    }

    private static long Unix(DateTime time) => new DateTimeOffset(time).ToUnixTimeMilliseconds();

    private string? Click(bool ready)
    {
        if (!running)
            return Reason.NoReadyCheck;
        if (OwnStatus() != ReadyCheckStatus.AwaitingResponse)
            return Reason.Answered;
        var prompt = Addons.Prompt(AgentId.ReadyCheck);
        if (prompt == null)
            return Reason.NoPrompt;

        var value = new AtkValue { Type = AtkValueType.Int, Int = ready ? 0 : 1 };
        prompt->FireCallback(1, &value, true);
        return null;
    }

    private static int Members()
    {
        var count = 0;
        foreach (var entry in AgentReadyCheck.Instance()->ReadyCheckEntries)
        {
            if (entry.ContentId != 0)
                count++;
        }
        return count;
    }

    private static ReadyCheckStatus OwnStatus()
    {
        var self = Services.PlayerState.ContentId;
        foreach (var entry in AgentReadyCheck.Instance()->ReadyCheckEntries)
        {
            if (entry.ContentId == self)
                return entry.Status;
        }
        return ReadyCheckStatus.Unknown;
    }
}
