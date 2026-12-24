using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Net;
using System.Net.Sockets;
using System.Net.WebSockets;
using System.Threading;
using System.Threading.Tasks;

namespace PartyBell;

internal sealed class PhoneServer(Feed feed, Configuration config, ChatSender chat, ReadyCheck readyCheck, Inviter inviter, PartyFinder finder, DutyQueue queue, BestInSlot bis, Materia materia, GameErrors errors) : IDisposable
{
    public const int Ports = 8;
    private const int MaxHandshakes = 8;
    private const int MaxHandshakesPerAddress = 2;
    private static readonly TimeSpan HandshakeTimeout = TimeSpan.FromSeconds(10);
    private static readonly TimeSpan KeepAlive = TimeSpan.FromSeconds(20);
    private static readonly TimeSpan KeepAliveTimeout = TimeSpan.FromSeconds(30);
    private static readonly TimeSpan GoodbyeTimeout = TimeSpan.FromSeconds(1);
    private static readonly TimeSpan AcceptRetry = TimeSpan.FromMilliseconds(100);
    private static readonly string Version = typeof(PhoneServer).Assembly.GetName().Version?.ToString(3) ?? "";

    private readonly Dictionary<IPAddress, int> handshakes = [];
    private readonly Beacon beacon = new(config);
    private TcpListener? listener;
    private CancellationTokenSource? cancel;

    public string? Error { get; private set; }

    public bool Running => listener != null;

    public int Port { get; private set; }

    public string Character
    {
        set => beacon.Character = value;
    }

    public PairedPhone? Pending { get; set; }

    public void Start()
    {
        Stop();
        try
        {
            listener = Listen();
            Error = null;
        }
        catch (SocketException e)
        {
            Error = e.Message;
            return;
        }

        beacon.Start(Port);
        cancel = new CancellationTokenSource();
        _ = AcceptLoop(listener, cancel.Token);
    }

    // Each game client on this PC takes the next free port. Keep the count in step with Discovery.kt.
    private TcpListener Listen()
    {
        for (var port = config.Port; ; port++)
        {
            var server = new TcpListener(IPAddress.Any, port) { ExclusiveAddressUse = true };
            try
            {
                server.Start();
                Port = port;
                return server;
            }
            catch (SocketException) when (port + 1 < config.Port + Ports && port < IPEndPoint.MaxPort)
            {
            }
        }
    }

    // Listens while any phone is paired. Restarting also drops phones that were just forgotten.
    public void Restart()
    {
        if (config.Phones.Count > 0)
            Start();
        else
            Stop();
    }

    public void Dispose() => Close().Wait();

    public void Stop() => _ = Close();

    private Task Close()
    {
        var source = cancel;
        cancel = null;
        listener?.Stop();
        listener = null;
        beacon.Stop();
        Error = null;
        return source == null
            ? Task.CompletedTask
            : Task.WhenAny(feed.Goodbye(), Task.Delay(GoodbyeTimeout)).ContinueWith(_ => source.Cancel(), TaskScheduler.Default);
    }

    private bool Paired(PairedPhone phone)
    {
        if (Pending != phone)
            return false;
        Pending = null;
        config.AddPhone(phone);
        return true;
    }

    private bool Enter(IPAddress remote)
    {
        lock (handshakes)
        {
            var own = handshakes.GetValueOrDefault(remote);
            if (own >= MaxHandshakesPerAddress || handshakes.Values.Sum() >= MaxHandshakes)
                return false;
            handshakes[remote] = own + 1;
            return true;
        }
    }

    private void Exit(IPAddress remote)
    {
        lock (handshakes)
        {
            if (--handshakes[remote] == 0)
                handshakes.Remove(remote);
        }
    }

    private async Task AcceptLoop(TcpListener server, CancellationToken token)
    {
        while (!token.IsCancellationRequested)
        {
            TcpClient tcp;
            try
            {
                tcp = await server.AcceptTcpClientAsync(token);
            }
            catch (SocketException e) when (!token.IsCancellationRequested)
            {
                Services.Log.Debug($"Phone connection failed: {e.Message}");
                await Task.Delay(AcceptRetry, CancellationToken.None);
                continue;
            }
            catch (Exception e) when (e is OperationCanceledException or SocketException or ObjectDisposedException or InvalidOperationException)
            {
                return;
            }
            _ = Serve(tcp, token);
        }
    }

    private async Task Serve(TcpClient tcp, CancellationToken token)
    {
        using var connection = tcp;
        try
        {
            if (tcp.Client.RemoteEndPoint is not IPEndPoint { Address: var remote } || tcp.Client.LocalEndPoint is not IPEndPoint { Address: var local } || !Network.IsLocal(remote, local))
                return;
            var stream = tcp.GetStream();
            using var socket = WebSocket.CreateFromStream(stream, new WebSocketCreationOptions { IsServer = true, KeepAliveInterval = KeepAlive, KeepAliveTimeout = KeepAliveTimeout });
            if (!Enter(remote))
                return;
            var pending = Pending;
            IReadOnlyList<PairedPhone> phones = pending == null ? config.Phones : [.. config.Phones, pending];
            Session? session;
            try
            {
                using var timeout = CancellationTokenSource.CreateLinkedTokenSource(token);
                timeout.CancelAfter(HandshakeTimeout);
                session = await WebSocketUpgrade.Accept(stream, timeout.Token)
                    ? await SecureChannel.Authenticate(socket, phones, timeout.Token)
                    : null;
            }
            finally
            {
                Exit(remote);
            }
            if (session == null)
                return;
            var phone = session.Phone;
            if (phone == pending && !await Services.Framework.RunOnFrameworkThread(() => Paired(phone)))
                return;
            if (!config.Phones.Contains(phone))
                return;

            using var sealer = new Sealer(session);
            var client = new PhoneClient(phone, socket, sealer, chat, readyCheck, inviter, finder, queue, bis, materia, errors);
            try
            {
                feed.Join(client, phone.PairedAt);
                client.Send(Messages.Plugin(Version));
                if (session.Icons != JobIcons.Version)
                    client.Send(JobIcons.Message);
                await client.Run(token);
            }
            finally
            {
                feed.Leave(client);
            }
        }
        catch (Exception e) when (e is IOException or SocketException or WebSocketException or OperationCanceledException or ObjectDisposedException)
        {
            Services.Log.Debug($"Phone connection closed: {e.Message}");
        }
    }
}
