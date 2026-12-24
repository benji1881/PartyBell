using System;
using System.Threading.Tasks;

namespace PartyBell;

// How a phone request ended: no reason when it worked, and the game's own words when the game turned it down.
internal readonly record struct Outcome(string? Reason, string Error = "");

// Matches the errors the game shows with the phone request that caused them.
internal sealed class GameErrors
{
    private static readonly TimeSpan Window = TimeSpan.FromSeconds(2);
    private static readonly TimeSpan Interval = TimeSpan.FromMilliseconds(100);

    private sealed record Entry(string Text, DateTime At);

    private volatile Entry? last;

    public void Add(string text)
    {
        if (text.Length > 0)
            last = new Entry(text, DateTime.UtcNow);
    }

    // For requests the game can still turn down after taking them.
    public Task<Outcome> Watch(Func<Task<string?>> request) => Explain(async () =>
    {
        var start = DateTime.UtcNow;
        var reason = await request();
        if (reason != null)
            return reason;
        for (var until = DateTime.UtcNow + Window; DateTime.UtcNow < until; await Task.Delay(Interval))
        {
            if (Since(start).Length > 0)
                return Reason.Game;
        }
        return null;
    });

    // For requests that only succeed once the game has confirmed them.
    public async Task<Outcome> Explain(Func<Task<string?>> request, string? only = null)
    {
        var start = DateTime.UtcNow;
        var reason = await request();
        var error = reason == null || (only != null && reason != only) ? "" : Since(start);
        return error.Length == 0 ? new Outcome(reason) : new Outcome(Reason.Game, error);
    }

    private string Since(DateTime start) => last is { } entry && entry.At >= start ? entry.Text : "";
}
