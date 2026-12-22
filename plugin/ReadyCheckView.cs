using System.Collections.Generic;

namespace PartyBell;

// The ready check as phones show it while it runs and shortly after it ends.
internal sealed record ReadyCheckView(string State, long Expires, bool Actions, int Count, IReadOnlyList<string> Names)
{
    public const string Asking = "asking";
    public const string Ready = "ready";
    public const string NotReady = "notready";
    public const string Waiting = "waiting";
    public const string Done = "done";
}
