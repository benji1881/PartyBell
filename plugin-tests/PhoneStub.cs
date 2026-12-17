using System;
using System.Net.WebSockets;
using System.Security.Cryptography;
using System.Text.Json;
using System.Threading.Tasks;
using Xunit;

namespace PartyBell;

// Plays the phone's side of the handshake.
internal static class PhoneStub
{
    public sealed record Result(Session? Session, WebSocketCloseStatus? Closed, byte[] ToPhone, byte[] ToPc);

    public static async Task<Result> Connect(PairedPhone[] phones, string id, byte[] secret, int version = SecureChannel.Version, bool tamper = false)
    {
        var token = TestContext.Current.CancellationToken;
        var (pcStream, phoneStream) = DuplexStream.Pair();
        using var pc = WebSocket.CreateFromStream(pcStream, new WebSocketCreationOptions { IsServer = true });
        using var phone = WebSocket.CreateFromStream(phoneStream, new WebSocketCreationOptions { IsServer = false });
        var accepting = SecureChannel.Authenticate(pc, phones, token);

        var buffer = new byte[4096];
        var received = await phone.ReceiveAsync(buffer.AsMemory(), token);
        using var challenge = JsonDocument.Parse(buffer.AsMemory(0, received.Count));
        var pcNonce = challenge.RootElement.GetProperty("nonce").GetBytesFromBase64();
        var pcKey = challenge.RootElement.GetProperty("ephemeral").GetBytesFromBase64();

        using var ephemeral = ECDiffieHellman.Create(ECCurve.NamedCurves.nistP256);
        var key = ephemeral.ExportSubjectPublicKeyInfo();
        var nonce = RandomNumberGenerator.GetBytes(16);
        byte[] salt = [.. pcNonce, .. nonce, .. pcKey, .. key];
        byte[] message = [.. "partybell phone"u8, .. salt];
        var proof = HMACSHA256.HashData(secret, message);
        if (tamper)
            proof[0] ^= 1;
        var hello = JsonSerializer.SerializeToUtf8Bytes(new { v = version, id, nonce, ephemeral = key, proof, icons = "1" });
        await phone.SendAsync(hello.AsMemory(), WebSocketMessageType.Text, true, token);

        var session = await accepting;
        if (session == null)
        {
            await phone.ReceiveAsync(buffer.AsMemory(), token);
            return new Result(null, phone.CloseStatus, [], []);
        }
        using var pcPublic = ECDiffieHellman.Create();
        pcPublic.ImportSubjectPublicKeyInfo(pcKey, out _);
        byte[] material = [.. secret, .. ephemeral.DeriveRawSecretAgreement(pcPublic.PublicKey)];
        return new Result(session, null, Derive(material, salt, "partybell to phone"u8.ToArray()), Derive(material, salt, "partybell to pc"u8.ToArray()));
    }

    private static byte[] Derive(byte[] material, byte[] salt, byte[] label) => HKDF.DeriveKey(HashAlgorithmName.SHA256, material, 32, salt, label);
}
