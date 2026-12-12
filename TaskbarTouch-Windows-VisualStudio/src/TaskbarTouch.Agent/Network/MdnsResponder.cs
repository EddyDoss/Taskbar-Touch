using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Text;
using TaskbarTouch.Agent.Core;

namespace TaskbarTouch.Agent.Network;

/// <summary>
/// Small mDNS responder for Android NSD, service _s8pccontrol._tcp.local. Other mDNS servers may
/// own port 5353; UDP/18767 remains an automatic discovery fallback.
/// </summary>
internal sealed class MdnsResponder : IDisposable
{
    private const string Service = "_s8pccontrol._tcp.local";
    private const string DnsSd = "_services._dns-sd._udp.local";
    private static readonly IPAddress Group = IPAddress.Parse("224.0.0.251");
    private readonly string _host = $"taskbartouch-{Environment.MachineName.ToLowerInvariant().Replace('_', '-')}";
    private readonly CancellationTokenSource _cts = new();
    private UdpClient? _listener;

    public void Start() => _ = Task.Run(() => LoopAsync(_cts.Token));

    private async Task LoopAsync(CancellationToken ct)
    {
        try
        {
            _listener = new UdpClient(AddressFamily.InterNetwork);
            _listener.Client.SetSocketOption(SocketOptionLevel.Socket, SocketOptionName.ReuseAddress, true);
            _listener.Client.Bind(new IPEndPoint(IPAddress.Any, 5353));
            _listener.JoinMulticastGroup(Group);
            var tick = DateTime.MinValue;
            while (!ct.IsCancellationRequested)
            {
                var elapsed = (DateTime.UtcNow - tick).TotalSeconds;
                if (elapsed >= 30)
                {
                    await AnnounceAsync(ct);
                    tick = DateTime.UtcNow;
                }
                using var shortWait = CancellationTokenSource.CreateLinkedTokenSource(ct);
                shortWait.CancelAfter(TimeSpan.FromMilliseconds(800));
                try
                {
                    var incoming = await _listener.ReceiveAsync(shortWait.Token);
                    if (incoming.Buffer.Length >= 12 && incoming.Buffer.Length <= 1500 &&
                        (incoming.Buffer[2] & 0x80) == 0)
                        await AnnounceAsync(ct);
                }
                catch (OperationCanceledException) when (!ct.IsCancellationRequested) { }
            }
        }
        catch (OperationCanceledException) { }
        catch (ObjectDisposedException) { }
        catch (Exception ex) { AgentLog.Write("mDNS indisponible (fallback UDP maintenu)", ex); }
    }

    private async Task AnnounceAsync(CancellationToken ct)
    {
        // For multi-NIC PCs, send one A-record per active LAN IPv4 (no VPN/loopback/address-local).
        var ips = NetworkInterface.GetAllNetworkInterfaces()
            .Where(n => n.OperationalStatus == OperationalStatus.Up &&
                (n.NetworkInterfaceType == NetworkInterfaceType.Ethernet ||
                 n.NetworkInterfaceType == NetworkInterfaceType.Wireless80211))
            .SelectMany(n => n.GetIPProperties().UnicastAddresses)
            .Select(x => x.Address)
            .Where(x => x.AddressFamily == AddressFamily.InterNetwork && !IPAddress.IsLoopback(x))
            .Distinct().Take(6).ToList();
        if (ips.Count == 0) return;
        var instance = "TaskbarTouch-" + _host + "." + Service;
        var host = _host + ".local";
        using var ms = new MemoryStream();
        using var writer = new BinaryWriter(ms);
        void Short(int i) { writer.Write((byte)(i >> 8)); writer.Write((byte)i); }
        void Long(uint i) { writer.Write((byte)(i >> 24)); writer.Write((byte)(i >> 16)); writer.Write((byte)(i >> 8)); writer.Write((byte)i); }
        void Name(string n)
        {
            foreach (var label in n.Trim('.').Split('.'))
            {
                var data = Encoding.ASCII.GetBytes(label.Length > 63 ? label[..63] : label);
                writer.Write((byte)data.Length); writer.Write(data);
            }
            writer.Write((byte)0);
        }
        void Record(string n, int type, byte[] rdata, bool cacheFlush = false)
        {
            Name(n); Short(type); Short(cacheFlush ? 0x8001 : 1); Long(120); Short(rdata.Length); writer.Write(rdata);
        }
        byte[] MakeName(string n)
        {
            using var temp = new MemoryStream();
            foreach (var label in n.Trim('.').Split('.'))
            {
                var b = Encoding.ASCII.GetBytes(label.Length > 63 ? label[..63] : label);
                temp.WriteByte((byte)b.Length); temp.Write(b);
            }
            temp.WriteByte(0); return temp.ToArray();
        }
        // Header: unsolicited multicast DNS authoritative answer, 4+IP answer records.
        Short(0); Short(0x8400); Short(0); Short(4 + ips.Count); Short(0); Short(0);
        Record(DnsSd, 12, MakeName(Service));
        Record(Service, 12, MakeName(instance));
        using (var payload = new MemoryStream())
        {
            payload.WriteByte(0); payload.WriteByte(0); // priority
            payload.WriteByte(0); payload.WriteByte(0); // weight
            // DNS-SD SRV: le port est encodé sur deux octets (big endian).
            const ushort servicePort = 18766;
            payload.WriteByte((byte)(servicePort >> 8));
            payload.WriteByte((byte)(servicePort & 0xFF));
            payload.Write(MakeName(host));
            Record(instance, 33, payload.ToArray(), true);
        }
        var txt = Encoding.UTF8.GetBytes("protocol=1");
        Record(instance, 16, new[] { (byte)txt.Length }.Concat(txt).ToArray(), true);
        foreach (var ip in ips) Record(host, 1, ip.GetAddressBytes(), true);
        await _listener!.SendAsync(ms.ToArray(), new IPEndPoint(Group, 5353), ct);
    }

    public void Dispose() { _cts.Cancel(); _listener?.Dispose(); _cts.Dispose(); }
}
