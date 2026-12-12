using System.Diagnostics;
using System.Drawing;
using System.Text;
using TaskbarTouch.Agent.Core;

namespace TaskbarTouch.Agent.Windows;

internal sealed record WindowDto(string id, string title, string application, string monitorId,
    bool minimized, bool foreground, string? iconPngBase64, long lastActive,
    string? pwaId = null, string? pwaName = null, string? pwaBrowser = null,
    string? observedAppId = null, string? identityDiagnosis = null,
    int x = 0, int y = 0, int width = 0, int height = 0, string? executablePath = null);

internal sealed record WindowResult(bool success, string message, bool moved = false, bool focused = false);

internal sealed class WindowManager
{
    private sealed record Registration(nint Hwnd, uint ProcessId, string Id);
    private readonly object _gate = new();
    private readonly object _readGate = new();
    private WindowDto[] _latest = [];
    private int _refreshing;

    public IReadOnlyList<WindowDto> CachedWindows { get { lock (_gate) return _latest; } }
    public void RefreshInBackground()
    {
        if (Interlocked.CompareExchange(ref _refreshing, 1, 0) != 0) return;
        _ = Task.Run(() =>
        {
            try { ReadWindows(); }
            catch (Exception ex) { AgentLog.Write("Actualisation des fenêtres", ex); }
            finally { Interlocked.Exchange(ref _refreshing, 0); }
        });
    }
    private readonly Dictionary<nint, Registration> _handles = [];
    private readonly Dictionary<string, nint> _reverse = [];
    private readonly WindowIconResolver _icons = new();
    private readonly WindowAppIdentityResolver _appIds = new();
    private readonly Dictionary<string, long> _lastFocus = [];
    // A window remaining in the foreground must not receive a new timestamp
    // on EVERY Android poll; that would trigger pointless redraws on the S8.
    private string? _previousForeground;

    public IReadOnlyList<WindowDto> ReadWindows()
    {
        lock (_readGate) return ReadWindowsCore();
    }

    private IReadOnlyList<WindowDto> ReadWindowsCore()
    {
        var windows = new List<(nint Hwnd, string Title, uint Pid, string App,
            string MonitorId, bool Minimized, bool Foreground,
            WindowAppIdentityResolver.Inspection Inspection, System.Drawing.Rectangle Bounds, string? Icon, string? Executable)>();
        var front = NativeWindows.GetForegroundWindow();
        var myPid = Environment.ProcessId;
        NativeWindows.EnumWindows((h, _) =>
        {
            if (NativeWindows.IsWindowVisible(h) == false || NativeWindows.GetWindow(h, NativeWindows.GW_OWNER) != 0)
                return true;
            try
            {
                var style = NativeWindows.GetWindowLongPtr(h, NativeWindows.GWL_EXSTYLE).ToInt64();
                if ((style & (NativeWindows.WS_EX_TOOLWINDOW | NativeWindows.WS_EX_NOACTIVATE)) != 0)
                    return true;
                if (NativeWindows.DwmGetWindowAttribute(h, NativeWindows.DWMWA_CLOAKED,
                        out int cloaked, sizeof(int)) == 0 && cloaked != 0) return true;
                int length = NativeWindows.GetWindowTextLength(h);
                if (length is < 1 or > 20000) return true;
                var buffer = new StringBuilder(length + 1);
                NativeWindows.GetWindowText(h, buffer, buffer.Capacity);
                var title = buffer.ToString().Trim();
                if (title.Length == 0) return true;
                NativeWindows.GetWindowThreadProcessId(h, out uint pid);
                if (pid == myPid || pid == 0) return true;
                if (!NativeWindows.GetWindowRect(h, out var rect)) return true;
                var r = rect.ToRectangle();
                if (r.Width <= 0 || r.Height <= 0) return true;
                string app; string? executable = null;
                try { using var p = Process.GetProcessById((int)pid); app = p.ProcessName;
                    try { executable = p.MainModule?.FileName; } catch { } }
                catch { app = "Application"; }
                var inspection = _appIds.Inspect(h, pid, app, title);
                windows.Add((h, title, pid, app, DisplayManager.ForWindow(h),
                    NativeWindows.IsIconic(h), h == front, inspection, r, _icons.Read(h, pid, inspection.Pwa?.IconResource), executable));
            }
            catch (Exception ex) { AgentLog.Write("Fenêtre ignorée", ex); }
            return true;
        }, 0);

        var result = new List<WindowDto>(windows.Count);
        var found = windows.Select(x => x.Hwnd).ToHashSet();
        _icons.Retain(found);
        _appIds.Retain(found);
        lock (_gate)
        {
            // Exposed IDs are opaque random UUIDs, NEVER Windows handles.
            // No icon extraction or shortcut scanning inside this lock.
            foreach (var stale in _handles.Keys.Where(h => !found.Contains(h)).ToList())
            {
                var id = _handles[stale].Id;
                _reverse.Remove(id);
                _lastFocus.Remove(id);
                _handles.Remove(stale);
            }
            string? observedForeground = null;
            foreach (var x in windows)
            {
                if (!_handles.TryGetValue(x.Hwnd, out var reg) || reg.ProcessId != x.Pid)
                {
                    if (reg is not null)
                    {
                        _reverse.Remove(reg.Id);
                        _lastFocus.Remove(reg.Id);
                    }
                    reg = new Registration(x.Hwnd, x.Pid, Guid.NewGuid().ToString("N"));
                    _handles[x.Hwnd] = reg;
                    _reverse[reg.Id] = x.Hwnd;
                }
                if (x.Foreground)
                {
                    observedForeground = reg.Id;
                    if (_previousForeground != reg.Id)
                        _lastFocus[reg.Id] = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
                }
                result.Add(new WindowDto(reg.Id, x.Title, x.App, x.MonitorId, x.Minimized,
                    x.Foreground, x.Icon,
                    _lastFocus.GetValueOrDefault(reg.Id),
                    x.Inspection.Pwa?.AppId, x.Inspection.Pwa?.DisplayName, x.Inspection.Pwa?.Browser,
                    x.Inspection.ObservedAppId, x.Inspection.Diagnosis,
                    x.Bounds.X, x.Bounds.Y, x.Bounds.Width, x.Bounds.Height, x.Executable));
            }
            _previousForeground = observedForeground;
            _latest = result.ToArray();
        }
        return result;
    }

    private nint? Resolve(string id)
    {
        lock (_gate)
        {
            if (_reverse.TryGetValue(id, out var handle) && _handles.TryGetValue(handle, out var registration) &&
                NativeWindows.IsWindow(handle))
            {
                NativeWindows.GetWindowThreadProcessId(handle, out var pid);
                if (registration.Id == id && registration.ProcessId == pid) return handle;
            }
        }
        return null;
    }

    public WindowResult Touch(string id, string targetDisplayId, bool maximize, bool allowMinimize,
        bool directMaximize = false, bool toggleMaximize = false)
    {
        var hwnd = Resolve(id);
        if (!hwnd.HasValue) return new(false, "Fenêtre fermée ou identifiant périmé");
        if (string.IsNullOrEmpty(targetDisplayId)) targetDisplayId = DisplayManager.ForWindow(hwnd.Value);
        if (DisplayManager.Find(targetDisplayId) is null) return new(false, "Écran cible absent");
        bool onTarget = string.Equals(DisplayManager.ForWindow(hwnd.Value), targetDisplayId, StringComparison.OrdinalIgnoreCase);
        // Authoritative state now, not a snapshot from Android several seconds ago.
        if (allowMinimize && (!maximize || (directMaximize && NativeWindows.IsZoomed(hwnd.Value))) && onTarget && !NativeWindows.IsIconic(hwnd.Value) &&
            NativeWindows.GetForegroundWindow() == hwnd.Value) return Minimize(id);
        if (toggleMaximize && onTarget) return ToggleMaximize(id);
        return onTarget && !maximize ? Activate(id) : Move(id, targetDisplayId, maximize);
    }

    private void RememberForeground()
    {
        var front=NativeWindows.GetForegroundWindow();
        lock (_gate) {
            if (_handles.TryGetValue(front,out var registration) && _previousForeground!=registration.Id) {
                _lastFocus[registration.Id]=DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
                _previousForeground=registration.Id;
            }
        }
    }

    public WindowResult Previous()
    {
        RememberForeground();
        var front = NativeWindows.GetForegroundWindow();
        string? candidate;
        lock (_gate) candidate = _lastFocus.OrderByDescending(p => p.Value)
            .Select(p => p.Key).FirstOrDefault(id => _reverse.TryGetValue(id, out var h) && h != front && NativeWindows.IsWindow(h));
        return candidate is null ? new(false, "Aucune fenêtre précédente connue") : Activate(candidate);
    }

    public WindowResult Layout(string id, string targetDisplayId, string layout)
    {
        var hwnd = Resolve(id);
        if (!hwnd.HasValue) return new(false, "Fenêtre fermée ou identifiant périmé");
        if (layout == "maximize") return ToggleMaximize(id);
        if (string.IsNullOrEmpty(targetDisplayId)) targetDisplayId = DisplayManager.ForWindow(hwnd.Value);
        var display = DisplayManager.Find(targetDisplayId);
        if (display is null) return new(false, "Écran cible absent");
        var rectangle = Remote.WindowLayout.Calculate(display.WorkingArea, layout);
        if (rectangle is null) return new(false, "Disposition non prise en charge");
        // WS_THICKFRAME: do not pretend that a fixed-size dialog can be tiled.
        if ((NativeWindows.GetWindowLongPtr(hwnd.Value, -16).ToInt64() & 0x00040000L) == 0)
            return new(false, "Cette fenêtre ne permet pas le redimensionnement");
        if (NativeWindows.IsIconic(hwnd.Value) || NativeWindows.IsZoomed(hwnd.Value))
            NativeWindows.ShowWindow(hwnd.Value, NativeWindows.SW_RESTORE);
        var r = rectangle.Value;
        if (!NativeWindows.SetWindowPos(hwnd.Value, 0, r.X, r.Y, r.Width, r.Height,
            NativeWindows.SWP_NOZORDER | NativeWindows.SWP_NOACTIVATE))
            return new(false, "Windows a refusé le positionnement");
        RememberForeground();
        var focus = WindowActivation.BringForward(hwnd.Value);
        RememberForeground();
        if (!NativeWindows.GetWindowRect(hwnd.Value, out var actual) ||
            Math.Abs(actual.Right - actual.Left - r.Width) > 24 || Math.Abs(actual.Bottom - actual.Top - r.Height) > 24)
            return new(false, "La fenêtre impose une taille minimale différente", true, focus.Focused);
        return new(true, "Disposition appliquée", true, focus.Focused);
    }

    public WindowResult Activate(string id)
    {
        var hwnd = Resolve(id);
        if (!hwnd.HasValue) return new(false, "Fenêtre fermée ou identifiant périmé");
        RememberForeground();
        var focus = WindowActivation.BringForward(hwnd.Value);
        RememberForeground();
        return new(focus.Visible, focus.Message, false, focus.Focused);
    }

    public WindowResult Move(string id, string targetDisplayId, bool maximize)
    {
        var hwnd = Resolve(id);
        if (!hwnd.HasValue) return new(false, "Fenêtre fermée ou identifiant périmé");
        var display = DisplayManager.Find(targetDisplayId);
        if (display is null) return new(false, "Écran introuvable : disposition modifiée ?");
        var area = display.WorkingArea;
        if (area.Width < 100 || area.Height < 100) return new(false, "Surface de travail invalide");
        if (!NativeWindows.GetWindowRect(hwnd.Value, out var initial))
            return new(false, "Dimensions de la fenêtre indisponibles");

        bool onTarget = string.Equals(DisplayManager.ForWindow(hwnd.Value), targetDisplayId,
            StringComparison.OrdinalIgnoreCase);
        bool moved = false;
        bool wasMaximized = NativeWindows.IsZoomed(hwnd.Value);
        // Same monitor means activation only; keep the user's size and position.
        if (!onTarget)
        {
            if (NativeWindows.IsZoomed(hwnd.Value) || NativeWindows.IsIconic(hwnd.Value))
                NativeWindows.ShowWindow(hwnd.Value, NativeWindows.SW_RESTORE);
            if (!NativeWindows.GetWindowRect(hwnd.Value, out var geometry))
                return new(false, "Dimensions de la fenêtre indisponibles");
            var width = Math.Clamp(geometry.Right - geometry.Left, 100, area.Width);
            var height = Math.Clamp(geometry.Bottom - geometry.Top, 100, area.Height);
            var x = area.Left + (area.Width - width) / 2;
            var y = area.Top + (area.Height - height) / 2;
            if (!NativeWindows.SetWindowPos(hwnd.Value, 0, x, y, width, height,
                    NativeWindows.SWP_NOZORDER | NativeWindows.SWP_NOACTIVATE))
                return new(false, "Fenêtre protégée ou impossible à déplacer");
            moved = !onTarget;
        }
        else if (NativeWindows.IsIconic(hwnd.Value))
        {
            NativeWindows.ShowWindow(hwnd.Value, NativeWindows.SW_RESTORE);
        }

        if ((maximize || wasMaximized) && !NativeWindows.IsZoomed(hwnd.Value))
            _ = NativeWindows.ShowWindowAsync(hwnd.Value, NativeWindows.SW_MAXIMIZE);
        RememberForeground();
        var focus = WindowActivation.BringForward(hwnd.Value);
        RememberForeground();
        // Déplacement réussi même si Windows garde le focus d'une autre application.
        // Android affiche un avertissement avec focused=false, pas un faux HTTP 409.
        string message = !focus.Focused
            ? maximize ? "Agrandissement demandé ; Windows conserve le focus"
                       : "Fenêtre positionnée ; Windows conserve le focus"
            : maximize ? "Fenêtre activée et agrandissement demandé"
                       : moved ? "Fenêtre déplacée au premier plan" : "Fenêtre activée";
        return new(true, message, moved, focus.Focused);
    }

    /// <summary>Demande poliment la fermeture : l'application peut proposer d'enregistrer.</summary>
    public WindowResult ToggleMaximize(string id)
    {
        var h = Resolve(id);
        if (!h.HasValue) return new(false, "Fenêtre fermée ou ID périmé");
        if (NativeWindows.IsIconic(h.Value)) NativeWindows.ShowWindow(h.Value, NativeWindows.SW_RESTORE);
        bool wasMaximized = NativeWindows.IsZoomed(h.Value);
        NativeWindows.ShowWindow(h.Value, wasMaximized ? NativeWindows.SW_RESTORE : NativeWindows.SW_MAXIMIZE);
        RememberForeground();
        var focus = WindowActivation.BringForward(h.Value);
        RememberForeground();
        return new(true, wasMaximized ? "Fenêtre restaurée" : "Fenêtre agrandie", false, focus.Focused);
    }

    public WindowResult Close(string id)
    {
        var h = Resolve(id);
        if (!h.HasValue) return new(false, "Fenêtre déjà fermée ou ID périmé");
        return NativeWindows.PostMessage(h.Value, NativeWindows.WM_CLOSE, 0, 0)
            ? new(true, "Demande de fermeture envoyée (sauvegarde éventuelle)")
            : new(false, "Windows a refusé la demande de fermeture");
    }

    public WindowResult Minimize(string id)
    {
        var h = Resolve(id);
        if (!h.HasValue) return new(false, "Fenêtre fermée ou identifiant périmé");
        NativeWindows.ShowWindow(h.Value, NativeWindows.SW_MINIMIZE);
        return NativeWindows.IsIconic(h.Value)
            ? new(true, "Fenêtre réduite") : new(false, "Windows refuse la réduction");
    }
}
