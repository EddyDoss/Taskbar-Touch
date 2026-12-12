using System.Collections.Concurrent;
using System.Net;
using System.Security.Cryptography;

namespace TaskbarTouch.Agent.Core;

internal sealed class PairingAuthority
{
    private readonly AgentSettingsStore _settings;
    private readonly object _gate = new();
    private string _pin = "";
    private DateTime _pinExpires = DateTime.MinValue;
    private readonly ConcurrentDictionary<string, (int Count, DateTime Since)> _failures = new();

    public PairingAuthority(AgentSettingsStore settings)
    {
        _settings = settings;
        RenewPin();
    }
    public string CurrentPin
    {
        get
        {
            lock (_gate)
            {
                if (DateTime.UtcNow >= _pinExpires) RenewPinInternal();
                return _pin;
            }
        }
    }
    public DateTime PinExpiresUtc
    {
        get { lock (_gate) return _pinExpires; }
    }
    public void RenewPin()
    {
        lock (_gate) RenewPinInternal();
    }
    private void RenewPinInternal()
    {
        _pin = RandomNumberGenerator.GetInt32(0, 1_000_000).ToString("D6");
        _pinExpires = DateTime.UtcNow.AddMinutes(10);
    }

    public string? Pair(string clientIp, string deviceId, string deviceName, string attemptedPin)
    {
        if (deviceId.Length is < 8 or > 100 || deviceName.Length is < 1 or > 100 ||
            attemptedPin.Length != 6 || !attemptedPin.All(char.IsAsciiDigit)) return null;
        var now = DateTime.UtcNow;
        var attempts = _failures.GetOrAdd(clientIp, _ => (0, now));
        if (attempts.Since.AddMinutes(5) < now) attempts = (0, now);
        if (attempts.Count >= 5) return null;
        lock (_gate)
        {
            if (now >= _pinExpires) RenewPinInternal();
            if (attemptedPin != _pin)
            {
                _failures[clientIp] = (attempts.Count + 1, attempts.Since);
                return null;
            }
            _failures.TryRemove(clientIp, out _);
            string token = Convert.ToHexString(RandomNumberGenerator.GetBytes(32)).ToLowerInvariant();
            _settings.AddDevice(deviceId, deviceName, token);
            RenewPinInternal();
            AgentLog.Write($"Téléphone associé : {deviceName}");
            return token;
        }
    }
}
