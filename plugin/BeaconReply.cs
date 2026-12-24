using System;
using System.Security.Cryptography;
using System.Text;

namespace PartyBell;

// The beacon's sealed answer to one probe. Keep in step with Discovery.kt.
internal static class BeaconReply
{
    public const int NonceSize = 12;
    private const int KeySize = 32;
    private static readonly byte[] Prefix = "PartyBell="u8.ToArray();
    private static readonly byte[] Label = "partybell beacon"u8.ToArray();

    public static byte[] Seal(byte[] secret, byte[] probe, string text, byte[] nonce)
    {
        var plain = Encoding.UTF8.GetBytes(text);
        var reply = new byte[Prefix.Length + NonceSize + plain.Length + Sealer.TagSize];
        Prefix.CopyTo(reply, 0);
        nonce.CopyTo(reply, Prefix.Length);
        var body = reply.AsSpan(Prefix.Length + NonceSize);
        using var aes = new AesGcm(HKDF.DeriveKey(HashAlgorithmName.SHA256, secret, KeySize, null, Label), Sealer.TagSize);
        aes.Encrypt(nonce, plain, body[..plain.Length], body[plain.Length..], probe);
        return reply;
    }
}
