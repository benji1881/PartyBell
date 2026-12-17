using System.IO;
using System.Net;
using System.Text;
using System.Threading.Tasks;
using Xunit;

namespace PartyBell;

public sealed class NetworkTests
{
    [Theory]
    [InlineData("10.0.0.5", true)]
    [InlineData("172.16.0.1", true)]
    [InlineData("172.32.0.1", false)]
    [InlineData("192.168.1.20", true)]
    [InlineData("192.169.1.20", false)]
    [InlineData("100.64.0.1", false)]
    [InlineData("8.8.8.8", false)]
    public void OnlyPrivateAddressesAreHome(string address, bool home) => Assert.Equal(home, Network.IsHome(IPAddress.Parse(address)));

    [Theory]
    [InlineData("GET / HTTP/1.1\r\nSec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n\r\n", true, "Sec-WebSocket-Accept: s3pPLMBiTxaQ9kYGzzhZRbK+xOo=")]
    [InlineData("GET /other HTTP/1.1\r\nSec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n\r\n", false, "404 Not Found")]
    [InlineData("GET / HTTP/1.1\r\nHost: pc\r\n\r\n", false, "400 Bad Request")]
    [InlineData("GET / HTTP/1.1\r\n", false, "400 Bad Request")]
    public async Task UpgradesOnlyWebSocketRequests(string request, bool accepted, string reply)
    {
        using var stream = new MemoryStream();
        stream.Write(Encoding.ASCII.GetBytes(request));
        stream.Position = 0;

        Assert.Equal(accepted, await WebSocketUpgrade.Accept(stream, TestContext.Current.CancellationToken));
        Assert.Contains(reply, Encoding.ASCII.GetString(stream.ToArray()), System.StringComparison.Ordinal);
    }
}
