using System.Text.Json;
using Xunit;

namespace PartyBell;

public sealed class MeldRequestTests
{
    [Fact]
    public void WithoutFieldsItGoesToTheClosestTown() => Assert.Equal(MeldRequest.Closest, Read("""{"type":"meld"}"""));

    [Fact]
    public void NamesItsTownAndWhetherToTravel() => Assert.Equal(new MeldRequest(131, false), Read("""{"type":"meld","town":131,"travel":false}"""));

    [Fact]
    public void NamesThePieceToFixAndWhetherCraftersMeld() => Assert.Equal(new MeldRequest(0, true, 7, false), Read("""{"type":"meld","travel":true,"fix":7,"crafters":false}"""));

    private static MeldRequest Read(string json) => MeldRequest.Read(JsonDocument.Parse(json).RootElement);
}
