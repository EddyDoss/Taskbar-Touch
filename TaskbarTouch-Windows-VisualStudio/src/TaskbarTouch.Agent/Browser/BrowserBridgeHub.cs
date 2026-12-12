using System.Collections.Concurrent;
using System.IO.Pipes;
using System.Text.Json;
using TaskbarTouch.Agent.Core;
using TaskbarTouch.Agent.Windows;

namespace TaskbarTouch.Agent.Browser;

/// <summary>
/// Native Messaging-ready tray side. Future Manifest V3 extension sends snapshots and receives
/// commands via per-browser persistent pipes. Does not need Chrome/Edge installed to start.
/// </summary>
internal sealed class BrowserBridgeHub : IDisposable
{
    public const string PipeName = BrowserPipeName.Value;
    private readonly CancellationTokenSource _stop = new();
    private readonly ConcurrentDictionary<string, BrowserPeer> _peers = new();
    private readonly ConcurrentDictionary<string, TabEntry> _tabs = new();
    private sealed record BrowserWindowEntry(BrowserPeer Peer, int BrowserWindowId,
        System.Drawing.Rectangle Bounds, string Kind, int TabCount, string TabTitle);
    private readonly ConcurrentDictionary<string, BrowserWindowEntry> _browserWindows = new();
    private sealed record PendingRequest(string PeerId, TaskCompletionSource<BridgeResponse> Completion);
    private readonly ConcurrentDictionary<string, PendingRequest> _waiting = new();
    private readonly object _snapshotGate = new();
    private int _disposed;
    private Task? _acceptLoop;

    internal sealed record TabEntry(string Id, string ParentId, string Title, string Application,
        string MonitorId, string? Icon, int TabId, int WindowId, bool Active, long LastActive, BrowserPeer Peer, bool Minimized = false);
    internal sealed record BridgeResponse(bool success, string message, string? code = null);

    internal sealed class BrowserPeer(string id, NamedPipeServerStream pipe)
    {
        public string Id { get; } = id;
        public NamedPipeServerStream Pipe { get; } = pipe;
        public SemaphoreSlim WriteGuard { get; } = new(1, 1);
        public string Browser { get; set; } = "chromium";
        public string SessionId { get; set; } = id;
        public bool Handshaken { get; set; }
        public BrowserCapabilities Capabilities = BrowserCapabilities.Empty;
        public readonly SemaphoreSlim CapabilityGuard = new(1,1);
        public string? ProbeId;
        public TaskCompletionSource<bool>? ProbeReply;
        public long SnapshotAt;
        public string Namespace => Browser + "_" + SessionId;
        public bool IsOpen { get { try { return Pipe.IsConnected; } catch (ObjectDisposedException) { return false; } } }
    }

    public bool HasConnectedExtensions => _peers.Values.Any(p => p.Handshaken && p.IsOpen);
    public int TabCount => _tabs.Count;

    public void Start() => _acceptLoop = Task.Run(() => AcceptLoopAsync(_stop.Token));

    private async Task AcceptLoopAsync(CancellationToken ct)
    {
        while (!ct.IsCancellationRequested)
        {
            NamedPipeServerStream? pipe = null;
            try
            {
                pipe = new NamedPipeServerStream(PipeName, PipeDirection.InOut, 8,
                    PipeTransmissionMode.Byte, PipeOptions.Asynchronous | PipeOptions.CurrentUserOnly);
                await pipe.WaitForConnectionAsync(ct);
                var peer = new BrowserPeer(Guid.NewGuid().ToString("N"), pipe);
                _peers[peer.Id] = peer;
                pipe = null;
                _ = Task.Run(() => HandlePeerAsync(peer, ct), ct);
            }
            catch (OperationCanceledException) { break; }
            catch (Exception ex) { AgentLog.Write("Connexion extension", ex); await Task.Delay(1200, ct); }
            finally { pipe?.Dispose(); }
        }
    }

    private static string NormalApp(string raw) => raw.Equals("edge", StringComparison.OrdinalIgnoreCase)
        || raw.Equals("msedge", StringComparison.OrdinalIgnoreCase) ? "msedge" : "chrome";

    private async Task HandlePeerAsync(BrowserPeer peer, CancellationToken ct)
    {
        try
        {
            while (!ct.IsCancellationRequested && peer.IsOpen)
            {
                var input = await NativeFrames.ReadAsync(peer.Pipe, ct);
                if (input is null) break;
                using var doc = JsonDocument.Parse(input);
                var root = doc.RootElement;
                var type = GetString(root, "type");
                if (type == "snapshot" && peer.Handshaken)
                {
                    lock (_snapshotGate) ApplySnapshot(peer, root);
                }
                else if (type == "result")
                {
                    var key = GetString(root, "requestId");
                    if (_waiting.TryGetValue(key, out var request) && request.PeerId == peer.Id &&
                        _waiting.TryRemove(key, out var ownRequest))
                        ownRequest.Completion.TrySetResult(new BridgeResponse(GetBool(root, "success"), GetString(root, "message"), GetString(root, "code")));
                }
                else if (type == "capabilities" && peer.Handshaken &&
                         peer.ProbeId is not null && GetString(root,"probeId")==peer.ProbeId)
                {
                    peer.Capabilities=BrowserCapabilities.Read(root);
                    peer.ProbeReply?.TrySetResult(true);
                }
                else if (type == "hello")
                {
                    if (peer.Handshaken) throw new InvalidDataException("Handshake dupliqué");
                    peer.Browser = NormalApp(GetString(root, "browser"));
                    var session = GetString(root, "sessionId");
                    if (session.Length > 0 && (session.Length != 32 || !session.All(char.IsAsciiHexDigit)))
                        throw new InvalidDataException("Session navigateur invalide");
                    peer.SessionId = session.Length == 32 ? session.ToLowerInvariant() : peer.Id;
                    foreach (var oldPeer in _peers.Values.Where(p => p.Id != peer.Id && p.Handshaken && p.Namespace == peer.Namespace))
                    { try { oldPeer.Pipe.Dispose(); } catch (IOException) { } }
                    peer.Capabilities = BrowserCapabilities.Read(root);
                    peer.Handshaken = true;
                    await NativeFrames.WriteAsync(peer.Pipe,
                        JsonSerializer.Serialize(new { type = "hello", protocol = 1, agent = "Taskbar Touch R10.2-HF1", version = "0.4.2.1", language = TaskbarTouch.Agent.Remote.LocalPreferences.Language }),
                        peer.WriteGuard, ct);
                }
            }
        }
        catch (OperationCanceledException) { }
        catch (Exception ex) { AgentLog.Write("Extension déconnectée", ex); }
        finally
        {
            peer.ProbeReply?.TrySetResult(false);
            _peers.TryRemove(peer.Id, out _);
            lock (_snapshotGate)
            {
                foreach (var id in _tabs.Where(x => x.Value.Peer.Id == peer.Id).Select(x => x.Key).ToList()) _tabs.TryRemove(id, out _);
                foreach (var id in _browserWindows.Where(x => x.Value.Peer.Id == peer.Id).Select(x => x.Key).ToList())
                    _browserWindows.TryRemove(id, out _);
            }
            foreach (var item in _waiting.Where(x => x.Value.PeerId == peer.Id).ToArray())
                if (_waiting.TryRemove(item.Key, out var pending))
                    pending.Completion.TrySetResult(new(false, "Extension déconnectée pendant l'action", "BROWSER_RECONNECTING"));
            // Do not dispose WriteGuard while an in-flight writer may still Release it.
            peer.Pipe.Dispose();
        }
    }

    private void ApplySnapshot(BrowserPeer peer, JsonElement msg)
    {
        var browser = peer.Browser; // Bound at hello; cannot switch profile/browser via a snapshot.
        var fresh = new HashSet<string>();
        var freshParents = new HashSet<string>();
        if (!msg.TryGetProperty("windows", out var windows) || windows.ValueKind != JsonValueKind.Array) return;
        peer.SnapshotAt = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
        foreach (var win in windows.EnumerateArray().Take(100))
        {
            int nativeWindowId = GetInt(win, "id");
            if (nativeWindowId <= 0) continue;
            var parent = $"bw_{peer.Namespace}_{nativeWindowId}";
            freshParents.Add(parent);
            var bounds = new System.Drawing.Rectangle(GetInt(win, "left"), GetInt(win, "top"),
                Math.Max(1, GetInt(win, "width")), Math.Max(1, GetInt(win, "height")));
            string monitor = DisplayManager.ForRectangle(bounds);
            bool minimized = GetString(win, "state") == "minimized";
            bool isFocusedBrowserWindow = GetBool(win, "focused") && !minimized;
            // La qualification PWA est effectuée par l'agent Windows via l'AUMID,
            // jamais par la seule indication popup transmise par l'extension.
            string windowApplication = browser;
            int tabsCount = 0;
            string tabTitle = "";
            if (win.TryGetProperty("tabs", out var tabs) && tabs.ValueKind == JsonValueKind.Array)
            {
                foreach (var tab in tabs.EnumerateArray().Take(Math.Max(0, 700 - fresh.Count)))
                {
                    var tabId = GetInt(tab, "id");
                    if (tabId <= 0) continue;
                    ++tabsCount;
                    if (tabsCount == 1) tabTitle = GetString(tab, "title");
                    var id = $"bt_{peer.Namespace}_{tabId}";
                    fresh.Add(id);
                    string? icon = GetString(tab, "faviconPngBase64");
                    if (icon?.Length > 35_000) icon = null;
                    bool isForegroundTab = isFocusedBrowserWindow && GetBool(tab, "active");
                    long previous = _tabs.TryGetValue(id, out var old) ? old.LastActive : 0L;
                    if (isForegroundTab && (old is null || !old.Active))
                        previous = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
                    _tabs[id] = new TabEntry(id, parent, GetString(tab, "title"), windowApplication,
                        monitor, icon, tabId, nativeWindowId, isForegroundTab, previous, peer, minimized);
                }
            }
            _browserWindows[parent] = new BrowserWindowEntry(peer, nativeWindowId,
                bounds, GetString(win, "kind"), tabsCount, tabTitle);
        }
        foreach (var id in _tabs.Where(x => x.Value.Peer.Id == peer.Id && !fresh.Contains(x.Key)).Select(x => x.Key).ToList())
            _tabs.TryRemove(id, out _);
        foreach (var id in _browserWindows.Where(x => x.Value.Peer.Id == peer.Id && !freshParents.Contains(x.Key)).Select(x => x.Key).ToList())
            _browserWindows.TryRemove(id, out _);
    }

    /// <summary>
    /// Une PWA native identifiée par un AUMID validé peut également être remontée
    /// comme un onglet par l'extension. Masquer ce doublon UNIQUEMENT lorsqu'il y a
    /// une correspondance 1:1 entre fenêtres, navigateurs, géométries et type/titre.
    /// Si deux fenêtres se ressemblent, garder les deux : aucune perte de tâche.
    /// </summary>
    public object[] GetTabs(IReadOnlyList<WindowDto>? nativeWindows = null)
    {
        PwaWindowMatcher.ChromiumWindow[] chromium;
        TabEntry[] entries;
        lock (_snapshotGate)
        {
            chromium = _browserWindows.Select(pair => new PwaWindowMatcher.ChromiumWindow(
                pair.Key, pair.Value.Peer.Browser, pair.Value.Bounds,
                pair.Value.Kind, pair.Value.TabCount, pair.Value.TabTitle)).ToArray();
            entries = _tabs.Values.ToArray();
        }
        var matchedParents = PwaWindowMatcher.ConfirmedParents(
            nativeWindows ?? Array.Empty<WindowDto>(), chromium);
        return entries.Where(t => !matchedParents.Contains(t.ParentId))
            .OrderBy(x => x.Application).ThenBy(x => x.Title).Select(t => (object)new
            {
                id = t.Id, tabId = t.Id, windowId = t.ParentId, title = t.Title,
                application = t.Application, monitorId = t.MonitorId,
                faviconPngBase64 = t.Icon, iconPngBase64 = t.Icon,
                foreground = t.Active, minimized = t.Minimized, lastActive = t.LastActive
            }).ToArray();
    }

    public async Task<BridgeResponse> TouchTabAsync(string tabId, string monitorId, bool maximize,
        bool allowMinimize, CancellationToken ct, bool directMaximize = false, bool toggleMaximize = false)
    {
        if (!_tabs.TryGetValue(tabId, out var t)) return new(false, "Onglet indisponible : actualisez la liste après synchronisation", "TAB_UNAVAILABLE");
        var incompatible=await RequireCapabilityAsync(t.Peer,"touchTab",ct,
            optionalFavorite:string.IsNullOrEmpty(monitorId), touchModes:directMaximize||toggleMaximize);
        if(incompatible is not null)return incompatible;
        var screen = string.IsNullOrEmpty(monitorId) ? null : DisplayManager.Find(monitorId);
        if (screen is null && !string.IsNullOrEmpty(monitorId)) return new(false, "Écran cible introuvable");
        object? monitor = screen is null ? null : new { x = screen.WorkingArea.X, y = screen.WorkingArea.Y,
            width = screen.WorkingArea.Width, height = screen.WorkingArea.Height };
        return await SendCommandAsync(t.Peer, new { type = "touchTab", tabId = t.TabId,
            windowId = t.WindowId, maximize, allowMinimize, directMaximize, toggleMaximize, monitor }, ct);
    }

    public async Task BroadcastLanguageAsync(string language, CancellationToken ct)
    {
        foreach (var peer in _peers.Values) {
            try { await NativeFrames.WriteAsync(peer.Pipe, JsonSerializer.Serialize(new { type = "uiLanguage", language }), peer.WriteGuard, ct); }
            catch (Exception ex) when (ex is IOException or ObjectDisposedException or OperationCanceledException) { }
        }
    }

    public async Task<BridgeResponse> LayoutTabAsync(string tabId, string monitorId, string layout, CancellationToken ct)
    {
        if (!_tabs.TryGetValue(tabId, out var t)) return new(false, "Onglet indisponible : actualisez la liste après synchronisation", "TAB_UNAVAILABLE");
        var incompatible=await RequireCapabilityAsync(t.Peer,"layoutTab",ct);
        if(incompatible is not null)return incompatible;
        if (layout is not ("left" or "right" or "top" or "bottom" or "maximize")) return new(false, "Disposition inconnue");
        if (string.IsNullOrEmpty(monitorId)) monitorId = t.MonitorId;
        var screen = DisplayManager.Find(monitorId);
        if (screen is null) return new(false, "Écran cible introuvable");
        var a = screen.WorkingArea;
        return await SendCommandAsync(t.Peer, new { type = "layoutTab", tabId = t.TabId, windowId = t.WindowId,
            layout, monitor = new { x = a.X, y = a.Y, width = a.Width, height = a.Height } }, ct);
    }

    public async Task<BridgeResponse> ActivateTabAsync(string tabId, CancellationToken ct)
    {
        if (!_tabs.TryGetValue(tabId, out var t)) return new(false, "Onglet indisponible : actualisez la liste après synchronisation", "TAB_UNAVAILABLE");
        return await SendCommandAsync(t.Peer, new { type = "activateTab", tabId = t.TabId, windowId = t.WindowId }, ct);
    }

    public async Task<BridgeResponse> MoveTabAsync(string tabId, string monitorId, bool maximize, CancellationToken ct)
    {
        if (!_tabs.TryGetValue(tabId, out var t)) return new(false, "Onglet indisponible : actualisez la liste après synchronisation", "TAB_UNAVAILABLE");
        var screen = DisplayManager.Find(monitorId);
        if (screen is null) return new(false, "Écran cible introuvable");
        var area = screen.WorkingArea;
        var bounds = new { x = area.Left, y = area.Top, width = area.Width, height = area.Height };
        // Déplacer la fenêtre Chrome/Edge parente sans détacher l'onglet.
        return await SendCommandAsync(t.Peer,
            new { type = "moveTab", tabId = t.TabId, windowId = t.WindowId, monitor = bounds, maximize }, ct);
    }

    public async Task<BridgeResponse> ToggleMaximizeTabAsync(string tabId, CancellationToken ct)
    {
        if (!_tabs.TryGetValue(tabId, out var t)) return new(false, "Onglet indisponible : actualisez la liste après synchronisation", "TAB_UNAVAILABLE");
        return await SendCommandAsync(t.Peer, new { type = "toggleMaximizeWindow", tabId = t.TabId, windowId = t.WindowId }, ct);
    }

    public async Task<BridgeResponse> CloseTabAsync(string tabId, CancellationToken ct)
    {
        if (!_tabs.TryGetValue(tabId, out var t)) return new(false, "Onglet déjà fermé ou extension déconnectée", "TAB_UNAVAILABLE");
        return await SendCommandAsync(t.Peer, new { type = "closeTab", tabId = t.TabId, windowId = t.WindowId }, ct);
    }

    public async Task<BridgeResponse> MinimizeBrowserWindowAsync(string parentId, CancellationToken ct)
    {
        if (!_browserWindows.TryGetValue(parentId, out var w)) return new(false, "Fenêtre Chromium absente : synchronisation requise", "TAB_UNAVAILABLE");
        return await SendCommandAsync(w.Peer, new { type = "minimizeWindow", windowId = w.BrowserWindowId }, ct);
    }

    public string ConnectionSummary() => string.Join("\n", _peers.Values.Where(p=>p.Handshaken && p.IsOpen)
        .Select(p=>p.Browser+" · "+(string.IsNullOrEmpty(p.Capabilities.Version)?"v?":"v"+p.Capabilities.Version)+
            " · "+p.Capabilities.Features.Count+" capabilities · "+p.SessionId[..Math.Min(8,p.SessionId.Length)]));

    public object[] Diagnostics() => _peers.Values.Where(p=>p.Handshaken).Select(p=>(object)new {
        browser=p.Browser, extensionId=p.Capabilities.ExtensionId, version=p.Capabilities.Version,
        connected=p.IsOpen, capabilitiesReceived=p.Capabilities.Received,
        capabilities=p.Capabilities.Features.OrderBy(x=>x).ToArray(),
        lastSnapshotUtcMs=p.SnapshotAt, session=p.SessionId[..Math.Min(8,p.SessionId.Length)]
    }).ToArray();

    private async Task<BridgeResponse?> RequireCapabilityAsync(BrowserPeer peer,string command,CancellationToken ct,
        bool optionalFavorite=false,bool touchModes=false)
    {
        bool Live() => peer.IsOpen && peer.Handshaken && _peers.ContainsKey(peer.Id);
        if(!Live())return new(false,"Extension en cours de reconnexion","BROWSER_RECONNECTING");
        if(peer.Capabilities.Supports(command,optionalFavorite,touchModes))return null;
        // Re-read features once on this specific connection. No action is sent during the probe.
        try {
            await peer.CapabilityGuard.WaitAsync(ct);
            try {
                if(!peer.Capabilities.Supports(command,optionalFavorite,touchModes)) {
                    var completion=new TaskCompletionSource<bool>(TaskCreationOptions.RunContinuationsAsynchronously);
                    peer.ProbeReply=completion;peer.ProbeId=Guid.NewGuid().ToString("N");
                    try {
                        await NativeFrames.WriteAsync(peer.Pipe,JsonSerializer.Serialize(new {type="capabilitiesRequest",probeId=peer.ProbeId}),peer.WriteGuard,ct);
                        await completion.Task.WaitAsync(TimeSpan.FromMilliseconds(750),ct);
                    }
                    catch(TimeoutException) { /* Unknown is not evidence of an outdated binary. */ }
                    finally {peer.ProbeId=null;peer.ProbeReply=null;}
                }
            } finally {peer.CapabilityGuard.Release();}
        } catch(Exception ex) when(ex is IOException or ObjectDisposedException or OperationCanceledException) {
            return new(false,"Extension en cours de reconnexion","BROWSER_RECONNECTING");
        }
        if(!Live())return new(false,"Extension en cours de reconnexion","BROWSER_RECONNECTING");
        if(peer.Capabilities.Supports(command,optionalFavorite,touchModes))return null;
        string version=string.IsNullOrEmpty(peer.Capabilities.Version)?"version non annoncée":"v"+peer.Capabilities.Version;
        if(!peer.Capabilities.Received) return new(false,"Capacités non reçues pour "+peer.Browser+" ("+version+"). Rechargez l’extension de ce profil.","BROWSER_CAPABILITIES_UNKNOWN");
        return new(false,"Commande "+command+" non annoncée par "+peer.Browser+" ("+version+"). Vérifiez l’extension de ce profil.","BROWSER_CAPABILITY_MISSING");
    }

    private async Task<BridgeResponse> SendCommandAsync(BrowserPeer peer, object message, CancellationToken ct)
    {
        if (!peer.IsOpen) return new(false, "Extension en cours de reconnexion", "BROWSER_RECONNECTING");
        var requestId = Guid.NewGuid().ToString("N");
        var payload = JsonSerializer.SerializeToElement(message);
        // Flatten `command` for direct MV3 dispatcher protocol.
        var fields = new Dictionary<string, object?> { ["requestId"] = requestId,
            ["deadlineUtcMs"] = DateTimeOffset.UtcNow.AddSeconds(7).ToUnixTimeMilliseconds() };
        foreach (var p in payload.EnumerateObject()) fields[p.Name] = p.Value.Clone();
        var waiter = new TaskCompletionSource<BridgeResponse>(TaskCreationOptions.RunContinuationsAsynchronously);
        _waiting[requestId] = new PendingRequest(peer.Id, waiter);
        try
        {
            await NativeFrames.WriteAsync(peer.Pipe, JsonSerializer.Serialize(fields), peer.WriteGuard, ct);
            return await waiter.Task.WaitAsync(TimeSpan.FromSeconds(8), ct);
        }
        catch (TimeoutException) { return new(false, "Extension : réponse expirée"); }
        catch (OperationCanceledException) { return new(false, "Opération annulée"); }
        catch (Exception ex) { AgentLog.Write("Commande extension", ex); return new(false, "Extension indisponible"); }
        finally { _waiting.TryRemove(requestId, out _); }
    }

    internal static string GetString(JsonElement e, string prop) =>
        e.ValueKind == JsonValueKind.Object && e.TryGetProperty(prop, out var v) && v.ValueKind == JsonValueKind.String
        ? v.GetString() ?? "" : "";
    internal static int GetInt(JsonElement e, string prop) =>
        e.ValueKind == JsonValueKind.Object && e.TryGetProperty(prop, out var v) && v.ValueKind == JsonValueKind.Number && v.TryGetInt32(out var n) ? n : 0;
    internal static bool GetBool(JsonElement e, string prop) =>
        e.ValueKind == JsonValueKind.Object && e.TryGetProperty(prop, out var v) && v.ValueKind == JsonValueKind.True;

    public async Task NotifyAgentStoppedAsync()
    {
        using var limit = new CancellationTokenSource(TimeSpan.FromMilliseconds(800));
        var message = JsonSerializer.Serialize(new { type = "agentStopped", protocol = 1, reason = "user-quit" });
        await Task.WhenAll(_peers.Values.ToArray().Select(async peer => {
            try { await NativeFrames.WriteAsync(peer.Pipe, message, peer.WriteGuard, limit.Token).ConfigureAwait(false); }
            catch (Exception ex) when (ex is IOException or ObjectDisposedException or OperationCanceledException) { }
        })).ConfigureAwait(false);
    }

    public void DisconnectExtensions()
    {
        foreach (var peer in _peers.Values) { try { peer.Pipe.Dispose(); } catch (IOException) { } }
    }
    public void Dispose()
    {
        if (Interlocked.Exchange(ref _disposed, 1) != 0) return;
        _stop.Cancel();
        DisconnectExtensions();
        // The accept/read loops can still observe this token while they unwind.
    }
}
