using System;
using System.Collections.Generic;
using System.Linq;
using Xunit;

namespace PartyBell;

public sealed class MeldPlanTests
{
    private static readonly Dictionary<int, uint> Fees = new() { [0] = 100, [1] = 250, [2] = 400 };

    [Fact]
    public void KeepsOnlyTheHighestGradeThatFits() =>
        Assert.Equal([3u, 4u], MeldPlan.Top([1u, 2u, 3u, 4u], new Dictionary<uint, int> { [1] = 10, [2] = 10, [3] = 11, [4] = 11 }));

    [Fact]
    public void KeepsNothingWhenNothingFits() =>
        Assert.Empty(MeldPlan.Top([], new Dictionary<uint, int>()));

    [Theory]
    [InlineData(new uint[] { 1, 1 }, new uint[] { 1, 1 }, 0)]
    [InlineData(new uint[] { 1, 1 }, new uint[] { 1, 2 }, 1)]
    [InlineData(new uint[] { 1, 1 }, new uint[] { 2, 1 }, 2)]
    [InlineData(new uint[] { 1, 2 }, new uint[] { 2 }, 0)]
    [InlineData(new uint[] { 1 }, new uint[] { 1, 1 }, 1)]
    [InlineData(new uint[] { 1 }, new uint[0], 0)]
    public void PullsEveryMateriaFromTheFirstWrongOne(uint[] wanted, uint[] now, int pulls) =>
        Assert.Equal(pulls, MeldPlan.Pulls(wanted, now));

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
    public void APieceGetsWhatTheSetStillWantsInItsFreeSlots() => Assert.Equal([7u], MeldPlan.Left([5u, 7u, 9u], [5u], 2));

    [Fact]
    public void APieceWithOtherMateriaGetsNothing() => Assert.Empty(MeldPlan.Left([5u, 7u], [9u], 2));

    [Fact]
    public void FreeSlotsTakeWhatAddsTheMostUntilNothingAddsMore()
    {
        var left = new Dictionary<uint, int> { [5] = 1, [7] = 2 };
        Assert.Equal([7u, 5u], MeldPlan.Fill(3, [5u, 7u], left, picked => Math.Min(picked.Count(id => id == 7), 1) * 10 + picked.Count(id => id == 5)));
        Assert.Equal(0, left[5]);
        Assert.Equal(1, left[7]);
    }

    [Fact]
    public void NoMeldsCostNothing() => Assert.Equal(0, MeldPlan.Fee([], Fees));

    [Fact]
    public void AnUnknownGradeCostsNothing() => Assert.Equal(250, MeldPlan.Fee([1, 9], Fees));
}
