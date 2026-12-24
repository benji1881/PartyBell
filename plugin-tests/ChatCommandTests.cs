using Xunit;

namespace PartyBell;

public sealed class ChatCommandTests
{
    [Fact]
    public void NoArgumentTogglesTheWindow()
    {
        Assert.Equal(ChatCommandKind.Toggle, ChatCommand.Parse(""));
        Assert.Equal(ChatCommandKind.Toggle, ChatCommand.Parse("  "));
    }

    [Fact]
    public void ReadsTheSubcommands()
    {
        Assert.Equal(ChatCommandKind.AutoMeld, ChatCommand.Parse("automeld"));
        Assert.Equal(ChatCommandKind.AutoMeld, ChatCommand.Parse(" AutoMeld "));
        Assert.Equal(ChatCommandKind.Stop, ChatCommand.Parse("stop"));
    }

    [Fact]
    public void AnythingElseAsksForTheUsage()
    {
        Assert.Equal(ChatCommandKind.Usage, ChatCommand.Parse("help"));
        Assert.Equal(ChatCommandKind.Usage, ChatCommand.Parse("automeld now"));
    }

    [Fact]
    public void SaysHowTheMeldWent()
    {
        Assert.Equal("Melded 5 materia.", CommandTexts.Melded(null, 5, 0));
        Assert.Equal("Melded 5 materia, 2 still to meld.", CommandTexts.Melded(null, 5, 2));
        Assert.Equal("The materia to meld isn't in your inventory.", CommandTexts.Melded(Reason.Nothing, 0, 4));
        Assert.Equal("Nothing to meld into the gear you're wearing.", CommandTexts.Melded(Reason.Nothing, 0, 0));
        Assert.Equal("Melded 1 materia. Melding stopped.", CommandTexts.Melded(Reason.Stopped, 1, 2));
        Assert.Equal("Couldn't get to the materia melder.", CommandTexts.Melded(Reason.Unreachable, 0, 2));
    }
}
