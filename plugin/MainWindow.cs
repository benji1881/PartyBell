using System;
using System.Collections.Generic;
using System.Linq;
using System.Numerics;
using Dalamud.Bindings.ImGui;
using Dalamud.Interface.Windowing;

namespace PartyBell;

internal sealed class MainWindow : Window
{
    private const float QrSize = 280;
    private static readonly Vector4 ErrorColor = new(1f, 0.4f, 0.4f, 1f);
    private static readonly Vector4 MutedColor = new(0.7f, 0.7f, 0.7f, 1f);

    private readonly Configuration config;
    private readonly PhoneServer server;
    private readonly Feed feed;
    private IReadOnlyList<NetworkAddress> addresses = [];
    private QrCode? pairing;
    private int port;

    public MainWindow(Configuration config, PhoneServer server, Feed feed) : base("PartyBell")
    {
        this.config = config;
        this.server = server;
        this.feed = feed;
        port = config.Port;
        SizeConstraints = new WindowSizeConstraints { MinimumSize = new Vector2(320, 220) };
    }

    public override void OnOpen() => addresses = Network.Addresses();

    public override void OnClose() => CancelPairing();

    public override void Draw()
    {
        if (pairing != null && server.Pending == null)
            pairing = null;

        if (pairing != null)
            DrawPairing(pairing);
        else
            DrawSettings();
    }

    private void DrawPairing(QrCode qr)
    {
        ImGui.TextWrapped("Scan this with the PartyBell app. Keep it hidden while streaming.");
        ImGui.PushStyleColor(ImGuiCol.Text, MutedColor);
        ImGui.TextWrapped("If Windows asks to let the game use your network, allow it on private networks only.");
        ImGui.TextWrapped($"On Linux or Mac with a firewall on, allow TCP and UDP ports {config.Port} to {config.Port + PhoneServer.Ports - 1} from your home network.");
        ImGui.PopStyleColor();
        ImGui.Spacing();
        qr.Draw(QrSize);
        ImGui.TextColored(MutedColor, "Waiting for your phone...");
        ImGui.Spacing();
        if (ImGui.Button("Cancel"))
            CancelPairing();
    }

    private void DrawSettings()
    {
        ImGui.TextUnformatted("Address");
        if (addresses.Count == 0)
            ImGui.TextColored(ErrorColor, "No network found.");
        foreach (var address in addresses)
            ImGui.BulletText($"{address.Address}  ({address.Label})");

        ImGui.Spacing();
        ImGui.SetNextItemWidth(120);
        ImGui.InputInt("Port", ref port, 0);
        if (ImGui.IsItemDeactivatedAfterEdit())
            ApplyPort();
        ImGui.TextColored(MutedColor, "Pair your phones again after changing the port.");

        Toggle("Send party chat", config.SendChat, on => config.SendChat = on);
        Toggle("Send tells", config.SendTells, on => config.SendTells = on);
        Toggle("Send Free Company chat", config.SendFreeCompanyChat, on => config.SendFreeCompanyChat = on);
        Toggle("Send friend list", config.SendFriends, on => config.SendFriends = on);
        Toggle("Allow writing from phones", config.AllowPhoneChat, on => config.AllowPhoneChat = on);
        Toggle("Allow answering ready checks from phones", config.AllowPhoneReadyCheck, on => config.AllowPhoneReadyCheck = on);
        Toggle("Allow starting ready checks from phones", config.AllowPhoneStartReadyCheck, on => config.AllowPhoneStartReadyCheck = on);
        Toggle("Allow party invites from phones", config.AllowPhoneInvite, on => config.AllowPhoneInvite = on);
        Toggle("Allow joining listings from phones", config.AllowPhoneJoin, on => config.AllowPhoneJoin = on);
        Toggle("Allow accepting duties from phones", config.AllowPhoneDuty, on => config.AllowPhoneDuty = on);
        Toggle("Allow posting listings from phones", config.AllowPhoneRecruit, on => config.AllowPhoneRecruit = on);
        Toggle("Allow melding and extracting materia from phones", config.AllowPhoneMateria, on => config.AllowPhoneMateria = on);
        Toggle("Let phones send this character to a materia melder", config.AllowPhoneTravel, on => config.AllowPhoneTravel = on);

        ImGui.Separator();
        DrawPhones();

        ImGui.Separator();
        if (server.Error is { } error)
            ImGui.TextColored(ErrorColor, $"Ports {config.Port} to {config.Port + PhoneServer.Ports - 1} are not available: {error}");
        else
            ImGui.TextUnformatted(feed.Count == 1 ? "1 phone connected" : $"{feed.Count} phones connected");
    }

    private void Toggle(string label, bool value, Action<bool> set)
    {
        if (!ImGui.Checkbox(label, ref value))
            return;
        config.Set(() => set(value));
    }

    private void DrawPhones()
    {
        ImGui.TextUnformatted("Phones");
        if (config.Phones.Count == 0)
            ImGui.TextColored(MutedColor, "No phones paired yet.");

        foreach (var phone in config.Phones)
        {
            ImGui.BulletText(phone.Name);
            ImGui.SameLine();
            if (ImGui.SmallButton($"Forget##{phone.Id}"))
            {
                config.RemovePhone(phone);
                feed.Drop(phone);
                if (config.Phones.Count == 0)
                    server.Stop();
                break;
            }
        }

        if (ImGui.Button("Pair a phone"))
            Pair();
    }

    private void Pair()
    {
        addresses = Network.Addresses();
        if (addresses.Count == 0)
            return;
        if (!server.Running)
            server.Start();
        if (!server.Running)
            return;
        var phone = PairedPhone.Create();
        server.Pending = phone;
        pairing = new QrCode(PairingLink.Create(phone, addresses.Select(a => a.Address), server.Port, config.Port));
    }

    private void CancelPairing()
    {
        if (pairing == null)
            return;
        pairing = null;
        server.Pending = null;
        if (config.Phones.Count == 0)
            server.Stop();
    }

    private void ApplyPort()
    {
        if (port is < 1024 or > 65535)
        {
            port = config.Port;
            return;
        }
        if (port == config.Port)
            return;

        config.Set(() => config.Port = port);
        server.Restart();
    }
}
