using System.Collections.Generic;
using System.Linq;
using System.Numerics;
using Xunit;

namespace PartyBell;

public sealed class MelderPickTests
{
    private static readonly Melder Harbor = Place(129, 8, 129, 49, 53, 128, 129);
    private static readonly Melder Desert = Place(131, 9, 130, 125, 20, 130, 131);
    private static readonly Melder Forest = Place(133, 2, 132, 26, 74, 132, 133);
    private static readonly Melder Lost = Place(500, 0, 0, 0, 0, 500);
    private static readonly Melder[] All = [Harbor, Desert, Forest, Lost];

    private static Melder Place(uint territory, uint aetheryte, uint hub, uint shard, float distance, params uint[] town) =>
        new(territory, Vector3.Zero, aetheryte, hub, shard, distance, town.ToHashSet());

    private static List<Melder> Reachable(uint here, params uint[] attuned) => MelderPick.Reachable(All, here, attuned.Contains);

    [Fact]
    public void ATownIsReachableThroughTheMainAetheryteOfItsAethernet() => Assert.Equal([Desert, Forest], Reachable(1, 9, 2));

    [Fact]
    public void TheTownTheCharacterStandsInIsReachableWithoutAnAetheryte() => Assert.Equal([Lost], Reachable(500));

    [Fact]
    public void ATownWithoutAnAetheryteIsOutOfReachFromElsewhere() => Assert.Empty(Reachable(1));

    [Fact]
    public void TheClosestIsTheShortestWalk() => Assert.Equal((Desert, false), MelderPick.Choose(Reachable(1, 8, 9, 2), 1, 0));

    [Fact]
    public void TheMelderOfTheCurrentTerritoryWins() => Assert.Equal((Forest, false), MelderPick.Choose(Reachable(133, 8, 9, 2), 133, 0));

    [Fact]
    public void TheTownTheCharacterIsInWinsOverAShorterWalk() => Assert.Equal((Forest, false), MelderPick.Choose(Reachable(132, 8, 9, 2), 132, 0));

    [Fact]
    public void TheAskedTownIsTaken() => Assert.Equal((Harbor, false), MelderPick.Choose(Reachable(1, 8, 9, 2), 1, 129));

    [Fact]
    public void AnAskedTownOutOfReachFallsBackToTheClosest() => Assert.Equal((Desert, true), MelderPick.Choose(Reachable(1, 9, 2), 1, 129));

    [Fact]
    public void NoReachableTownGivesNoMelder() => Assert.Equal((null, true), MelderPick.Choose(Reachable(1), 1, 129));
}
