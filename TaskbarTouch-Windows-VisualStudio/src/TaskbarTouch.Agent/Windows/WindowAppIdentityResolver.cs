using System.Runtime.InteropServices;
using System.Runtime.InteropServices.ComTypes;
using System.Text;
using System.Text.RegularExpressions;

namespace TaskbarTouch.Agent.Windows;

/// <summary>
/// R9.3 : interrogation EN LECTURE SEULE des propriétés de chaque HWND Chromium.
/// On n'infère jamais une PWA d'un titre, d'un favicon ou du seul chrome.exe.
/// </summary>
internal sealed class WindowAppIdentityResolver
{
    internal sealed record Identity(string AppId, string DisplayName, string Browser, string? IconResource = null);
    internal sealed record Inspection(Identity? Pwa, string? ObservedAppId, string Diagnosis);
    private sealed record LinkInfo(string Name, bool HasAppLaunchArgument, string? IconResource);
    private sealed record WindowIdCache(uint Pid, string? AppId, string? DisplayName,
        string? IconResource, string? RelaunchCommand, string ReadStatus, DateTime FirstSeen, DateTime Until);

    private static readonly Regex ChromiumWebAppId = new(
        @"^(?<base>[A-Za-z0-9_.-]{2,90})\._crx_[a-p]{32}(?:\.[A-Za-z0-9_. -]{1,70})?$",
        RegexOptions.Compiled | RegexOptions.IgnoreCase | RegexOptions.CultureInvariant);

    private readonly object _gate = new();
    private readonly Dictionary<nint, WindowIdCache> _windowCache = [];
    private Dictionary<string, LinkInfo> _links = new(StringComparer.OrdinalIgnoreCase);
    private DateTime _linksUntil;
    private bool _linkScanInFlight;

    internal static bool IsChromiumProcess(string exe) =>
        exe.Equals("chrome", StringComparison.OrdinalIgnoreCase) ||
        exe.Equals("msedge", StringComparison.OrdinalIgnoreCase) ||
        exe.Equals("chromium", StringComparison.OrdinalIgnoreCase);

    /// <summary>La signature _crx_ indique une fenêtre applicative Chromium (web app ou extension app), jamais un nom d'onglet.</summary>
    internal static string? BrowserForPwa(string executable, string? appUserModelId)
    {
        if (!IsChromiumProcess(executable) || string.IsNullOrWhiteSpace(appUserModelId)) return null;
        return ChromiumWebAppId.IsMatch(appUserModelId.Trim())
            ? BrowserFromBase(executable, appUserModelId)
            : null;
    }

    private static string? BrowserFromBase(string executable, string appId)
    {
        int separator = appId.IndexOf('.');
        var prefix = separator >= 0 ? appId[..separator] : appId;
        bool chrome = prefix.StartsWith("Chrome", StringComparison.OrdinalIgnoreCase) ||
                      prefix.StartsWith("Chromium", StringComparison.OrdinalIgnoreCase);
        bool edge = prefix.StartsWith("MSEdge", StringComparison.OrdinalIgnoreCase) ||
                    prefix.StartsWith("MicrosoftEdge", StringComparison.OrdinalIgnoreCase);
        if (edge && executable.Equals("msedge", StringComparison.OrdinalIgnoreCase)) return "edge";
        if (chrome && (executable.Equals("chrome", StringComparison.OrdinalIgnoreCase) ||
                       executable.Equals("chromium", StringComparison.OrdinalIgnoreCase))) return "chrome";
        return null;
    }

    internal Inspection Inspect(nint hwnd, uint pid, string executable, string windowTitle)
    {
        if (!IsChromiumProcess(executable)) {
            var properties = ReadWindowProperties(hwnd);
            return new(null, properties.Id, "Application Windows classique");
        }
        WindowIdCache entry;
        lock (_gate)
        {
            if (_windowCache.TryGetValue(hwnd, out var cached) && cached.Pid == pid && cached.Until > DateTime.UtcNow)
                entry = cached;
            else
            {
                var (observed, name, icon, command, status) = ReadWindowProperties(hwnd);
                var now = DateTime.UtcNow;
                var first = cached is not null && cached.Pid == pid ? cached.FirstSeen : now;
                var retrySeconds = now - first < TimeSpan.FromSeconds(15) ? 1 : observed is null ? 5 : 30;
                entry = new WindowIdCache(pid, observed, name, icon, command, status, first, now.AddSeconds(retrySeconds));
                _windowCache[hwnd] = entry;
            }
        }
        string? appId = entry.AppId;
        if (string.IsNullOrWhiteSpace(appId)) return new(null, null, entry.ReadStatus);
        appId = appId.Trim();
        string? browser = BrowserForPwa(executable, appId);
        // La base Chromium peut comporter des suffixes liés au canal/installation.
        // Ne jamais déduire une PWA d'un simple titre ou du PID partagé chrome.exe.
        string proof = "AppID _crx_ sur HWND";
        // Évite de parcourir tous les raccourcis pour le simple AppID « Chrome ».
        if (browser is null && (appId.IndexOf('.') < 0 || BrowserFromBase(executable, appId) is null))
            return new(null, appId, "AppID navigateur/générique, sans signature PWA");
        // Certains Chromium utilisent un AppID personnalisé. Il doit alors être corroboré
        // par un raccourci installé dont l'ID est IDENTIQUE et dont les arguments
        // lancent explicitement --app-id / --app (pas un raccourci Chrome générique).
        var link = ShortcutInfos().GetValueOrDefault(appId);
        if (browser is null && (link?.HasAppLaunchArgument == true || HasAppLaunchArgument(entry.RelaunchCommand)))
        {
            browser = BrowserFromBase(executable, appId);
            proof = link?.HasAppLaunchArgument == true ? "AppID HWND = raccourci d'application" : "AppID HWND + relance applicative";
        }
        if (browser is null)
            return new(null, appId, "AppID lu, mais sans preuve PWA (navigateur/profil)");
        var label = entry.DisplayName ?? link?.Name;
        if (string.IsNullOrWhiteSpace(label)) label = CleanTitle(windowTitle, browser);
        if (string.IsNullOrWhiteSpace(label))
            return new(null, appId, "AppID PWA sans nom exploitable");
        return new(new Identity(appId, label, browser, entry.IconResource ?? link?.IconResource), appId, proof +
            (link is null ? " · raccourci absent" : " · raccourci reconnu"));
    }

    internal Identity? Describe(nint hwnd, uint pid, string executable, string windowTitle) =>
        Inspect(hwnd, pid, executable, windowTitle).Pwa;

    internal void Retain(IReadOnlySet<nint> active)
    {
        lock (_gate)
            foreach (var obsolete in _windowCache.Keys.Where(h => !active.Contains(h)).ToArray())
                _windowCache.Remove(obsolete);
    }

    internal static string CleanTitle(string title, string browser)
    {
        var cleaned = title.Trim();
        foreach (var suffix in browser == "edge"
            ? new[] { " - Microsoft Edge", " — Microsoft Edge", " | Microsoft Edge" }
            : new[] { " - Google Chrome", " — Google Chrome", " | Google Chrome" })
        {
            if (cleaned.EndsWith(suffix, StringComparison.OrdinalIgnoreCase))
                cleaned = cleaned[..^suffix.Length].Trim();
        }
        return string.IsNullOrWhiteSpace(cleaned) ? "Application web" : cleaned[..Math.Min(cleaned.Length, 80)];
    }

    private static bool HasAppLaunchArgument(string? arguments) => !string.IsNullOrWhiteSpace(arguments) &&
        (Regex.IsMatch(arguments, @"(?:^|\s)--app-id=(?:""[a-p]{32}""|[a-p]{32})(?:\s|$)", RegexOptions.IgnoreCase) ||
         Regex.IsMatch(arguments, @"(?:^|\s)--app(?:\s|=)", RegexOptions.IgnoreCase));

    private IReadOnlyDictionary<string, LinkInfo> ShortcutInfos()
    {
        lock (_gate)
        {
            if (_linksUntil > DateTime.UtcNow || _linkScanInFlight) return _links;
            _linkScanInFlight = true;
            // Never scan thousands of shortcuts on the UI/command path.
            _ = Task.Run(RefreshShortcutInfos);
            return _links;
        }
    }

    private void RefreshShortcutInfos()
    {
        var found = new Dictionary<string, LinkInfo>(StringComparer.OrdinalIgnoreCase);
        try
        {
            string roaming = Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData);
            var folders = new[]
            {
                Environment.GetFolderPath(Environment.SpecialFolder.StartMenu),
                Environment.GetFolderPath(Environment.SpecialFolder.CommonStartMenu),
                Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory),
                Environment.GetFolderPath(Environment.SpecialFolder.CommonDesktopDirectory),
                Path.Combine(roaming, "Microsoft", "Internet Explorer", "Quick Launch", "User Pinned", "TaskBar"),
                Path.Combine(roaming, "Microsoft", "Internet Explorer", "Quick Launch", "ImplicitAppShortcuts")
            };
            var options = new EnumerationOptions { RecurseSubdirectories = true,
                IgnoreInaccessible = true, AttributesToSkip = FileAttributes.ReparsePoint };
            foreach (var folder in folders.Where(Directory.Exists).Distinct(StringComparer.OrdinalIgnoreCase))
            {
                try
                {
                    foreach (string file in Directory.EnumerateFiles(folder, "*.lnk", options).Take(1800))
                    {
                        var info = ReadShortcut(file);
                        if (info is null || info.Value.Id.Length is < 5 or > 128) continue;
                        bool launchesApp = HasAppLaunchArgument(info.Value.Arguments);
                        var label = Path.GetFileNameWithoutExtension(file).Trim();
                        if (label.Length == 0) continue;
                        // Prefer an actual application shortcut over a generic browser link.
                        if (!found.TryGetValue(info.Value.Id, out var previous) || (!previous.HasAppLaunchArgument && launchesApp))
                            found[info.Value.Id] = new LinkInfo(label, launchesApp, info.Value.IconResource);
                    }
                }
                catch (Exception ex) when (ex is IOException or UnauthorizedAccessException)
                { /* An inaccessible folder must not remove live windows. */ }
            }
            lock (_gate) _links = found;
        }
        catch (Exception ex) { TaskbarTouch.Agent.Core.AgentLog.Write("Index des raccourcis indisponible", ex); }
        finally
        {
            lock (_gate)
            {
                _linksUntil = DateTime.UtcNow.AddMinutes(5);
                _linkScanInFlight = false;
            }
        }
    }

    private static (string Id, string? Arguments, string? IconResource)? ReadShortcut(string file)
    {
        object? link = null;
        ComApartment? com = null;
        try
        {
            com = new ComApartment();
            link = new ShellLinkObject();
            ((IPersistFile)link).Load(file, 0);
            var id = PropertyString((IPropertyStore)link);
            if (string.IsNullOrWhiteSpace(id)) return null;
            string? args = null;
            try
            {
                var buffer = new StringBuilder(2048);
                ((IShellLinkW)link).GetArguments(buffer, buffer.Capacity);
                args = buffer.ToString();
            }
            catch { /* L'AppID seul reste affichable, mais ne prouve pas une PWA. */ }
            string? icon = PropertyStringSafe((IPropertyStore)link, 3);
            if (string.IsNullOrWhiteSpace(icon))
            {
                try
                {
                    var buffer = new StringBuilder(2048);
                    ((IShellLinkW)link).GetIconLocation(buffer, buffer.Capacity, out var index);
                    if (buffer.Length > 0) icon = buffer + "," + index;
                }
                catch { /* Dedicated HWND icon remains available. */ }
            }
            return (id.Trim(), args, icon);
        }
        catch { return null; }
        finally { if (link != null) Marshal.ReleaseComObject(link); com?.Dispose(); }
    }

    internal sealed record LauncherShortcut(string? AppId, string Target, string Arguments, string? Icon);
    internal static LauncherShortcut? ReadLauncher(string file)
    {
        object? raw = null;
        using var apartment = new ComApartment();
        try
        {
            raw = new ShellLinkObject();
            ((IPersistFile)raw).Load(file, 0);
            var shell = (IShellLinkW)raw;
            var target = new StringBuilder(32768);
            shell.GetPath(target, target.Capacity, 0, 4); // SLGP_RAWPATH; never resolve or execute.
            var args = new StringBuilder(4096); shell.GetArguments(args, args.Capacity);
            var icon = new StringBuilder(2048); shell.GetIconLocation(icon, icon.Capacity, out var index);
            return new(PropertyStringSafe((IPropertyStore)raw, 5), target.ToString(), args.ToString(),
                icon.Length > 0 ? icon + "," + index : null);
        }
        catch { return null; }
        finally { if (raw != null) Marshal.ReleaseComObject(raw); }
    }

    private static (string? Id, string? Name, string? Icon, string? Command, string Status) ReadWindowProperties(nint hwnd)
    {
        IPropertyStore? store = null;
        ComApartment? com = null;
        try
        {
            com = new ComApartment();
            var iid = typeof(IPropertyStore).GUID;
            int hr = SHGetPropertyStoreForWindow(hwnd, ref iid, out store);
            if (hr < 0 || store is null) return (null, null, null, null, $"HWND: propriété inaccessible (0x{hr:X8})");
            var id = PropertyString(store);
            if (string.IsNullOrWhiteSpace(id) || id.Length > 128)
                return (null, null, null, null, "HWND: AppUserModelID absent ou invalide");
            return (id, ResolveDisplayName(PropertyStringSafe(store, 4)), PropertyStringSafe(store, 3),
                PropertyStringSafe(store, 2), "HWND: AppUserModelID trouvé");
        }
        catch (Exception ex) { return (null, null, null, null, "HWND: erreur COM " + ex.GetType().Name); }
        finally
        {
            if (store is not null) Marshal.ReleaseComObject(store);
            com?.Dispose();
        }
    }

    private static string? ResolveDisplayName(string? resource)
    {
        if (string.IsNullOrWhiteSpace(resource) || resource.Length > 2048) return null;
        if (!resource.StartsWith("@", StringComparison.Ordinal)) return resource[..Math.Min(resource.Length, 120)];
        var value = new StringBuilder(256);
        return SHLoadIndirectString(resource, value, (uint)value.Capacity, nint.Zero) >= 0 && value.Length > 0
            ? value.ToString() : null;
    }

    private static string? PropertyStringSafe(IPropertyStore store, uint propertyId)
    {
        try { return PropertyString(store, propertyId); } catch (COMException) { return null; }
    }

    private static string? PropertyString(IPropertyStore store, uint propertyId = 5)
    {
        var key = new PropertyKey(new Guid("9F4C2855-9F79-4B39-A8D0-E1D42DE1D5F3"), propertyId);
        store.GetValue(ref key, out var variant);
        try
        {
            if (variant.Pointer == nint.Zero) return null;
            return variant.Type switch
            {
                31 => Marshal.PtrToStringUni(variant.Pointer)?.Trim(), // VT_LPWSTR
                8 => Marshal.PtrToStringBSTR(variant.Pointer)?.Trim(), // VT_BSTR
                _ => null
            };
        }
        finally { PropVariantClear(ref variant); }
    }

    private sealed class ComApartment : IDisposable
    {
        private readonly bool _active;
        public ComApartment()
        {
            int hr = CoInitializeEx(nint.Zero, 0); // COINIT_MULTITHREADED
            if (hr >= 0) _active = true;
            else if (hr != unchecked((int)0x80010106)) Marshal.ThrowExceptionForHR(hr);
        }
        public void Dispose() { if (_active) CoUninitialize(); }
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct PropertyKey(Guid formatId, uint propertyId)
    {
        public Guid FormatId = formatId;
        public uint PropertyId = propertyId;
    }
    [StructLayout(LayoutKind.Explicit, Size = 24)]
    private struct PropVariant
    {
        [FieldOffset(0)] public ushort Type;
        [FieldOffset(8)] public nint Pointer;
    }

    [ComImport, Guid("00021401-0000-0000-C000-000000000046")]
    private class ShellLinkObject { }

    [ComImport, Guid("000214F9-0000-0000-C000-000000000046"),
     InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    private interface IShellLinkW
    {
        void GetPath([Out, MarshalAs(UnmanagedType.LPWStr)] StringBuilder path, int capacity, nint findData, uint flags);
        void GetIDList(out nint idList);
        void SetIDList(nint idList);
        void GetDescription([Out, MarshalAs(UnmanagedType.LPWStr)] StringBuilder description, int capacity);
        void SetDescription([MarshalAs(UnmanagedType.LPWStr)] string description);
        void GetWorkingDirectory([Out, MarshalAs(UnmanagedType.LPWStr)] StringBuilder directory, int capacity);
        void SetWorkingDirectory([MarshalAs(UnmanagedType.LPWStr)] string directory);
        void GetArguments([Out, MarshalAs(UnmanagedType.LPWStr)] StringBuilder arguments, int capacity);
        void SetArguments([MarshalAs(UnmanagedType.LPWStr)] string arguments);
        void GetHotkey(out short hotkey);
        void SetHotkey(short hotkey);
        void GetShowCmd(out int command);
        void SetShowCmd(int command);
        void GetIconLocation([Out, MarshalAs(UnmanagedType.LPWStr)] StringBuilder path, int capacity, out int index);
    }

    [ComImport, Guid("886D8EEB-8CF2-4446-8D02-CDBA1DBDCF99"),
     InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    private interface IPropertyStore
    {
        void GetCount(out uint count);
        void GetAt(uint index, out PropertyKey key);
        void GetValue(ref PropertyKey key, out PropVariant variant);
        void SetValue(ref PropertyKey key, ref PropVariant variant);
        void Commit();
    }

    [DllImport("shlwapi.dll", CharSet = CharSet.Unicode, ExactSpelling = true)]
    private static extern int SHLoadIndirectString(string source, StringBuilder target, uint capacity, nint reserved);
    [DllImport("ole32.dll", ExactSpelling = true)] private static extern int CoInitializeEx(nint reserved, uint mode);
    [DllImport("ole32.dll", ExactSpelling = true)] private static extern void CoUninitialize();
    [DllImport("shell32.dll", ExactSpelling = true)]
    private static extern int SHGetPropertyStoreForWindow(nint hwnd, ref Guid iid,
        [MarshalAs(UnmanagedType.Interface)] out IPropertyStore? store);
    [DllImport("ole32.dll", ExactSpelling = true)] private static extern int PropVariantClear(ref PropVariant variant);
}
