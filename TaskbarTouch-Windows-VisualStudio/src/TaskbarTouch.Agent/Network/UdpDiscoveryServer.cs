using System.Net;
using System.Net.Sockets;
using System.Text;
using System.Text.RegularExpressions;
using TaskbarTouch.Agent.Core;

namespace TaskbarTouch.Agent.Network;

internal sealed class UdpDiscoveryServer : IDisposable
{
    public const int Port = 18767;
    private readonly CancellationTokenSource _cts = new();
    private UdpClient? _socket;
    public void Start() => _ = Task.Run(() => LoopAsync(_cts.Token));

    private async Task LoopAsync(CancellationToken ct)
    {
        try
        {
            _socket = new UdpClient(new IPEndPoint(IPAddress.Any, Port));
            while (!ct.IsCancellationRequested)
            {
                var packet = await _socket.ReceiveAsync(ct);
                if (packet.Buffer.Length > 120 || packet.RemoteEndPoint.AddressFamily != AddressFamily.InterNetwork)
                    continue;
                var raw = Encoding.UTF8.GetString(packet.Buffer);
                var match = Regex.Match(raw, "^S8PC_DISCOVER_V1\\|([0-9a-f]{32})$", RegexOptions.CultureInvariant);
                if (!match.Success) continue;
                var hostname = Environment.MachineName.Replace('|', '_');
                var answer = Encoding.UTF8.GetBytes($"S8PC_HERE_V1|{match.Groups[1].Value}|{hostname}|18766");
                await _socket.SendAsync(answer, packet.RemoteEndPoint, ct);
            }
        }
        catch (OperationCanceledException) { }
        catch (ObjectDisposedException) { }
        catch (Exception ex) { AgentLog.Write("Découverte UDP indisponible", ex); }
    }

    public void Dispose() { _cts.Cancel(); _socket?.Dispose(); _cts.Dispose(); }
}
