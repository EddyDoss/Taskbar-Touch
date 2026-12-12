// Types minimaux pour tester la logique pure, PAS l'agent ni les API Windows.
namespace TaskbarTouch.Agent.Windows {
    internal sealed record WindowDto(string id, string title, string application, string monitorId,
        bool minimized=false, bool foreground=false, string? iconPngBase64=null, long lastActive=0,
        string? pwaId=null, string? pwaName=null, string? pwaBrowser=null,
        string? observedAppId=null, string? identityDiagnosis=null,
        int x=0, int y=0, int width=800, int height=900);
}
namespace TaskbarTouch.Agent.Core {
    internal static class AgentLog { public static void Write(string message, Exception? ex=null) { } }
}
