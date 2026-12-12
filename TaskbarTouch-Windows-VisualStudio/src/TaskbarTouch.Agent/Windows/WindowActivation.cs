namespace TaskbarTouch.Agent.Windows;

/// <summary>
/// Active une fenêtre à la demande explicite du téléphone.
/// Windows conserve toujours le dernier mot (foreground lock, UAC, bureau sécurisé).
/// Pas de simulation clavier, pas de fenêtre TOPMOST, pas de modification globale du verrou.
/// </summary>
internal static class WindowActivation
{
    internal sealed record Outcome(bool Visible, bool Focused, string Message);

    public static Outcome BringForward(nint hwnd)
    {
        if (!NativeWindows.IsWindow(hwnd)) return new(false, false, "Fenêtre fermée");
        if (NativeWindows.IsIconic(hwnd))
            NativeWindows.ShowWindowAsync(hwnd, NativeWindows.SW_RESTORE);
        if (IsFocused(hwnd)) return new(true, true, "Fenêtre déjà active");

        // L'ancien code essayait SetForegroundWindow une seule fois, puis seulement
        // SWP_NOACTIVATE : la fenêtre pouvait être visible mais restait derrière.
        if (TryActivate(hwnd) || TryActivateWithSharedInput(hwnd))
            return new(true, true, "Fenêtre placée au premier plan");

        // Fallback Z-order normal, sans état TOPMOST permanent, ni simulation d'Alt.
        // Cela rend la fenêtre plus visible sans prétendre avoir le focus Windows.
        bool raised = NativeWindows.SetWindowPos(hwnd, 0, 0, 0, 0, 0,
            NativeWindows.SWP_NOMOVE | NativeWindows.SWP_NOSIZE | NativeWindows.SWP_NOACTIVATE);
        if (IsFocused(hwnd)) return new(true, true, "Fenêtre activée");
        return raised || NativeWindows.IsWindowVisible(hwnd)
            ? new(true, false, "Fenêtre visible, mais Windows conserve le focus (UAC, menu ou verrou système)")
            : new(false, false, "Fenêtre impossible à afficher");
    }

    private static bool IsFocused(nint hwnd) => NativeWindows.GetForegroundWindow() == hwnd;

    private static bool TryActivate(nint hwnd)
    {
        // BringWindowToTop peut lever une fenêtre masquée par une autre fenêtre
        // ordinaire ; SetForegroundWindow demande ensuite le focus clavier.
        _ = NativeWindows.BringWindowToTop(hwnd);
        _ = NativeWindows.SetForegroundWindow(hwnd);
        return IsFocused(hwnd);
    }

    private static bool TryActivateWithSharedInput(nint hwnd)
    {
        uint callerThread = NativeWindows.GetCurrentThreadId();
        nint currentForeground = NativeWindows.GetForegroundWindow();
        uint foregroundThread = currentForeground == 0 ? 0 :
            NativeWindows.GetWindowThreadProcessId(currentForeground, out _);
        uint targetThread = NativeWindows.GetWindowThreadProcessId(hwnd, out _);
        var attached = new List<uint>(2);
        try
        {
            // Autorise une tentative d'activation entre files d'entrée d'un même
            // bureau interactif. AttachThreadInput peut échouer (UAC, desktop
            // distinct, thread sans file de messages) ; ne jamais forcer.
            foreach (uint thread in new[] { foregroundThread, targetThread })
            {
                if (thread == 0 || thread == callerThread || attached.Contains(thread)) continue;
                if (NativeWindows.AttachThreadInput(callerThread, thread, true))
                    attached.Add(thread);
            }
            return attached.Count > 0 && TryActivate(hwnd);
        }
        finally
        {
            // INDISPENSABLE : restaurer immédiatement l'indépendance des threads.
            for (int i = attached.Count - 1; i >= 0; i--)
                _ = NativeWindows.AttachThreadInput(callerThread, attached[i], false);
        }
    }
}
