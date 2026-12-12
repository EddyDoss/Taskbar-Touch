using System.Security.Cryptography;

namespace TaskbarTouch.Agent.Remote;

/// <summary>Single-use, short-lived consent challenge, bound to authenticated phone AND action.
/// No shutdown occurs while preparing. Not persisted; no replay after agent restart.</summary>
internal sealed class PowerConfirmationStore(Func<long>? clock = null)
{
    internal const long LifetimeMs = 30_000;
    private readonly Func<long> _now = clock ?? (() => Environment.TickCount64);
    private readonly object _gate = new();
    private sealed record Entry(string Device, string Action, long Expires);
    private readonly Dictionary<string, Entry> _pending = new(StringComparer.Ordinal);
    private long _nextAllowed;
    internal static bool IsAction(string action) => action is "shutdown" or "restart" or "logoff";

    public string? Issue(string device, string action)
    {
        if (string.IsNullOrWhiteSpace(device) || device.Length > 256 || !IsAction(action)) return null;
        lock (_gate)
        {
            var now = _now();
            foreach (var key in _pending.Where(x => x.Value.Expires <= now || x.Value.Device == device).Select(x => x.Key).ToArray())
                _pending.Remove(key);
            if (now < _nextAllowed || _pending.Count >= 64) return null;
            var nonce = Convert.ToHexString(RandomNumberGenerator.GetBytes(24));
            _pending.Add(nonce, new(device, action, now + LifetimeMs));
            return nonce;
        }
    }
    public bool Consume(string device, string action, string nonce)
    {
        if (!IsAction(action) || nonce.Length != 48) return false;
        lock (_gate)
        {
            var now = _now();
            if (!_pending.TryGetValue(nonce, out var entry)) return false;
            if (entry.Expires <= now) { _pending.Remove(nonce); return false; }
            if (now < _nextAllowed || entry.Device != device || entry.Action != action) return false;
            _pending.Clear(); // Also cancel a second phone's now-stale confirmation.
            _nextAllowed = now + 10_000;
            return true;
        }
    }
}
