using System.Diagnostics;
using System.Drawing;
using System.Drawing.Imaging;
using System.Security.Cryptography;
using TaskbarTouch.Agent.Windows;
namespace TaskbarTouch.Agent.Remote;

internal sealed record PinnedAppDto(string id, string name, string? iconPngBase64, bool isOpen, string? appId);
internal sealed record PinSnapshot(bool available, bool partial, string message, IReadOnlyList<PinnedAppDto> items);
/// <summary>Reads only the user's TaskBar pinned-shortcut folder. Does NOT pretend this is an exhaustive Windows 11 catalogue.</summary>
internal sealed class PinnedApps
{
    private sealed record Entry(string Id, string File, string Hash, string Name,
        WindowAppIdentityResolver.LauncherShortcut Shortcut, string? Icon);
    private readonly object _gate = new();
    private Dictionary<string, Entry> _entries = [];
    private DateTime _until;
    private readonly string _folder = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData),
        "Microsoft", "Internet Explorer", "Quick Launch", "User Pinned", "TaskBar");
    public PinSnapshot Read(IReadOnlyList<WindowDto> windows)
    {
        lock (_gate)
        {
            if (_until <= DateTime.UtcNow) Refresh();
            var values = _entries.Values.Select(e => new PinnedAppDto(e.Id, e.Name, e.Icon,
                windows.Any(w => Matches(e.Shortcut, w)), e.Shortcut.AppId)).ToArray();
            return new(true, true, "Raccourcis épinglés accessibles ; certaines épingles Windows peuvent ne pas être exposées.", values);
        }
    }
    private void Refresh()
    {
        var found = new Dictionary<string, Entry>();
        try
        {
            if (Directory.Exists(_folder))
            foreach (var file in Directory.EnumerateFiles(_folder, "*.lnk", new EnumerationOptions {
                RecurseSubdirectories = false, IgnoreInaccessible = true, AttributesToSkip = FileAttributes.ReparsePoint }).Take(100))
            {
                if (!SafeFile(file)) continue;
                var shortcut = WindowAppIdentityResolver.ReadLauncher(file);
                if (shortcut is null || shortcut.Target.StartsWith(@"\\", StringComparison.Ordinal)) continue;
                if (string.IsNullOrWhiteSpace(shortcut.Target) && string.IsNullOrWhiteSpace(shortcut.AppId)) continue;
                var id = Convert.ToHexString(SHA256.HashData(System.Text.Encoding.UTF8.GetBytes(Path.GetFullPath(file).ToUpperInvariant())))[..32];
                found[id] = new(id, file, Fingerprint(file), Path.GetFileNameWithoutExtension(file), shortcut, WindowIconResolver.ReadResourcePng(shortcut.Icon) ?? ReadIcon(shortcut.Target));
            }
            _entries = found;
        }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException)
        { _entries.Clear(); }
        _until = DateTime.UtcNow.AddSeconds(15);
    }
    private bool SafeFile(string file) => Path.GetDirectoryName(Path.GetFullPath(file))!.Equals(Path.GetFullPath(_folder), StringComparison.OrdinalIgnoreCase)
        && File.Exists(file) && (File.GetAttributes(file) & FileAttributes.ReparsePoint) == 0
        && new FileInfo(file).Length < 1_000_000;
    private static string Fingerprint(string path) => Convert.ToHexString(SHA256.HashData(File.ReadAllBytes(path)));
    private static bool Matches(WindowAppIdentityResolver.LauncherShortcut e, WindowDto w)
    {
        if (!string.IsNullOrWhiteSpace(e.AppId) && e.AppId.Equals(w.observedAppId, StringComparison.OrdinalIgnoreCase)) return true;
        bool appLink = e.Arguments.Contains("--app-id", StringComparison.OrdinalIgnoreCase) || e.Arguments.Contains("--app=", StringComparison.OrdinalIgnoreCase);
        if (appLink || w.pwaId != null) return false; // Never merge different PWA via chrome.exe.
        if (e.Target.Length == 0 || w.executablePath == null) return false;
        try { return Path.GetFullPath(Environment.ExpandEnvironmentVariables(e.Target)).Equals(w.executablePath, StringComparison.OrdinalIgnoreCase); }
        catch (Exception ex) when (ex is ArgumentException or NotSupportedException or IOException) { return false; }
    }
    private static string? ReadIcon(string file)
    {
        try
        {
            using var icon = Icon.ExtractAssociatedIcon(file);
            if (icon == null) return null;
            using var bitmap = icon.ToBitmap(); using var resized = new Bitmap(bitmap, new Size(48,48));
            using var stream = new MemoryStream(); resized.Save(stream, ImageFormat.Png);
            return Convert.ToBase64String(stream.ToArray());
        }
        catch { return null; }
    }
    public WindowResult Launch(string id, WindowManager manager)
    {
        lock (_gate)
        {
            if (!_entries.TryGetValue(id, out var e)) return new(false, "Raccourci absent : actualisez la liste");
            try
            {
                if (!SafeFile(e.File) || Fingerprint(e.File) != e.Hash)
                    return new(false, "Le raccourci a changé : actualisez avant de le lancer");
                var existing = manager.CachedWindows.FirstOrDefault(w => Matches(e.Shortcut, w));
                if (existing != null) return manager.Activate(existing.id);
                // Only a discovered and unchanged local .lnk may be launched, never a path supplied by Android.
                Process.Start(new ProcessStartInfo(e.File) { UseShellExecute = true });
                return new(true, "Lancement demandé ; la fenêtre apparaîtra lorsqu’elle sera ouverte");
            }
            catch (Exception ex) when (ex is IOException or UnauthorizedAccessException or System.ComponentModel.Win32Exception)
            { return new(false, "Impossible de lancer ce raccourci Windows"); }
        }
    }
}
