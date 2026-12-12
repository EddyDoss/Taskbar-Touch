using System.Text;

namespace TaskbarTouch.Agent.Core;

internal static class AgentLog
{
    private static readonly object Gate = new();
    private static string PathName => Path.Combine(AgentPaths.Root, "agent.log");

    public static void Write(string message, Exception? exception = null)
    {
        try
        {
            var line = $"[{DateTime.Now:yyyy-MM-dd HH:mm:ss}] {message}";
            if (exception is not null) line += $" | {exception.GetType().Name}: {exception.Message}";
            lock (Gate)
            {
                File.AppendAllText(PathName, line + Environment.NewLine, Encoding.UTF8);
                var f = new FileInfo(PathName);
                if (f.Length > 2_000_000)
                    File.WriteAllText(PathName, $"[{DateTime.Now:O}] Journal renouvelé.{Environment.NewLine}");
            }
        }
        catch { /* Diagnostics must never crash the tray application. */ }
    }
}

internal static class AgentPaths
{
    public static readonly string Root = Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "TaskbarTouch");

    static AgentPaths() => Directory.CreateDirectory(Root);
}
