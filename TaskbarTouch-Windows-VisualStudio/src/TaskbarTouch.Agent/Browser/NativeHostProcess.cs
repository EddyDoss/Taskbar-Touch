using System.IO.Pipes;
using System.Text.Json;
using TaskbarTouch.Agent.Core;

namespace TaskbarTouch.Agent.Browser;

/// <summary>Browser-owned technical process. Never starts the tray or any other executable.</summary>
internal static class NativeHostProcess
{
    public static int Run(string[] args)
    {
        var origins = args.Where(x => x.StartsWith("chrome-extension://", StringComparison.OrdinalIgnoreCase)).ToArray();
        if (origins.Length != 1 || !BrowserHostRegistration.IsAuthorizedOrigin(origins[0]))
        {
            AgentLog.Write("Native Messaging : origine absente ou non autorisee ; aucune interface lancee.");
            return 2;
        }
        using var input = Console.OpenStandardInput();
        using var output = Console.OpenStandardOutput();
        using var outputGuard = new SemaphoreSlim(1, 1);
        try
        {
            using var pipe = new NamedPipeClientStream(".", BrowserPipeName.Value,
                PipeDirection.InOut, PipeOptions.Asynchronous | PipeOptions.CurrentUserOnly);
            try { pipe.Connect(5000); }
            catch (TimeoutException) { TellBrowserStopped(output, outputGuard, "not-running"); return 0; }
            using var cts = new CancellationTokenSource();
            using var pipeGuard = new SemaphoreSlim(1, 1);
            var browserToTray = PumpAsync(input, pipe, pipeGuard, cts.Token);
            var trayToBrowser = PumpAsync(pipe, output, outputGuard, cts.Token);
            var completed = Task.WhenAny(browserToTray, trayToBrowser).GetAwaiter().GetResult();
            bool agentDisconnected = completed == trayToBrowser;
            try { completed.GetAwaiter().GetResult(); }
            catch (Exception ex) when (ex is IOException or ObjectDisposedException or OperationCanceledException)
            { AgentLog.Write("Pont natif termine", ex); }
            finally { cts.Cancel(); }
            // EOF of the agent pipe also covers a forced kill of the INTERACTIVE PID.
            // Tell the extension to pause instead of creating another PID every few seconds.
            if (agentDisconnected) TellBrowserStopped(output, outputGuard, "disconnected");
            return 0;
        }
        catch (Exception ex)
        {
            AgentLog.Write("Native Messaging : lancement ou communication impossible", ex);
            return 2;
        }
    }

    private static void TellBrowserStopped(Stream output, SemaphoreSlim gate, string reason)
    {
        try
        {
            using var deadline = new CancellationTokenSource(TimeSpan.FromSeconds(1));
            NativeFrames.WriteAsync(output, JsonSerializer.Serialize(new {
                type = "agentStopped", protocol = 1, reason
            }), gate, deadline.Token).GetAwaiter().GetResult();
        }
        catch (Exception ex) when (ex is IOException or ObjectDisposedException or OperationCanceledException)
        { /* The browser may already have closed its port. */ }
    }
    private static async Task PumpAsync(Stream incoming, Stream outgoing, SemaphoreSlim gate, CancellationToken ct)
    {
        while (!ct.IsCancellationRequested)
        {
            var message = await NativeFrames.ReadAsync(incoming, ct);
            if (message is null) return;
            await NativeFrames.WriteAsync(outgoing, message, gate, ct);
        }
    }
}
