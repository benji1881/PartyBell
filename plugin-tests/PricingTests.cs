using System.Collections.Generic;
using Xunit;

namespace PartyBell;

public sealed class PricingTests
{
    private const uint Stone = 1, Book = 2, Base = 10, Twine = 11, Upgraded = 12, Raid = 13;

    private static readonly Dictionary<uint, Cost[]> Recipes = new()
    {
        [Base] = [new(Stone, 825)],
        [Twine] = [new(Book, 4)],
        [Upgraded] = [new(Base, 1), new(Twine, 1)],
        [Raid] = [new(Book, 6)],
    };

    private static Pricing Shop(Dictionary<uint, int>? held = null) =>
        new((item, _) => Recipes.GetValueOrDefault(item), item => held?.GetValueOrDefault(item) ?? 0);

    [Fact]
    public void APieceCostsWhatItsShopAsks() =>
        Assert.Equal(new Dictionary<uint, int> { [Book] = 6 }, Shop().Of(Raid));

    [Fact]
    public void AnUpgradedPieceCostsItsBasePieceAndItsUpgradeItem() =>
        Assert.Equal(new Dictionary<uint, int> { [Stone] = 825, [Book] = 4 }, Shop().Of(Upgraded));

    [Fact]
    public void ABasePieceAlreadyOwnedIsNotPaidAgain() =>
        Assert.Equal(new Dictionary<uint, int> { [Book] = 4 }, Shop(new() { [Base] = 1 }).Of(Upgraded));

    [Fact]
    public void AnOwnedUpgradeItemCoversOnlyOnePiece()
    {
        var shop = Shop(new() { [Twine] = 1 });
        Assert.Equal(new Dictionary<uint, int> { [Stone] = 825 }, shop.Of(Upgraded));
        Assert.Equal(new Dictionary<uint, int> { [Stone] = 825, [Book] = 4 }, shop.Of(Upgraded));
    }

    [Fact]
    public void APieceNoShopSellsCostsNothing() =>
        Assert.Empty(Shop().Of(99));

    [Theory]
    [InlineData(0, 450, 450, 0)]
    [InlineData(180, 450, 180, 1)]
    [InlineData(181, 450, 180, 2)]
    [InlineData(1125, 450, 180, 4)]
    [InlineData(500, 450, 0, 3)]
    [InlineData(3, 1, 1, 3)]
    [InlineData(300, 0, 0, 0)]
    public void WeeksCountThisWeekFirst(int missing, int cap, int left, int weeks) =>
        Assert.Equal(weeks, Pricing.Weeks(missing, cap, left));
}
