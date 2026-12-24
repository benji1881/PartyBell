using System;
using System.Threading.Tasks;
using static PartyBell.Frames;

namespace PartyBell;

// Runs meld all for the player who typed the chat command, and tells them in the game chat how it went.
internal sealed class AutoMeld(BestInSlot bis, Materia materia)
{
    public void Start() => _ = Run();

    public void Stop()
    {
        if (!materia.Stop())
            Say(CommandTexts.NoRun);
    }

    public static void Say(string text) => Services.ChatGui.Print(text, CommandTexts.Tag);

    private async Task Run()
    {
        var result = new MateriaResult();
        string? reason = Reason.Failed;
        try
        {
            if (!await bis.Ready())
            {
                await Game(() => Say(CommandTexts.NoSet));
                return;
            }
            reason = await materia.Meld(result, MeldRequest.Closest, true);
        }
        catch (Exception e)
        {
            Services.Log.Error(e, "Meld all from the chat command failed.");
        }
        await Game(() => Say(CommandTexts.Melded(reason, result.Count, result.Skipped)));
    }
}
