using System;
using System.Collections.Generic;
using System.Linq;
using Xunit;

namespace PartyBell;

public sealed class PartyTrackerTests
{
    private static readonly Member Self = Player("Self");
    private readonly PartyTracker tracker = new();
    private DateTime now = DateTime.UnixEpoch;

    [Fact]
    public void ReportsWhoJoinedAndLeft()
    {
        Settle(Self, Player("A"));

        Assert.Equal(["joined B"], Settle(Self, Player("A"), Player("B")));
        Assert.Equal(["left A"], Settle(Self, Player("B")));
    }

    [Fact]
    public void ReportsAFullParty()
    {
        Settle(Self);

        Assert.Equal("full ", Settle([Self, .. Enumerable.Range(0, 7).Select(i => Player($"P{i}"))]).Last());
    }

    [Fact]
    public void ReportsADisbandedPartyOnce()
    {
        Settle(Self, Player("A"), Player("B"));

        Assert.Equal(["disbanded "], Settle(Self));
    }

    [Fact]
    public void IgnoresAChangeThatDoesNotLast()
    {
        Settle(Self, Player("A"));
        var events = new List<PartyEvent>();

        Assert.False(tracker.Update(new PartySnapshot([Self], 8), Self.Key, now, false, false, events));
        Assert.Empty(Settle(Self, Player("A")));
        Assert.Empty(events);
    }

    private List<string> Settle(params Member[] members)
    {
        var events = new List<PartyEvent>();
        var snapshot = new PartySnapshot(members, 8);
        tracker.Update(snapshot, Self.Key, now, false, false, events);
        now += TimeSpan.FromSeconds(2);
        tracker.Update(snapshot, Self.Key, now, false, false, events);
        return events.Select(e => $"{e.Kind} {e.Member?.Name}").ToList();
    }

    private static Member Player(string name) => new(name, "World", "WAR", 1, 100, false, 0);
}
