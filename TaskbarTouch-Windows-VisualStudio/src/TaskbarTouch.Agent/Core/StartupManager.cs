using Microsoft.Win32;
using System.Diagnostics;

namespace TaskbarTouch.Agent.Core;

internal static class StartupManager
{
    private const string RunKey = @"Software\Microsoft\Windows\CurrentVersion\Run";
    private const string Name = "TaskbarTouchAgent";

    public static bool Enabled
    {
        get
        {
            using var key = Registry.CurrentUser.OpenSubKey(RunKey);
            return !string.IsNullOrEmpty(key?.GetValue(Name) as string);
        }
        set
        {
            using var key = Registry.CurrentUser.OpenSubKey(RunKey, writable: true)
                ?? Registry.CurrentUser.CreateSubKey(RunKey);
            if (value)
            {
                var path = Environment.ProcessPath ?? Process.GetCurrentProcess().MainModule?.FileName
                    ?? throw new InvalidOperationException("EXE introuvable");
                key.SetValue(Name, $"\"{path}\"");
            }
            else key.DeleteValue(Name, throwOnMissingValue: false);
        }
    }
}
