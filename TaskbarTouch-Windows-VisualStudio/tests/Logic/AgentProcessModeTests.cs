using TaskbarTouch.Agent.Core;
internal static class AgentProcessModeTests {
 public static void Run() {
  static void Is(AgentProcessMode expected, params string[] args) {
   if(AgentProcessArguments.Classify(args)!=expected)throw new Exception("Unexpected process mode: "+string.Join(" ",args));
  }
  Is(AgentProcessMode.Interactive);Is(AgentProcessMode.QuitRequest,"--quit");
  Is(AgentProcessMode.NativeHost,"chrome-extension://ldhocjaoghajoalahkgkbifoheghdnig/","--parent-window=0");
  Is(AgentProcessMode.NativeHost,"--parent-window=0");Is(AgentProcessMode.NativeHost,"--native-host");
  Is(AgentProcessMode.NativeHost,"--quit","--parent-window=0");
  Is(AgentProcessMode.Invalid,"--unknown");Is(AgentProcessMode.Invalid,"something");
  Console.WriteLine("HF1: 8 process-mode cases passed");
 }
}
