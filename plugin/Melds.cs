using System.Collections.Generic;
using FFXIVClientStructs.FFXIV.Client.Game;
using Sheets = Lumina.Excel.Sheets;

namespace PartyBell;

internal sealed record BisMeld(string Name, uint Icon, string Stat, int Value);

internal sealed record MeldStat(uint Param, int Value);

// Reads the materia melded into a piece and names materia items.
internal static class Melds
{
    public static List<uint> Ids(InventoryItem slot)
    {
        var materia = Services.DataManager.GetExcelSheet<Sheets.Materia>();
        var ids = new List<uint>();
        for (var i = 0; i < slot.Materia.Length; i++)
        {
            if (slot.Materia[i] != 0 && materia.GetRowOrDefault(slot.Materia[i]) is { } row && slot.MateriaGrades[i] < row.Item.Count)
                ids.Add(row.Item[slot.MateriaGrades[i]].RowId);
        }
        return ids;
    }

    private static Dictionary<uint, BisMeld>? names;
    private static Dictionary<uint, MeldStat>? stats;
    private static Dictionary<uint, int>? grades;

    // Game data doesn't change while the game runs, so materia items are read once.
    public static Dictionary<uint, BisMeld> Names
    {
        get
        {
            Read();
            return names!;
        }
    }

    public static Dictionary<uint, MeldStat> Stats
    {
        get
        {
            Read();
            return stats!;
        }
    }

    public static Dictionary<uint, int> Grades
    {
        get
        {
            Read();
            return grades!;
        }
    }

    private static void Read()
    {
        if (names != null && stats != null && grades != null)
            return;
        var items = Services.DataManager.GetExcelSheet<Sheets.Item>();
        var readNames = new Dictionary<uint, BisMeld>();
        var readStats = new Dictionary<uint, MeldStat>();
        var readGrades = new Dictionary<uint, int>();
        foreach (var row in Services.DataManager.GetExcelSheet<Sheets.Materia>())
        {
            for (var grade = 0; grade < row.Item.Count && grade < row.Value.Count; grade++)
            {
                if (row.Item[grade].RowId != 0 && items.GetRowOrDefault(row.Item[grade].RowId) is { } item)
                {
                    readNames[item.RowId] = new BisMeld(item.Name.ExtractText(), item.Icon, ItemStats.Name(row.BaseParam.RowId), row.Value[grade]);
                    readStats[item.RowId] = new MeldStat(row.BaseParam.RowId, row.Value[grade]);
                    readGrades[item.RowId] = grade;
                }
            }
        }
        grades = readGrades;
        stats = readStats;
        names = readNames;
    }
}
