using System.Text.Json;
using System.Security.Cryptography;
using System.Text;

namespace TaskbarTouch.Agent.Core;

internal sealed class AgentSettings
{
    public string CertificateThumbprint { get; set; } = "";
    public List<TrustedDevice> Devices { get; set; } = [];
}
internal sealed class TrustedDevice
{
    public string DeviceId { get; set; } = "";
    public string Name { get; set; } = "";
    public string TokenHash { get; set; } = "";
    public DateTime PairedUtc { get; set; }
}

internal sealed class AgentSettingsStore
{
    private readonly object _gate = new();
    private readonly string _file = Path.Combine(AgentPaths.Root, "settings.json");
    private AgentSettings _settings;

    public AgentSettingsStore()
    {
        try
        {
            _settings = File.Exists(_file)
                ? JsonSerializer.Deserialize<AgentSettings>(File.ReadAllText(_file)) ?? new()
                : new AgentSettings();
        }
        catch (Exception ex)
        {
            AgentLog.Write("Configuration invalide; créer une configuration vide", ex);
            _settings = new();
        }
    }

    public string CertificateThumbprint
    {
        get { lock (_gate) return _settings.CertificateThumbprint; }
        set { lock (_gate) { _settings.CertificateThumbprint = value; Save(); } }
    }

    public IReadOnlyList<TrustedDevice> Devices
    {
        get
        {
            lock (_gate) return _settings.Devices.Select(x => new TrustedDevice
            {
                DeviceId = x.DeviceId, Name = x.Name, TokenHash = x.TokenHash,
                PairedUtc = x.PairedUtc
            }).ToList();
        }
    }

    public void AddDevice(string id, string name, string token)
    {
        var key = Hash(id, token);
        lock (_gate)
        {
            _settings.Devices.RemoveAll(d => d.DeviceId == id);
            _settings.Devices.Add(new TrustedDevice {
                DeviceId = id, Name = name, TokenHash = key, PairedUtc = DateTime.UtcNow });
            Save();
        }
    }

    public bool Authorized(string? id, string? token)
    {
        if (string.IsNullOrWhiteSpace(id) || string.IsNullOrWhiteSpace(token) ||
            id.Length > 100 || token.Length != 64) return false;
        var candidate = Convert.FromHexString(Hash(id, token));
        lock (_gate)
        {
            foreach (var d in _settings.Devices)
            {
                if (d.DeviceId != id || d.TokenHash.Length != 64) continue;
                try
                {
                    if (CryptographicOperations.FixedTimeEquals(candidate, Convert.FromHexString(d.TokenHash)))
                        return true;
                }
                catch (FormatException) { }
            }
        }
        return false;
    }

    public void RemoveDevice(string id)
    {
        lock (_gate) { _settings.Devices.RemoveAll(d => d.DeviceId == id); Save(); }
    }

    private static string Hash(string id, string token) =>
        Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(id + "|" + token)));

    private void Save()
    {
        var data = JsonSerializer.Serialize(_settings, new JsonSerializerOptions { WriteIndented = true });
        // Atomic replace: prevents truncating pairing tokens during a crash.
        var temp = _file + ".tmp";
        File.WriteAllText(temp, data, Encoding.UTF8);
        File.Move(temp, _file, true);
    }
}
