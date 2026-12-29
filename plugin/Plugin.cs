using System;
using System.Collections.Generic;
using System.Threading.Tasks;
using Dalamud.Game.Command;
using Dalamud.Interface.Windowing;
using Dalamud.Plugin;
using Dalamud.Plugin.Services;

namespace PartyBell;

public sealed class Plugin : IDalamudPlugin
{
    private static readonly string[] Commands = [ChatCommand.Name, ChatCommand.Alias];
    private static readonly TimeSpan ReadInterval = TimeSpan.FromMilliseconds(250);
    private static readonly TimeSpan ZoneGrace = TimeSpan.FromSeconds(8);
    private static readonly TimeSpan FriendInterval = TimeSpan.FromSeconds(2);
    private static readonly TimeSpan ShareInterval = TimeSpan.FromSeconds(5);

    private readonly Feed feed = new();
    private readonly PartyTracker tracker = new();
    private readonly List<PartyEvent> events = [];
    private readonly WindowSystem windows = new("PartyBell");
    private readonly PhoneServer server;
    private readonly ChatRelay chat;
    private readonly ReadyCheck readyCheck;
    private readonly DutyQueue queue;
    private readonly PartyFinder finder;
    private readonly BestInSlot bis;
    private readonly Materia materia;
    private readonly AutoMeld autoMeld;
    private readonly Probe probe = new();
    private readonly MainWindow window;
    private readonly Configuration config;
    private DateTime nextRead;
    private DateTime zonedAt;
    private DateTime nextFriends;
    private DateTime nextShare;
    private bool loggedIn;

    public Plugin(IDalamudPluginInterface pluginInterface)
    {
        pluginInterface.Create<Services>();
        config = pluginInterface.GetPluginConfig() as Configuration ?? new Configuration();
        config.Set(() => { });

        readyCheck = new ReadyCheck(feed, config, tracker);
        queue = new DutyQueue(feed);
        finder = new PartyFinder(feed, config, tracker);
        var errors = new GameErrors();
        var sender = new ChatSender(tracker, errors);
        bis = new BestInSlot(config);
        materia = new Materia(config, bis, feed);
        autoMeld = new AutoMeld(bis, materia);
        server = new PhoneServer(feed, config, sender, readyCheck, new Inviter(tracker), finder, queue, bis, materia, errors);
        chat = new ChatRelay(config, feed, tracker, sender, errors);
        window = new MainWindow(config, server, feed);
        windows.AddWindow(window);
        server.Restart();

        pluginInterface.UiBuilder.Draw += windows.Draw;
        pluginInterface.UiBuilder.OpenMainUi += window.Toggle;
        pluginInterface.UiBuilder.OpenConfigUi += window.Toggle;
        foreach (var command in Commands)
            Services.CommandManager.AddHandler(command, new CommandInfo(OnCommand) { HelpMessage = CommandTexts.Help });
        Services.Framework.Update += OnUpdate;
    }

    public void Dispose()
    {
        Services.Framework.Update -= OnUpdate;
        foreach (var command in Commands)
            Services.CommandManager.RemoveHandler(command);
        Services.PluginInterface.UiBuilder.Draw -= windows.Draw;
        Services.PluginInterface.UiBuilder.OpenMainUi -= window.Toggle;
        Services.PluginInterface.UiBuilder.OpenConfigUi -= window.Toggle;
        windows.RemoveAllWindows();
        probe.Dispose();
        materia.Stop();
        chat.Dispose();
        server.Dispose();
        readyCheck.Dispose();
        finder.Dispose();
    }

    private void OnCommand(string command, string arguments)
    {
        switch (ChatCommand.Parse(arguments))
        {
            case ChatCommandKind.Toggle:
                window.Toggle();
                break;
            case ChatCommandKind.AutoMeld:
                autoMeld.Start();
                break;
            case ChatCommandKind.Stop:
                autoMeld.Stop();
                break;
            case ChatCommandKind.Probe:
                AutoMeld.Say(probe.Toggle() ? CommandTexts.ProbeOn : CommandTexts.ProbeOff);
                break;
            default:
                AutoMeld.Say(CommandTexts.Usage);
                break;
        }
    }

    private void OnUpdate(IFramework framework)
    {
        readyCheck.Update();
        var now = DateTime.UtcNow;
        finder.Centre(now);
        if (now < nextRead)
            return;
        nextRead = now + ReadInterval;
        finder.Update(now);
        server.Character = Services.PlayerState.IsLoaded && Services.PlayerState.HomeWorld.ValueNullable is { } world
            ? $"{Services.PlayerState.CharacterName}@{world.Name.ExtractText()}"
            : "";
        if (now >= nextShare)
        {
            nextShare = now + ShareInterval;
            _ = Task.Run(Share);
        }

        if (!Services.PlayerState.IsLoaded)
        {
            zonedAt = now;
            if (tracker.Reset())
                feed.SetParty(Messages.Party(PartySnapshot.Empty));
            feed.SetFriends(Messages.Friends(null));
            feed.SetCompany(Messages.Company(false));
            SetCharacter(null);
            feed.SetBis(Messages.Bis(null, null));
            readyCheck.Reset();
            queue.Reset();
            if (loggedIn)
            {
                loggedIn = false;
                finder.Reset();
                feed.ClearAll();
            }
            return;
        }
        loggedIn = true;
        if (GameState.BetweenAreas)
        {
            zonedAt = now;
            return;
        }

        queue.Update();
        Storage.Watch();
        if (now >= nextFriends)
        {
            nextFriends = now + FriendInterval;
            feed.SetFriends(Messages.Friends(config.SendFriends && feed.Count > 0 ? FriendList.Read() : null));
            feed.SetCompany(Messages.Company(Company.IsMember));
            SetCharacter(feed.Count > 0 ? Character.Read() : null);
            feed.SetBis(feed.Count > 0 ? bis.Message() : Messages.Bis(null, null));
        }
        if (Services.PlayerState.HomeWorld.ValueNullable is not { } home)
            return;
        events.Clear();
        var selfKey = Member.KeyOf(Services.PlayerState.CharacterName, home.Name.ExtractText());
        var before = tracker.Current;
        if (!tracker.Update(PartyReader.Read(), selfKey, now, now - zonedAt < ZoneGrace, DutyQueue.Matched, events))
            return;

        if (before is not { Members.Count: > 1 } && tracker.Current!.Members.Count > 1)
            feed.ClearBefore(tracker.ChangedAt);

        feed.SetParty(Messages.Party(tracker.Current!));
        foreach (var e in events)
            feed.Publish(Messages.Event(e));
    }

    // Picks up phones paired or forgotten in another game client on this PC.
    private void Share()
    {
        if (config.Sync() || (!server.Running && config.Phones.Count > 0))
            _ = Services.Framework.RunOnFrameworkThread(server.Restart);
    }

    private void SetCharacter(Character? character) => feed.SetCharacter(Messages.Character(character));
}
