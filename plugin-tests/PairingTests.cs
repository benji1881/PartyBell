using System.Buffers.Text;
using Newtonsoft.Json;
using Xunit;

namespace PartyBell;

public sealed class PairingTests
{
    [Fact]
    public void NewPhonesGetTheirOwnFullSecret()
    {
        var phone = PairedPhone.Create();

        Assert.Equal(PairedPhone.SecretSize, Base64Url.DecodeFromChars(phone.Secret).Length);
        Assert.NotEqual(phone.Secret, PairedPhone.Create().Secret);
    }

    [Fact]
    public void SavedPhoneKeepsItsSecret()
    {
        var phone = PairedPhone.Create();

        Assert.Equal(phone.Secret, JsonConvert.DeserializeObject<PairedPhone>(JsonConvert.SerializeObject(phone))!.Secret);
    }

    [Fact]
    public void SecretSavedBeforeEncryptionIsRead() => Assert.Equal("secret", SecretStore.Unprotect("secret"));

    [Theory]
    [InlineData("dpapi:AAAA")]
    [InlineData("dpapi:not base64!")]
    public void UnreadableSecretIsEmpty(string saved) => Assert.Equal("", SecretStore.Unprotect(saved));

    [Fact]
    public void LinkHoldsEverythingThePhoneNeeds()
    {
        var phone = new PairedPhone { Id = "abcd1234", Secret = "secret" };

        Assert.Equal("partybell://pair?hosts=192.168.1.2,100.64.0.1&port=4748&first=4747&id=abcd1234&key=secret", PairingLink.Create(phone, ["192.168.1.2", "100.64.0.1"], 4748, 4747));
    }
}
