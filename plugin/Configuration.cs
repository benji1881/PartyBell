using System;
using System.Collections.Generic;
using System.Linq;
using Dalamud.Configuration;

namespace PartyBell;

public sealed class Configuration : IPluginConfiguration
{
    public int Version { get; set; }
    public int Port { get; set; } = 4747;
    public bool SendChat { get; set; } = true;
    public bool AllowPhoneChat { get; set; } = true;
    public bool AllowPhoneReadyCheck { get; set; } = true;
    public bool SendTells { get; set; } = true;
    public bool SendFreeCompanyChat { get; set; } = true;
    public bool SendFriends { get; set; } = true;
    public bool AllowPhoneInvite { get; set; } = true;
    public bool AllowPhoneJoin { get; set; } = true;
    public bool AllowPhoneDuty { get; set; } = true;
    public bool AllowPhoneRecruit { get; set; } = true;
    public bool AllowPhoneStartReadyCheck { get; set; } = true;
    public bool AllowPhoneMateria { get; set; } = true;
    public bool AllowPhoneTravel { get; set; }
    public List<PairedPhone> Phones { get; set; } = [];
    public Dictionary<uint, string> BestInSlot { get; set; } = [];

    private readonly object gate = new();
    private bool restart;

    public void AddPhone(PairedPhone phone) => Change(() => Phones = [.. Phones, phone]);

    public void RemovePhone(PairedPhone phone) => Change(() => Phones = Phones.Where(p => p.Id != phone.Id).ToList());

    public void SetBestInSlot(uint job, string? id) => Change(() =>
    {
        var sets = new Dictionary<uint, string>(BestInSlot);
        if (id == null)
            sets.Remove(job);
        else
            sets[job] = id;
        BestInSlot = sets;
    });

    public void Set(Action change) => Change(change);

    // Every game client on this PC shares the saved file, so what another client saved is read back. True when the server has to start again: a phone was forgotten or the port changed.
    public bool Sync()
    {
        lock (gate)
        {
            var result = Read() | restart;
            restart = false;
            return result;
        }
    }

    private bool Read()
    {
        IPluginConfiguration? read;
        try
        {
            read = Services.PluginInterface.GetPluginConfig();
        }
        catch (Exception e)
        {
            Services.Log.Debug($"Could not read the saved settings: {e.Message}");
            return false;
        }
        if (read is not Configuration saved)
            return false;
        var phones = Phones;
        var port = Port;
        Phones = saved.Phones.Select(p => phones.FirstOrDefault(o => o.Id == p.Id && o.Secret == p.Secret) ?? p).ToList();
        BestInSlot = saved.BestInSlot;
        Port = saved.Port;
        SendChat = saved.SendChat;
        SendTells = saved.SendTells;
        SendFreeCompanyChat = saved.SendFreeCompanyChat;
        SendFriends = saved.SendFriends;
        AllowPhoneChat = saved.AllowPhoneChat;
        AllowPhoneReadyCheck = saved.AllowPhoneReadyCheck;
        AllowPhoneStartReadyCheck = saved.AllowPhoneStartReadyCheck;
        AllowPhoneInvite = saved.AllowPhoneInvite;
        AllowPhoneJoin = saved.AllowPhoneJoin;
        AllowPhoneDuty = saved.AllowPhoneDuty;
        AllowPhoneRecruit = saved.AllowPhoneRecruit;
        AllowPhoneMateria = saved.AllowPhoneMateria;
        AllowPhoneTravel = saved.AllowPhoneTravel;
        return port != Port || phones.Any(p => !Phones.Contains(p));
    }

    private void Change(Action change)
    {
        lock (gate)
        {
            restart |= Read();
            change();
            Services.PluginInterface.SavePluginConfig(this);
        }
    }
}
