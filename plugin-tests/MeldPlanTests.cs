using System.Collections.Generic;
using Xunit;

namespace PartyBell;

public sealed class MeldPlanTests
{
    private static readonly Dictionary<int, uint> Fees = new() { [0] = 100, [1] = 250, [2] = 400 };

    [Fact]
    public void ACrafterMeldsPiecesUpToTheirLevel()
    {
        Assert.True(MeldPlan.Alone(true, 90, 90));
        Assert.True(MeldPlan.Alone(true, 100, 1));
    }

    [Fact]
    public void AHigherPieceNeedsAMelder() => Assert.False(MeldPlan.Alone(true, 89, 90));

    [Fact]
    public void WithoutMeldingUnlockedEveryPieceNeedsAMelder() => Assert.False(MeldPlan.Alone(false, 100, 1));

    [Fact]
    public void TheFeeAddsUpEveryMeld() => Assert.Equal(900, MeldPlan.Fee([0, 2, 2], Fees));

    [Fact]
    public void OnlyAsManyMeldsAsThereIsMateriaCount() =>
        Assert.Equal([5u, 5u, 7u], MeldPlan.Held([5u, 5u, 5u, 7u, 9u], id => id, id => id == 5 ? 2 : id == 7 ? 3 : 0));

    [Fact]
    public void NoMeldsCostNothing() => Assert.Equal(0, MeldPlan.Fee([], Fees));

    [Fact]
    public void AnUnknownGradeCostsNothing() => Assert.Equal(250, MeldPlan.Fee([1, 9], Fees));
}
