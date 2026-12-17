using System.Security.Cryptography;
using Xunit;

namespace PartyBell;

public sealed class SealerTests
{
    private static readonly byte[] Message = "ready check"u8.ToArray();
    private readonly Sealer pc;
    private readonly Sealer phone;

    public SealerTests()
    {
        var toPhone = RandomNumberGenerator.GetBytes(32);
        var toPc = RandomNumberGenerator.GetBytes(32);
        pc = new Sealer(new Session(new PairedPhone(), toPhone, toPc, ""));
        phone = new Sealer(new Session(new PairedPhone(), toPc, toPhone, ""));
    }

    [Fact]
    public void OpensWhatTheOtherSideSealed()
    {
        Assert.Equal(Message, phone.Open(pc.Seal(Message)));
        Assert.Equal(Message, phone.Open(pc.Seal(Message)));
        Assert.Equal(Message, pc.Open(phone.Seal(Message)));
    }

    [Fact]
    public void RefusesARepeatedMessage()
    {
        var first = pc.Seal(Message);

        Assert.NotNull(phone.Open(first));
        Assert.Null(phone.Open(first));
    }

    [Fact]
    public void RefusesAChangedMessage()
    {
        var changed = pc.Seal(Message);
        changed[0] ^= 1;

        Assert.Null(phone.Open(changed));
    }

    [Fact]
    public void RefusesAMessageShorterThanItsTag() => Assert.Null(phone.Open(new byte[Sealer.TagSize - 1]));
}
