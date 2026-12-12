using System.Collections.Concurrent;
using System.Windows.Forms;

namespace TaskbarTouch.Agent.Windows;

/// <summary>STA dispatcher. Stop cancels queued work before the message loop is stopped.</summary>
internal sealed class UiDispatcher : IDisposable
{
    private readonly Control _handle = new();
    private readonly int _uiThread = Environment.CurrentManagedThreadId;
    private readonly ConcurrentDictionary<long, Action> _pending = new();
    private long _sequence;
    private int _stopped;

    public UiDispatcher() { _ = _handle.Handle; }

    public Task<T> RunAsync<T>(Func<T> call)
    {
        if (Volatile.Read(ref _stopped) != 0)
            return Task.FromException<T>(new ObjectDisposedException(nameof(UiDispatcher)));
        if (Environment.CurrentManagedThreadId == _uiThread) return Task.FromResult(call());
        var tcs = new TaskCompletionSource<T>(TaskCreationOptions.RunContinuationsAsynchronously);
        var id = Interlocked.Increment(ref _sequence);
        _pending[id] = () => tcs.TrySetCanceled();
        try
        {
            if (Volatile.Read(ref _stopped) != 0) throw new ObjectDisposedException(nameof(UiDispatcher));
            _handle.BeginInvoke(new MethodInvoker(() =>
            {
                try
                {
                    if (Volatile.Read(ref _stopped) == 0 && !tcs.Task.IsCompleted) tcs.TrySetResult(call());
                    else tcs.TrySetCanceled();
                }
                catch (Exception ex) { tcs.TrySetException(ex); }
                finally { _pending.TryRemove(id, out _); }
            }));
        }
        catch (Exception ex) { _pending.TryRemove(id, out _); tcs.TrySetException(ex); }
        return tcs.Task;
    }

    public void Stop()
    {
        Interlocked.Exchange(ref _stopped, 1);
        foreach (var p in _pending)
            if (_pending.TryRemove(p.Key, out var cancel)) cancel();
    }
    public void Dispose() { Stop(); _handle.Dispose(); }
}
