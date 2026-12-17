using System.Threading.Tasks;
using Xunit;

namespace PartyBell;

public sealed class GameErrorsTests
{
    private const string Refusal = "Unable to invite. That player has already been invited to another party.";
    private readonly GameErrors errors = new();

    [Fact]
    public async Task ReportsAnErrorThatArrivesAfterTheRequest()
    {
        var outcome = errors.Watch(() => Task.FromResult<string?>(null));
        await Task.Delay(300, TestContext.Current.CancellationToken);
        errors.Add(Refusal);

        Assert.Equal(new Outcome(Reason.Game, Refusal), await outcome);
    }

    [Fact]
    public async Task IgnoresErrorsFromBeforeTheRequest()
    {
        errors.Add(Refusal);
        await Task.Delay(50, TestContext.Current.CancellationToken);

        Assert.Equal(new Outcome(null), await errors.Watch(() => Task.FromResult<string?>(null)));
        Assert.Equal(new Outcome(Reason.Timeout), await errors.Explain(() => Task.FromResult<string?>(Reason.Timeout)));
    }

    [Fact]
    public async Task ExplainsAFailureButNotAConfirmedSuccess()
    {
        Task<string?> Request(string? reason)
        {
            errors.Add(Refusal);
            return Task.FromResult(reason);
        }

        Assert.Equal(new Outcome(Reason.Game, Refusal), await errors.Explain(() => Request(Reason.Timeout)));
        Assert.Equal(new Outcome(null), await errors.Explain(() => Request(null)));
    }
}
