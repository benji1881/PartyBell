using System;
using System.Linq;
using System.Text;
using Xunit;

namespace PartyBell;

public sealed class BeaconReplyTests
{
    // The app opens this same answer in CryptoTest.kt.
    [Fact]
    public void SealsTheCharacterForThePhoneThatAsked()
    {
        var secret = Enumerable.Range(0, 32).Select(i => (byte)i).ToArray();
        var probe = Encoding.ASCII.GetBytes("PartyBell#abcd1234").Concat(Enumerable.Range(0, 8).Select(i => (byte)i)).ToArray();
        var nonce = Enumerable.Range(1, 12).Select(i => (byte)i).ToArray();

        Assert.Equal("506172747942656C6C3D0102030405060708090A0B0C138632CB0D240EA6C5BF24E97A1D7B2DBA417637AC6F8F1646579DD016F8E18D3D14", Convert.ToHexString(BeaconReply.Seal(secret, probe, "Name Surname@World", nonce)));
    }
}
