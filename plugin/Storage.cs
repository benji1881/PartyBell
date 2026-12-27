using System;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using System.Linq;
using System.Text.Json;
using FFXIVClientStructs.FFXIV.Client.Game;
using FFXIVClientStructs.FFXIV.Client.UI.Misc;

namespace PartyBell;

internal sealed record StoredItem(uint Id, bool High);

// Remembers the gear last seen in the saddlebag and with each retainer, which the game only holds while they are open.
internal static unsafe class Storage
{
    private const string Saddlebag = "saddlebag";
    private static readonly string[] Windows = ["InventoryBuddy", "InventoryBuddy2"];
    private static readonly InventoryType[] Bag = [InventoryType.SaddleBag1, InventoryType.SaddleBag2, InventoryType.PremiumSaddleBag1, InventoryType.PremiumSaddleBag2];

    private static readonly InventoryType[] Pages =
    [
        InventoryType.RetainerPage1, InventoryType.RetainerPage2, InventoryType.RetainerPage3, InventoryType.RetainerPage4,
        InventoryType.RetainerPage5, InventoryType.RetainerPage6, InventoryType.RetainerPage7,
    ];

    private static Dictionary<string, List<StoredItem>> seen = [];
    private static ulong owner;
    private static ulong retainer;

    private static string File => Path.Combine(Services.PluginInterface.GetPluginConfigDirectory(), $"stored-{owner}.json");

    public static void Watch()
    {
        var id = Services.PlayerState.ContentId;
        if (id == 0)
            return;
        if (id != owner)
        {
            owner = id;
            retainer = 0;
            seen = Load();
        }
        if (Windows.Any(w => Services.GameGui.GetAddonByName(w, 1).Address != IntPtr.Zero))
            Keep(Saddlebag, Bag);
        var module = ItemOrderModule.Instance();
        var open = module == null ? 0 : module->ActiveRetainerId;
        if (open != 0 && open == retainer)
            Keep(open.ToString(CultureInfo.InvariantCulture), Pages);
        retainer = open;
    }

    public static IEnumerable<BagItem> Items() => Services.PlayerState.ContentId != owner
        ? []
        : seen.OrderBy(s => s.Key != Saddlebag).SelectMany(s => s.Value.Select(i => new BagItem(i.Id, i.High, 0, false, s.Key == Saddlebag ? Place.Saddlebag : Place.Retainer)));

    private static void Keep(string key, InventoryType[] types)
    {
        var now = Bags.Read(types, Place.None).Where(b => !b.Coffer).Select(b => new StoredItem(b.Id, b.High)).ToList();
        if (seen.TryGetValue(key, out var before) ? before.SequenceEqual(now) : now.Count == 0)
            return;
        seen[key] = now;
        try
        {
            System.IO.File.WriteAllText(File, JsonSerializer.Serialize(seen));
        }
        catch (Exception e)
        {
            Services.Log.Debug($"Could not save the stored gear: {e.Message}");
        }
    }

    private static Dictionary<string, List<StoredItem>> Load()
    {
        try
        {
            return System.IO.File.Exists(File) ? JsonSerializer.Deserialize<Dictionary<string, List<StoredItem>>>(System.IO.File.ReadAllText(File)) ?? [] : [];
        }
        catch (Exception e)
        {
            Services.Log.Debug($"Could not read the stored gear: {e.Message}");
            return [];
        }
    }
}
