using System;
using System.Collections.Generic;
using System.Linq;
using System.Numerics;
using System.Threading.Tasks;
using FFXIVClientStructs.FFXIV.Client.Game.UI;
using Lumina.Data.Files;
using Lumina.Data.Parsing.Layer;
using Sheets = Lumina.Excel.Sheets;

namespace PartyBell;

// Finds the materia melders of every town and the aetheryte or aethernet shard nearest to each, from the game's own files.
internal static unsafe class Melders
{
    private const string Script = "CmnDefMateriaMeld";
    private const string LevelFolder = "/level/";
    private const uint Town = 0;
    private const float Shortcut = 1.5f;
    private static readonly string[] Files = ["planevent", "planner", "planmap"];

    private static readonly Lazy<Task<MelderMap>> Read = new(() => Task.Run(ReadMap));

    public static Task<MelderMap> Map => Read.Value;

    public static List<Melder> Reachable(MelderMap map) =>
        Services.PlayerState.IsLoaded
            ? MelderPick.Reachable(map.Places, Services.ClientState.TerritoryType, aetheryte => UIState.Instance()->IsAetheryteUnlocked(aetheryte))
            : [];

    private static MelderMap ReadMap()
    {
        var talks = Services.DataManager.GetExcelSheet<Sheets.CustomTalk>().Where(t => t.Name.ExtractText().StartsWith(Script, StringComparison.Ordinal)).Select(t => t.RowId).ToHashSet();
        var npcs = Services.DataManager.GetExcelSheet<Sheets.ENpcBase>().Where(n => n.ENpcData.Any(d => talks.Contains(d.RowId))).Select(n => n.RowId).ToHashSet();
        var territories = Services.DataManager.GetExcelSheet<Sheets.TerritoryType>().Where(t => t.TerritoryIntendedUse.RowId == Town).ToList();
        var towns = territories.Select(t => t.RowId).ToHashSet();
        var stones = Services.DataManager.GetExcelSheet<Sheets.Aetheryte>().Where(a => !a.Invisible).ToDictionary(a => a.RowId);
        var networks = stones.Values.Where(a => a.AethernetGroup != 0).ToLookup(a => a.AethernetGroup);
        var places = new List<Melder>();
        foreach (var territory in territories)
        {
            var objects = Objects(territory.Bg.ExtractText());
            var melders = objects.Where(o => o.Object is LayerCommon.ENPCInstanceObject npc && npcs.Contains(npc.ParentData.ParentData.BaseId)).Select(o => MelderNpc.Front(Position(o), o.Transform.Rotation.Y)).ToList();
            if (melders.Count == 0)
                continue;
            var routes = new List<Melder>();
            foreach (var placed in objects)
            {
                if (placed.Object is not LayerCommon.AetheryteInstanceObject instance || !stones.TryGetValue(instance.ParentData.BaseId, out var stone) || stone.Territory.RowId != territory.RowId)
                    continue;
                var network = networks[stone.AethernetGroup].ToList();
                var hub = stone.IsAetheryte ? stone : network.FirstOrDefault(a => a.IsAetheryte);
                if (hub.RowId == 0)
                    continue;
                var town = network.Select(a => a.Territory.RowId).Where(towns.Contains).Append(territory.RowId).ToHashSet();
                routes.AddRange(melders.Select(m => new Melder(territory.RowId, m, hub.RowId, hub.Territory.RowId, stone.IsAetheryte ? 0 : stone.RowId, Vector3.Distance(m, Position(placed)), town)));
            }
            var walk = routes.Where(r => r.Shard == 0).MinBy(r => r.Distance);
            var hop = routes.Where(r => r.Shard != 0).MinBy(r => r.Distance);
            places.Add((hop != null && (walk == null || hop.Distance * Shortcut < walk.Distance) ? hop : walk) ?? new Melder(territory.RowId, melders[0], 0, 0, 0, 0, new HashSet<uint> { territory.RowId }));
        }
        return new MelderMap(npcs, places);
    }

    private static List<LayerCommon.InstanceObject> Objects(string bg)
    {
        var objects = new List<LayerCommon.InstanceObject>();
        var cut = bg.IndexOf(LevelFolder, StringComparison.Ordinal);
        if (cut < 0)
            return objects;
        foreach (var file in Files)
        {
            try
            {
                if (Services.DataManager.GetFile<LgbFile>($"bg/{bg[..cut]}{LevelFolder}{file}.lgb") is { } lgb)
                    objects.AddRange(lgb.Layers.Where(l => l.FestivalID == 0).SelectMany(l => l.InstanceObjects));
            }
            catch (Exception)
            {
            }
        }
        return objects;
    }

    private static Vector3 Position(LayerCommon.InstanceObject placed) =>
        new(placed.Transform.Translation.X, placed.Transform.Translation.Y, placed.Transform.Translation.Z);
}
