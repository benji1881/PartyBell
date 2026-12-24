using System.Collections.Generic;

namespace PartyBell;

internal static class PairingLink
{
    public static string Create(PairedPhone phone, IEnumerable<string> hosts, int port, int first) =>
        $"partybell://pair?hosts={string.Join(',', hosts)}&port={port}&first={first}&id={phone.Id}&key={phone.Secret}";
}
