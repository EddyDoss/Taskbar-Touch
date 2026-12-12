using System.Threading;
using System.Windows.Forms;
using TaskbarTouch.Agent.Browser;
using TaskbarTouch.Agent.Core;

namespace TaskbarTouch.Agent;

internal static class Program
{
    [STAThread]
    private static int Main(string[] args)
    {
        // A native process can NEVER fall through to the tray, including malformed host arguments.
        var mode = AgentProcessArguments.Classify(args);
        if (mode == AgentProcessMode.NativeHost) return NativeHostProcess.Run(args);
        if (mode == AgentProcessMode.QuitRequest)
        {
            try { using var request = EventWaitHandle.OpenExisting(AgentProcessArguments.QuitEventName); request.Set(); return 0; }
            catch (WaitHandleCannotBeOpenedException) { return 0; } // Already stopped.
            catch (UnauthorizedAccessException ex) { AgentLog.Write("Arret de l'agent refuse", ex); return 2; }
        }
        if (mode != AgentProcessMode.Interactive) { AgentLog.Write("Arguments ignores : aucun agent graphique lance."); return 2; }

        using var singleton = new Mutex(true, AgentProcessArguments.MutexName, out var owner);
        if (!owner) return 0;
        ApplicationConfiguration.Initialize();
        try
        {
            AgentLog.Write($"Agent interactif demarre · PID {Environment.ProcessId} · {Environment.ProcessPath}");
            Application.Run(new TrayAgentContext());
        }
        catch (Exception ex)
        {
            MessageBox.Show(ex.ToString(), "Taskbar Touch — erreur", MessageBoxButtons.OK, MessageBoxIcon.Error);
            return 1;
        }
        finally { AgentLog.Write($"Agent interactif arrete · PID {Environment.ProcessId}"); }
        return 0;
    }
}
