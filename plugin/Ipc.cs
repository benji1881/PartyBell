using System;

namespace PartyBell;

// Asks another plugin. No answer means that plugin is not installed.
internal static class Ipc
{
    public static T? Ask<T>(string gate) where T : struct => Try(() => Services.PluginInterface.GetIpcSubscriber<T>(gate).InvokeFunc());

    public static void Tell(string gate) => Try(() =>
    {
        Services.PluginInterface.GetIpcSubscriber<object>(gate).InvokeAction();
        return true;
    });

    public static T? Try<T>(Func<T> ask) where T : struct
    {
        try
        {
            return ask();
        }
        catch (Exception)
        {
            return null;
        }
    }
}
