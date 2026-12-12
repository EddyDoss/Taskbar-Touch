using System.Diagnostics;
using System.Drawing;
using System.Drawing.Imaging;
using System.Runtime.InteropServices;

namespace TaskbarTouch.Agent.Windows;

/// <summary>Window/PWA icons. Short warm-up avoids caching a launch-time browser icon for 90 s.</summary>
internal sealed class WindowIconResolver
{
    private sealed record Cached(uint Pid, string? Image, string? Resource, DateTime FirstSeen, DateTime Until);
    private readonly object _gate = new();
    private readonly Dictionary<nint, Cached> _cache = new();

    public void Retain(IReadOnlySet<nint> openHandles)
    {
        lock (_gate)
            foreach (var old in _cache.Keys.Where(h => !openHandles.Contains(h)).ToArray()) _cache.Remove(old);
    }

    public string? Read(nint hwnd, uint pid, string? iconResource = null)
    {
        var now = DateTime.UtcNow;
        var firstSeen = now;
        lock (_gate)
        {
            if (_cache.TryGetValue(hwnd, out var cached) && cached.Pid == pid)
            {
                firstSeen = cached.FirstSeen;
                if (cached.Resource == iconResource && cached.Until > now) return cached.Image;
            }
        }
        string? png = null;
        Icon? icon = null;
        bool specific = false;
        try
        {
            // Metadata is supplied only for an identity-confirmed PWA; never execute RelaunchCommand.
            if (!string.IsNullOrWhiteSpace(iconResource)) icon = ReadResourceIcon(iconResource);
            specific = icon is not null;
            if (icon is null)
            {
                foreach (var size in new[] { NativeWindows.ICON_BIG, NativeWindows.ICON_SMALL2, NativeWindows.ICON_SMALL })
                {
                    var ok = NativeWindows.SendMessageTimeout(hwnd, NativeWindows.WM_GETICON, size,
                        0, NativeWindows.SMTO_ABORTIFHUNG, 60, out nint nativeIcon);
                    if (ok == 0 || nativeIcon == 0) continue;
                    icon = CloneBorrowed(nativeIcon);
                    if (icon is not null) { specific = true; break; }
                }
            }
            if (icon is null)
            {
                foreach (var index in new[] { NativeWindows.GCLP_HICON, NativeWindows.GCLP_HICONSM })
                {
                    var hicon = NativeWindows.GetClassLongPtr(hwnd, index);
                    if (hicon != 0) icon = CloneBorrowed(hicon);
                    if (icon is not null) break;
                }
            }
            if (icon is null)
            {
                using var process = Process.GetProcessById(checked((int)pid));
                if (process.MainModule?.FileName is string exe && File.Exists(exe)) icon = Icon.ExtractAssociatedIcon(exe);
            }
            if (icon is not null)
            {
                using var bitmap = icon.ToBitmap();
                using var scaled = new Bitmap(bitmap, new Size(48, 48));
                using var stream = new MemoryStream();
                scaled.Save(stream, ImageFormat.Png);
                if (stream.Length <= 24_576) png = Convert.ToBase64String(stream.ToArray());
            }
        }
        catch { /* Protected icons: retain fallback, without capturing window contents. */ }
        finally { icon?.Dispose(); }
        // During initial launch, even WM_GETICON can still be a generic browser icon.
        var seconds = now - firstSeen < TimeSpan.FromSeconds(15) ? 1 : png is null || !specific ? 5 : 45;
        lock (_gate) _cache[hwnd] = new Cached(pid, png, iconResource, firstSeen, now.AddSeconds(seconds));
        return png;
    }

    internal static string? ReadResourcePng(string? resource)
    {
        if (string.IsNullOrWhiteSpace(resource)) return null;
        try {
            using var icon = ReadResourceIcon(resource);
            if (icon is null) return null;
            using var bitmap = icon.ToBitmap();
            using var scaled = new Bitmap(bitmap, new Size(48, 48));
            using var stream = new MemoryStream();
            scaled.Save(stream, ImageFormat.Png);
            return stream.Length <= 24_576 ? Convert.ToBase64String(stream.ToArray()) : null;
        } catch { return null; }
    }

    private static Icon? ReadResourceIcon(string resource)
    {
        // Accept local icon resources only. Never probe a UNC/network path from metadata.
        var value = resource.Trim();
        if (value.StartsWith("@", StringComparison.Ordinal)) value = value[1..];
        int index = 0;
        int comma = value.LastIndexOf(',');
        if (comma >= 0 && int.TryParse(value[(comma + 1)..].Trim(), out var parsed))
        { index = parsed; value = value[..comma]; }
        var path = Environment.ExpandEnvironmentVariables(value.Trim().Trim('"'));
        if (path.Length < 3 || !char.IsAsciiLetter(path[0]) || path[1] != ':' ||
            (path[2] != '\\' && path[2] != '/') || !File.Exists(path)) return null;
        nint large = 0, small = 0;
        try
        {
            var count = ExtractIconEx(path, index, out large, out small, 1);
            return count > 0 && count != uint.MaxValue ? CloneBorrowed(large != 0 ? large : small) : null;
        }
        catch { return null; }
        finally
        {
            if (large != 0) NativeWindows.DestroyIcon(large);
            if (small != 0 && small != large) NativeWindows.DestroyIcon(small);
        }
    }

    private static Icon? CloneBorrowed(nint hicon)
    {
        if (hicon == 0) return null;
        try { using var borrowed = Icon.FromHandle(hicon); return (Icon)borrowed.Clone(); }
        catch { return null; }
    }
    [DllImport("shell32.dll", CharSet = CharSet.Unicode, EntryPoint = "ExtractIconExW")]
    private static extern uint ExtractIconEx(string file, int index, out nint large, out nint small, uint count);
}
