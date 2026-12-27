using Xunit;

namespace PartyBell;

public sealed class CofferTests
{
    private const uint Body = 26559;
    private const uint Ring = 26567;
    private const uint Weapon = 26557;
    private const string Box = "Made-up Set Chest Box (IL 790)";

    [Fact]
    public void ACofferGivesThePieceOfItsSlotLevelAndSet() => Assert.True(Coffer.Gives(Body, Box, 3, "Made-up Coat", 790));

    [Fact]
    public void AnotherSlotIsNotGiven() => Assert.False(Coffer.Gives(Body, Box, 6, "Made-up Trousers", 790));

    [Fact]
    public void AnotherItemLevelIsNotGiven() => Assert.False(Coffer.Gives(Body, Box, 3, "Made-up Coat", 780));

    [Fact]
    public void AnotherSetIsNotGiven() => Assert.False(Coffer.Gives(Body, Box, 3, "Other Coat", 790));

    [Fact]
    public void ARingCofferFillsEitherFinger()
    {
        Assert.True(Coffer.Gives(Ring, "Made-up Ring Box (IL 790)", 11, "Made-up Ring", 790));
        Assert.True(Coffer.Gives(Ring, "Made-up Ring Box (IL 790)", 12, "Made-up Ring", 790));
    }

    [Fact]
    public void AWeaponCofferGivesTheMainAndTheOffHand()
    {
        Assert.True(Coffer.Gives(Weapon, "Made-up Weapon Box (IL 795)", 0, "Made-up Sword", 795));
        Assert.True(Coffer.Gives(Weapon, "Made-up Weapon Box (IL 795)", 1, "Made-up Shield", 795));
    }

    [Fact]
    public void AnItemThatIsNoSlotCofferGivesNothing()
    {
        Assert.False(Coffer.Gives(1, Box, 3, "Made-up Coat", 790));
        Assert.False(Coffer.Gives(Body, "Made-up Box", 3, "Made-up Coat", 790));
        Assert.False(Coffer.Gives(Body, "", 3, "", 790));
    }
}
