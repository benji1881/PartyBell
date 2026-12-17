using System;
using System.Threading.Tasks;

namespace PartyBell;

// Runs a phone request on the game thread, or turns it down when its setting is off.
internal static class PhoneGate
{
    private static readonly TimeSpan Timeout = TimeSpan.FromSeconds(5);
    private static readonly TimeSpan Interval = TimeSpan.FromMilliseconds(200);

    public static Task<string?> Run(bool allowed, Func<string?> action) =>
        allowed ? Services.Framework.RunOnFrameworkThread(action) : Task.FromResult<string?>(Reason.Disabled);

    public static Task<string?> Run(bool allowed, Func<Task<string?>> action) =>
        allowed ? Services.Framework.RunOnFrameworkThread<Task<string?>>(action).Unwrap() : Task.FromResult<string?>(Reason.Disabled);

    // For actions that only count once the game shows they went through.
    public static async Task<string?> Run(bool allowed, Func<string?> action, Func<bool> done)
    {
        if (await Run(allowed, action) is { } reason)
            return reason;
        for (var until = DateTime.UtcNow + Timeout; DateTime.UtcNow < until; await Task.Delay(Interval))
        {
            if (await Services.Framework.RunOnFrameworkThread(done))
                return null;
        }
        return Reason.Failed;
    }
}
