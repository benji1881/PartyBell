using System;
using System.Collections.Generic;
using FFXIVClientStructs.FFXIV.Client.Game.UI;
using Sheets = Lumina.Excel.Sheets;

namespace PartyBell;

internal sealed record PieceStats(IReadOnlyDictionary<uint, int> Stats, int Weapon);

// Estimates damage per hit from what gear adds, with the community damage formula, leaving out food, party bonus and speed.
internal static unsafe class Damage
{
    private const uint Strength = 1;
    private const uint Dexterity = 2;
    private const uint Intelligence = 4;
    private const uint Mind = 5;
    private const byte Tank = 1;
    private const double Scale = 1000;
    private const double Base = 100;
    private const double DetScale = 140;
    private const double CritScale = 200;
    private const double CritRate = 50;
    private const double CritDamage = 1400;
    private const double DhScale = 550;
    private const double DhDamage = 0.25;
    private const double TenScale = 112;

    private sealed record LevelMods(int Main, int Attack, int TankAttack);

    private static readonly Dictionary<uint, LevelMods> Levels = new()
    {
        [70] = new(292, 125, 105),
        [80] = new(340, 165, 115),
        [90] = new(390, 195, 156),
        [100] = new(440, 237, 190),
    };

    public static double Estimate(IEnumerable<PieceStats> pieces)
    {
        var player = PlayerState.Instance();
        if (player == null || !Services.PlayerState.IsLoaded)
            return 0;
        var level = (uint)player->CurrentLevel;
        if (!Levels.TryGetValue(level, out var mods) || Services.DataManager.GetExcelSheet<Sheets.ParamGrow>().GetRowOrDefault(level) is not { LevelModifier: > 0 } grow)
            return 0;

        var gear = new Dictionary<uint, int>();
        var weapon = 0;
        foreach (var piece in pieces)
        {
            weapon += piece.Weapon;
            foreach (var (param, value) in piece.Stats)
                gear[param] = gear.GetValueOrDefault(param) + value;
        }

        var job = Services.PlayerState.ClassJob.Value;
        var primary = (uint)job.PrimaryStat;
        var tank = job.Role == Tank;
        double div = grow.LevelModifier;
        double Added(uint param) => gear.GetValueOrDefault(param);

        var main = BaseStat(player, primary) + gear.GetValueOrDefault(primary);
        var attack = Math.Floor((tank ? mods.TankAttack : mods.Attack) * (main - mods.Main) / (double)mods.Main) + Base;
        var det = Math.Floor(DetScale * Added(CurrentStats.Determination) / div) + Scale;
        var crit = Math.Floor(CritScale * Added(CurrentStats.Critical) / div);
        var dh = Math.Floor(DhScale * Added(CurrentStats.DirectHit) / div) / Scale;
        var ten = tank ? Math.Floor(TenScale * Added(CurrentStats.Tenacity) / div) + Scale : Scale;
        var damage = Math.Floor(mods.Main * Modifier(job, primary) / Scale) + weapon;
        return attack * det * ten * damage * (1 + (crit + CritRate) / Scale * ((crit + CritDamage) / Scale - 1)) * (1 + dh * DhDamage);
    }

    public static double Gain(double from, double to) => from <= 0 || to <= 0 ? 0 : Math.Round((to / from - 1) * Base, 1);

    private static int BaseStat(PlayerState* player, uint param) => param switch
    {
        Strength => player->BaseStrength,
        Dexterity => player->BaseDexterity,
        Intelligence => player->BaseIntelligence,
        Mind => player->BaseMind,
        _ => 0,
    };

    private static int Modifier(Sheets.ClassJob job, uint param) => param switch
    {
        Strength => job.ModifierStrength,
        Dexterity => job.ModifierDexterity,
        Intelligence => job.ModifierIntelligence,
        Mind => job.ModifierMind,
        _ => 0,
    };
}
