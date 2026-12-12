using Microsoft.Win32;
using System.Security.Cryptography;
using System.Text.Json;
using TaskbarTouch.Agent.Core;

namespace TaskbarTouch.Agent.Browser;

/// <summary>
/// Enregistre le Native Messaging host local pour les extensions Taskbar Touch.
/// Détection automatique stricte + association explicite des IDs Chrome / Edge
/// quand le profil est verrouillé ou que la version de l'extension diffère.
/// </summary>
internal static class BrowserHostRegistration
{
    public const string HostName = "com.taskbartouch.bridge";
    private static readonly object Gate = new();
    private const string TrustedProtocolR97Sha256 = "6FE454B2A7BE2475778F3D16EDC7AAA954C162E7CA246A8BEAC294CC509F1A0A";
    private const string TrustedProtocolSha256 = "E02DE0651F0C8B85E2C9A7327C2FE7736A3FCE2FF8D314C72379D2BB5C898BCE";
    private const string TrustedBackgroundR97Sha256 = "9F1A1BE743244A3118CC3DE88E4AFD1819AB15C115CFD18366DEEDC52379D77E";
    private const string TrustedBackgroundR98Sha256 = "25AFCA6028CF435992CC288CE9EE1B87117DAF9B817874FBFE07CEAF58F9C8D2";
    private const string TrustedBackgroundSha256 = "CD3E749E7088AE8201E596D4E681A8E9AF7D4D2C489A489C2A7467BD171F0025";
    private const string TrustedCommandsR97Sha256 = "7EE4D494787CB66521C905F62609D932E175CC96FC3008629B94DD312CCA9552";
    private const string TrustedCommandsSha256 = "3FA05B5A6111DCD08EE8FE82A131E1C739930F29AA2EA4295613CE8895EC4818";
    private const string TrustedFaviconSha256 = "CEF378FE19BB4041073AEDB7296FCE455D9C0B85ACA464F2F3108E4F85592575";
    private const string TrustedFaviconR98Sha256 = "F96BD23FB2830A673FDA42B21D613C1E08EB256771E6E7F1C6B6FC041DAABB62";
    private static string[] _lastVerifiedIds = [];
    private static string _status = "En attente de détection";
    private static int _found;
    private static bool _associationDisabled = File.Exists(DisabledFile);
    private static string DisabledFile => Path.Combine(AgentPaths.Root, "browser", "association-disabled.flag");
    private static int _scanInFlight;
    public static string Status { get { lock (Gate) return _status; } }
    public static int FoundCount { get { lock (Gate) return _found; } }

    private static bool IsId(string value) => value.Length == 32 && value.All(x => x >= 'a' && x <= 'p');

    private static IEnumerable<(string Browser, string Root)> BrowserRoots()
    {
        var local = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
        yield return ("Chrome", Path.Combine(local, "Google", "Chrome", "User Data"));
        yield return ("Edge", Path.Combine(local, "Microsoft", "Edge", "User Data"));
    }

    private static string? ReadString(JsonElement e, string key) =>
        e.ValueKind == JsonValueKind.Object && e.TryGetProperty(key, out var prop) && prop.ValueKind == JsonValueKind.String
            ? prop.GetString() : null;

    private static bool IsTaskbarTouch(JsonElement entry)
    {
        if (entry.ValueKind != JsonValueKind.Object) return false;
        if (!entry.TryGetProperty("manifest", out var manifest) || manifest.ValueKind != JsonValueKind.Object) return false;
        if (ReadString(manifest, "name") != "Taskbar Touch Browser") return false;
        if (!manifest.TryGetProperty("permissions", out var permissions) || permissions.ValueKind != JsonValueKind.Array ||
            !permissions.EnumerateArray().Any(p => p.ValueKind == JsonValueKind.String && p.GetString() == "nativeMessaging")) return false;
        if (!manifest.TryGetProperty("background", out var background) || ReadString(background, "service_worker") != "src/background.js") return false;
        return true;
    }

    private static bool TrustedFile(string file, params string[] trustedHashes)
    {
        if (!File.Exists(file) || new FileInfo(file).Length > 1_000_000) return false;
        using var input = File.OpenRead(file);
        var hash = SHA256.HashData(input);
        return trustedHashes.Any(expected => hash.AsSpan().SequenceEqual(Convert.FromHexString(expected)));
    }

    private static bool TrustedExtensionDirectory(string path)
    {
        try
        {
            return TrustedFile(Path.Combine(path, "src", "protocol.mjs"), TrustedProtocolSha256, TrustedProtocolR97Sha256) &&
                   TrustedFile(Path.Combine(path, "src", "background.js"), TrustedBackgroundSha256, TrustedBackgroundR97Sha256, TrustedBackgroundR98Sha256) &&
                   TrustedFile(Path.Combine(path, "src", "commands.mjs"), TrustedCommandsSha256, TrustedCommandsR97Sha256) &&
                   TrustedFile(Path.Combine(path, "src", "favicon.mjs"), TrustedFaviconSha256, TrustedFaviconR98Sha256);
        }
        catch (IOException) { return false; }
        catch (UnauthorizedAccessException) { return false; }
    }

    private static IEnumerable<string> CandidateDirectories(string root, string extensionId, JsonElement entry)
    {
        var prefPath = ReadString(entry, "path");
        if (!string.IsNullOrWhiteSpace(prefPath))
        {
            var resolved = Path.IsPathRooted(prefPath) ? prefPath : Path.Combine(root, prefPath);
            yield return resolved;
        }
        var installed = Path.Combine(root, "Extensions", extensionId);
        if (Directory.Exists(installed))
        {
            foreach (var version in Directory.EnumerateDirectories(installed).Take(15))
                yield return version;
        }
    }

    private static IEnumerable<string> ProfilePreferenceFiles(string browserRoot)
    {
        if (!Directory.Exists(browserRoot)) yield break;
        foreach (var profile in Directory.EnumerateDirectories(browserRoot).Take(80))
        {
            var basename = Path.GetFileName(profile);
            if (basename.Equals("Default", StringComparison.OrdinalIgnoreCase) ||
                basename.StartsWith("Profile ", StringComparison.OrdinalIgnoreCase))
            {
                foreach (var name in new[] { "Preferences", "Secure Preferences" })
                {
                    var prefs = Path.Combine(profile, name);
                    if (File.Exists(prefs)) yield return prefs;
                }
            }
        }
    }

    private static HashSet<string> DiscoverInstalledExtensionIds()
    {
        var ids = new HashSet<string>(StringComparer.Ordinal);
        foreach (var (_, root) in BrowserRoots())
        {
            try
            {
                foreach (var file in ProfilePreferenceFiles(root))
                {
                    try
                    {
                        if (new FileInfo(file).Length > 40_000_000) continue;
                        using var stream = File.Open(file, FileMode.Open, FileAccess.Read, FileShare.ReadWrite | FileShare.Delete);
                        using var document = JsonDocument.Parse(stream);
                        if (document.RootElement.ValueKind != JsonValueKind.Object ||
                            !document.RootElement.TryGetProperty("extensions", out var exts) || exts.ValueKind != JsonValueKind.Object ||
                            !exts.TryGetProperty("settings", out var settings) || settings.ValueKind != JsonValueKind.Object) continue;
                        foreach (var prop in settings.EnumerateObject())
                        {
                            var id = prop.Name.ToLowerInvariant();
                            if (!IsId(id) || !IsTaskbarTouch(prop.Value)) continue;
                            if (CandidateDirectories(Path.GetDirectoryName(file)!, id, prop.Value).Any(TrustedExtensionDirectory)) ids.Add(id);
                        }
                    }
                    catch (Exception ex) when (ex is IOException or JsonException or UnauthorizedAccessException
                        or InvalidOperationException or System.Security.SecurityException)
                    {
                        AgentLog.Write("Profil Chromium non lisible pendant la détection", ex);
                    }
                }
            }
            catch (Exception ex) when (ex is IOException or UnauthorizedAccessException)
            {
                AgentLog.Write("Racine Chromium non accessible", ex);
            }
        }
        return ids;
    }

    private static string HostExecutable()
    {
        var executable = Environment.ProcessPath ?? throw new InvalidOperationException("Chemin EXE inconnu");
        if (!File.Exists(executable)) throw new FileNotFoundException("Agent Windows absent", executable);
        return executable; // Le MEME EXE reçoit l'origin Native Messaging via ses arguments.
    }

    /// <summary>
    /// Pendant la migration R9.6 -> R9.7, reprendre seulement les origines
    /// déjà autorisées dans NOTRE manifeste auparavant enregistré dans HKCU.
    /// Ne découvre ni n'ajoute d'ID inconnu en cas d'échec de scan du profil.
    /// </summary>
    private static string[] PreviousRegisteredIds()
    {
        try
        {
            var filename = Path.Combine(AgentPaths.Root, "browser", HostName + ".json");
            if (!File.Exists(filename) || new FileInfo(filename).Length > 64_000) return [];
            bool registered = false;
            foreach (var view in RegistryViews())
            foreach (var browser in new[] { @"Google\Chrome", @"Microsoft\Edge" })
            {
                using var hive = RegistryKey.OpenBaseKey(RegistryHive.CurrentUser, view);
                using var key = hive.OpenSubKey($@"Software\{browser}\NativeMessagingHosts\{HostName}");
                if (string.Equals(key?.GetValue("")?.ToString(), filename, StringComparison.OrdinalIgnoreCase))
                    registered = true;
            }
            if (!registered) return [];
            using var document = JsonDocument.Parse(File.ReadAllText(filename));
            var root = document.RootElement;
            if (ReadString(root, "name") != HostName || ReadString(root, "type") != "stdio") return [];
            var oldHostPath = ReadString(root, "path") ?? "";
            var oldName = Path.GetFileName(oldHostPath);
            if (!oldName.Equals("TaskbarTouch.Agent.exe", StringComparison.OrdinalIgnoreCase) &&
                !oldName.Equals("TaskbarTouch.BrowserHost.exe", StringComparison.OrdinalIgnoreCase)) return [];
            if (!root.TryGetProperty("allowed_origins", out var origins) || origins.ValueKind != JsonValueKind.Array) return [];
            return origins.EnumerateArray().Where(v => v.ValueKind == JsonValueKind.String)
                .Select(v => v.GetString() ?? "")
                .Where(v => v.StartsWith("chrome-extension://", StringComparison.Ordinal) && v.EndsWith("/", StringComparison.Ordinal))
                .Select(v => v["chrome-extension://".Length..^1])
                .Where(IsId).Distinct(StringComparer.Ordinal).Take(32).ToArray();
        }
        catch (Exception ex) when (ex is IOException or JsonException or UnauthorizedAccessException or
            InvalidOperationException or System.Security.SecurityException or ArgumentException)
        {
            AgentLog.Write("Réparation du précédent manifeste Native Messaging impossible", ex);
            return [];
        }
    }

    private static IEnumerable<RegistryView> RegistryViews()
    {
        // Chromium checks the 32-bit view first. Repair both, without touching HKLM.
        yield return RegistryView.Registry32;
        if (Environment.Is64BitOperatingSystem) yield return RegistryView.Registry64;
    }

    private static void ClearRegistrations()
    {
        foreach (var view in RegistryViews())
        foreach (var browser in new[] { @"Google\Chrome", @"Microsoft\Edge" })
        {
            using var hive = RegistryKey.OpenBaseKey(RegistryHive.CurrentUser, view);
            hive.DeleteSubKey($@"Software\{browser}\NativeMessagingHosts\{HostName}", false);
        }
    }

    internal static bool IsAuthorizedOrigin(string origin)
    {
        const string prefix = "chrome-extension://";
        if (!origin.StartsWith(prefix, StringComparison.Ordinal) || !origin.EndsWith("/", StringComparison.Ordinal)) return false;
        var id = origin[prefix.Length..^1];
        if (!IsId(id)) return false;
        lock (Gate) return !_associationDisabled && PreviousRegisteredIds().Contains(id, StringComparer.Ordinal);
    }

    // Explicit user repair re-enables a previously revoked association.
    public static string RepairAutomatic()
    {
        lock (Gate)
        {
            File.Delete(DisabledFile);
            _associationDisabled = false;
        }
        return RefreshAutomatic();
    }

    // Les IDs sont publics (chrome://extensions), PAS des jetons d'accès.
    // Leur autorisation est une action explicite de l'utilisateur dans l'agent Windows.
    private static string ManualFile => Path.Combine(AgentPaths.Root, "browser", "authorized-extension-ids.json");

    private static (string Chrome, string Edge) ReadManualIds()
    {
        try
        {
            var file = ManualFile;
            if (!File.Exists(file) || new FileInfo(file).Length > 4096) return ("", "");
            using var document = JsonDocument.Parse(File.ReadAllText(file));
            var root = document.RootElement;
            var chrome = (ReadString(root, "Chrome") ?? "").Trim().ToLowerInvariant();
            var edge = (ReadString(root, "Edge") ?? "").Trim().ToLowerInvariant();
            return (IsId(chrome) ? chrome : "", IsId(edge) ? edge : "");
        }
        catch (Exception ex) when (ex is IOException or JsonException or UnauthorizedAccessException or
            System.Security.SecurityException or ArgumentException)
        {
            AgentLog.Write("IDs manuels Chromium illisibles", ex);
            return ("", "");
        }
    }

    public static string ManualChromeId { get { lock (Gate) return ReadManualIds().Chrome; } }
    public static string ManualEdgeId { get { lock (Gate) return ReadManualIds().Edge; } }

    private static string[] ManualIdsForOrigins()
    {
        var manual = ReadManualIds();
        return new[] { manual.Chrome, manual.Edge }.Where(IsId).Distinct(StringComparer.Ordinal).ToArray();
    }

    private static string WriteHostRegistration(IEnumerable<string> candidateIds, string origin)
    {
        var ids = candidateIds.Where(IsId).Distinct(StringComparer.Ordinal)
            .Take(32).OrderBy(x => x, StringComparer.Ordinal).ToArray();
        _found = ids.Length;
        if (ids.Length == 0)
        {
            _status = "Aucun ID autorisé : pont existant conservé ; utiliser l'association manuelle";
            return _status;
        }
        try
        {
            var exe = HostExecutable();
            var root = Path.Combine(AgentPaths.Root, "browser");
            Directory.CreateDirectory(root);
            var filename = Path.Combine(root, HostName + ".json");
            var json = JsonSerializer.Serialize(new
            {
                name = HostName,
                description = "Taskbar Touch : pont local autorisé Chrome et Edge",
                path = exe,
                type = "stdio",
                allowed_origins = ids.Select(id => $"chrome-extension://{id}/").ToArray()
            }, new JsonSerializerOptions { WriteIndented = true });
            if (!File.Exists(filename) || File.ReadAllText(filename) != json)
            {
                var temp = filename + ".tmp";
                File.WriteAllText(temp, json);
                File.Move(temp, filename, true);
            }
            foreach (var view in RegistryViews())
            foreach (var browser in new[] { @"Google\Chrome", @"Microsoft\Edge" })
            {
                using var hive = RegistryKey.OpenBaseKey(RegistryHive.CurrentUser, view);
                using var key = hive.CreateSubKey($@"Software\{browser}\NativeMessagingHosts\{HostName}");
                if (key is null) throw new IOException($"Clé Native Messaging {browser}/{view} indisponible");
                key.SetValue("", filename, RegistryValueKind.String);
            }
            _status = $"Pont {origin} : {ids.Length} ID autorisé(s) · même TaskbarTouch.Agent.exe";
            return _status;
        }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException or
            InvalidOperationException or System.Security.SecurityException)
        {
            _status = "Enregistrement Native Messaging impossible : " + ex.Message;
            AgentLog.Write("Pont Chromium", ex);
            return _status;
        }
    }

    /// <summary>
    /// Autorisation MANUELLE par l'utilisateur : valider la syntaxe des IDs affichés
    /// dans chrome://extensions / edge://extensions, puis réparer le registre HKCU.
    /// La détection automatique conserve sa vérification de fichiers stricts.
    /// </summary>
    public static string RegisterManual(string chromeId, string edgeId)
    {
        var chrome = (chromeId ?? "").Trim().ToLowerInvariant();
        var edge = (edgeId ?? "").Trim().ToLowerInvariant();
        if ((chrome.Length > 0 && !IsId(chrome)) || (edge.Length > 0 && !IsId(edge)))
            throw new ArgumentException("ID invalide : copier les 32 lettres a-p depuis chrome://extensions ou edge://extensions.");
        if (chrome.Length == 0 && edge.Length == 0)
            throw new ArgumentException("Saisir au moins un ID d'extension (Chrome ou Edge).");
        lock (Gate)
        {
            File.Delete(DisabledFile);
            _associationDisabled = false;
            Directory.CreateDirectory(Path.GetDirectoryName(ManualFile)!);
            var temp = ManualFile + ".tmp";
            File.WriteAllText(temp, JsonSerializer.Serialize(new { Chrome = chrome, Edge = edge },
                new JsonSerializerOptions { WriteIndented = true }));
            File.Move(temp, ManualFile, true);
            return WriteHostRegistration(new[] { BundledExtension.Id }.Concat(_lastVerifiedIds).Concat(ManualIdsForOrigins()).Concat(PreviousRegisteredIds()),
                "manuel enregistré et réparé");
        }
    }

    public static string RefreshAutomatic()
    {
        if (Interlocked.CompareExchange(ref _scanInFlight, 1, 0) != 0) return Status;
        try
        {
            lock (Gate)
            {
                if (_associationDisabled) return "Pont dissocié : cliquer sur Réparer pour le réactiver";
                // Bootstrap deterministic; no dependence on profile files or installation order.
                WriteHostRegistration(new[] { BundledExtension.Id }.Concat(ManualIdsForOrigins()).Concat(PreviousRegisteredIds()),
                    "identité R10 stable");
            }
            var scannedIds = DiscoverInstalledExtensionIds();
            lock (Gate)
            {
                if (_associationDisabled) return "Agent arrêté : détection désactivée";
                _lastVerifiedIds = scannedIds.ToArray();
                // Ne jamais supprimer un ID autorisé par l'utilisateur sous prétexte
                // que Chrome a verrouillé Preferences, ni un ID enregistré auparavant.
                var allowed = new[] { BundledExtension.Id }.Concat(scannedIds).Concat(ManualIdsForOrigins()).Concat(PreviousRegisteredIds());
                return WriteHostRegistration(allowed, scannedIds.Count > 0 ? "automatique" : "réparé");
            }
        }
        finally { Interlocked.Exchange(ref _scanInFlight, 0); }
    }

    /// <summary>Révocation explicite. NE PAS appeler lors d'un simple Quitter tray.</summary>
    public static void Unregister()
    {
        lock (Gate)
        {
            _associationDisabled = true;
            Directory.CreateDirectory(Path.GetDirectoryName(DisabledFile)!);
            File.WriteAllText(DisabledFile, "Association révoquée explicitement. Réparer pour réactiver.");
            ClearRegistrations();
            _lastVerifiedIds = [];
            try { File.Delete(Path.Combine(AgentPaths.Root, "browser", HostName + ".json")); }
            catch (IOException ex) { AgentLog.Write("Retrait manifeste", ex); }
            try { File.Delete(ManualFile); }
            catch (Exception ex) when (ex is IOException or UnauthorizedAccessException) { AgentLog.Write("Retrait IDs manuels", ex); }
            _status = "Pont dissocié explicitement";
            _found = 0;
        }
    }
}
