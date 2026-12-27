using System;
using System.Threading.Tasks;

namespace PartyBell;

// Runs a phone request on the game thread.
internal static class PhoneGate
{
    private static readonly TimeSpan Timeout = TimeSpan.FromSeconds(5);
    private static readonly TimeSpan Interval = TimeSpan.FromMilliseconds(200);

    public static Task<string?> Run(Func<string?> action) => Services.Framework.RunOnFrameworkThread(action);

    public static Task<string?> Run(Func<Task<string?>> action) => Services.Framework.RunOnFrameworkThread<Task<string?>>(action).Unwrap();

    // For actions that only count once the game shows they went through.
    public static async Task<string?> Run(Func<string?> action, Func<bool> done)
    {
        if (await Run(action) is { } reason)
            return reason;
        for (var until = DateTime.UtcNow + Timeout; DateTime.UtcNow < until; await Task.Delay(Interval))
        {
            if (await Services.Framework.RunOnFrameworkThread(done))
                return null;
        }
        return Reason.Failed;
    }
}
