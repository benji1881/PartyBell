using System;
using System.Threading;
using System.Threading.Tasks;

namespace PartyBell;

// Reads and drives the game on its framework thread, and waits for it between steps.
internal static class Frames
{
    private static readonly TimeSpan Interval = TimeSpan.FromMilliseconds(100);

    public static Task<T> Game<T>(Func<T> read) => Services.Framework.RunOnFrameworkThread(read);

    public static Task Game(Action act) => Services.Framework.RunOnFrameworkThread(act);

    public static async Task<bool> Until(Func<bool> done, TimeSpan limit, CancellationToken stop = default)
    {
        for (var until = DateTime.UtcNow + limit; ; await Task.Delay(Interval, stop))
        {
            stop.ThrowIfCancellationRequested();
            if (await Game(done))
                return true;
            if (DateTime.UtcNow >= until)
                return false;
        }
    }
}
