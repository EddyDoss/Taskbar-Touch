using System.Globalization;
using System.Text.Json;
using TaskbarTouch.Agent.Core;
namespace TaskbarTouch.Agent.Remote;

/// <summary>PC preferences are a fallback. An explicit setting from an authenticated phone takes precedence.</summary>
internal static class LocalPreferences
{
    private static readonly object Gate = new();
    private static readonly string FilePath = Path.Combine(AgentPaths.Root, "preferences-r10.json");
    private sealed record Values(string? Language = null, bool? AutoHide = null, bool FromPhone = false);
    private static Values _value = Load();
    private static DateTime _phoneSeen;
    public static bool PhonePriority { get { lock(Gate) return DateTime.UtcNow - _phoneSeen < TimeSpan.FromSeconds(40); } }
    private static Values Load()
    { try { return JsonSerializer.Deserialize<Values>(File.ReadAllText(FilePath)) ?? new(); } catch { return new(); } }
    public static string Language
    {
        get { lock (Gate) return _value.Language is "fr" or "en" ? _value.Language :
            CultureInfo.InstalledUICulture.TwoLetterISOLanguageName == "fr" ? "fr" : "en"; }
    }
    public static bool FromPhone { get { lock(Gate) return _value.FromPhone; } }
    public static void Update(string? language, bool? autoHide, bool fromPhone)
    {
        lock (Gate)
        {
            if (!fromPhone && PhonePriority) return;
            if (fromPhone) _phoneSeen = DateTime.UtcNow;
            var updated = new Values(language is "fr" or "en" ? language : _value.Language,
                autoHide ?? _value.AutoHide, fromPhone);
            if (updated == _value) return; // Heartbeats do not rewrite the file every 20 seconds.
            _value = updated;
            Directory.CreateDirectory(AgentPaths.Root);
            var temp = FilePath + ".tmp"; File.WriteAllText(temp, JsonSerializer.Serialize(_value));
            File.Move(temp, FilePath, true);
        }
    }
}
