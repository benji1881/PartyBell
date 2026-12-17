using System;
using System.Buffers.Text;
using System.Threading.Tasks;
using Xunit;

namespace PartyBell;

public sealed class SecureChannelTests
{
    private readonly PairedPhone phone = PairedPhone.Create();

    private byte[] Secret => Base64Url.DecodeFromChars(phone.Secret);

    [Fact]
    public async Task PairedPhoneSharesKeysWithThePc()
    {
        var result = await PhoneStub.Connect([PairedPhone.Create(), phone], phone.Id, Secret);

        Assert.NotNull(result.Session);
        Assert.Same(phone, result.Session.Phone);
        Assert.Equal(result.ToPhone, result.Session.SendKey);
        Assert.Equal(result.ToPc, result.Session.ReceiveKey);
        Assert.NotEqual(result.ToPhone, result.ToPc);
    }

    [Fact]
    public async Task WrongSecretIsRefused() => await Refused([phone], phone.Id, new byte[PairedPhone.SecretSize]);

    [Fact]
    public async Task UnknownPhoneIsRefused() => await Refused([phone], "unknown", Secret);

    [Fact]
    public async Task ChangedProofIsRefused()
    {
        var result = await PhoneStub.Connect([phone], phone.Id, Secret, tamper: true);

        Assert.Equal(SecureChannel.NotPaired, result.Closed);
    }

    [Theory]
    [InlineData("")]
    [InlineData("AAAA")]
    public async Task PhoneWithoutAFullSecretIsRefused(string secret)
    {
        phone.Secret = secret;
        await Refused([phone], phone.Id, Secret);
    }

    [Fact]
    public async Task PhoneWithAnInvalidSecretIsRefused()
    {
        phone.Secret = "not base64!";
        await Refused([phone], phone.Id, new byte[PairedPhone.SecretSize]);
    }

    [Fact]
    public async Task OtherVersionIsToldToUpdate()
    {
        var result = await PhoneStub.Connect([phone], phone.Id, Secret, SecureChannel.Version + 1);

        Assert.Equal(SecureChannel.UpdateNeeded, result.Closed);
    }

    private static async Task Refused(PairedPhone[] phones, string id, byte[] secret)
    {
        var result = await PhoneStub.Connect(phones, id, secret);

        Assert.Null(result.Session);
        Assert.Equal(SecureChannel.NotPaired, result.Closed);
    }
}
