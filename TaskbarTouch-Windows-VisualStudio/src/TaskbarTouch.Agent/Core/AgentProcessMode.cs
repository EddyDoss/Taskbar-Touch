namespace TaskbarTouch.Agent.Core;

/// <summary>One distributed EXE; only an explicit normal launch can create the agent UI.</summary>
internal enum AgentProcessMode { Interactive, NativeHost, QuitRequest, Invalid }
internal static class AgentProcessArguments
{
    public const string MutexName = @"Local\TaskbarTouch_Agent_V1";
    public const string QuitEventName = @"Local\TaskbarTouch_Agent_Quit_V1";
    public static AgentProcessMode Classify(string[] args)
    {
        if (args.Any(x => x.Equals("--native-host", StringComparison.OrdinalIgnoreCase)
            || x.StartsWith("chrome-extension://", StringComparison.OrdinalIgnoreCase)
            || x.StartsWith("--parent-window=", StringComparison.OrdinalIgnoreCase)))
            return AgentProcessMode.NativeHost; // Authorization still required inside NativeHostProcess.
        if (args.Length == 1 && args[0].Equals("--quit", StringComparison.OrdinalIgnoreCase))
            return AgentProcessMode.QuitRequest;
        return args.Length == 0 ? AgentProcessMode.Interactive : AgentProcessMode.Invalid;
    }
}
