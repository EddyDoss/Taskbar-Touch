using System.Diagnostics;
using System.Runtime.InteropServices;
using Microsoft.Win32.SafeHandles;

namespace TaskbarTouch.Agent.Remote;

internal sealed record PowerResult(bool success, string code, int nativeError = 0);

/// <summary>Interactive Windows session only. Never FORCE, FORCEIFHUNG, kill or shutdown.exe.
/// A true result means Windows ACCEPTED a request, not that the operation has finished.</summary>
internal static class PowerCommands
{
    public static PowerResult Run(string action)
    {
        if (!PowerConfirmationStore.IsAction(action)) return new(false, "POWER_UNSUPPORTED");
        uint flags = action switch { "shutdown" => 0x00000008u, "restart" => 0x00000002u, _ => 0u };
        SafeAccessTokenHandle? token = null;
        TOKEN_PRIVILEGES previous = default;
        bool adjusted = false;
        try
        {
            if (action != "logoff")
            {
                using var process = Process.GetCurrentProcess();
                if (!OpenProcessToken(process.Handle, 0x0020u | 0x0008u, out var acquired))
                    return new(false, "POWER_PERMISSION_DENIED", Marshal.GetLastWin32Error());
                token = acquired;
                if (!LookupPrivilegeValue(null, "SeShutdownPrivilege", out var luid))
                    return new(false, "POWER_PERMISSION_DENIED", Marshal.GetLastWin32Error());
                var enabled = new TOKEN_PRIVILEGES { Count = 1, Luid = luid, Attributes = 0x00000002u };
                if (!AdjustTokenPrivileges(token, false, ref enabled, (uint)Marshal.SizeOf<TOKEN_PRIVILEGES>(), out previous, out _))
                    return new(false, "POWER_PERMISSION_DENIED", Marshal.GetLastWin32Error());
                int error = Marshal.GetLastWin32Error();
                if (error != 0) return new(false, "POWER_PERMISSION_DENIED", error);
                adjusted = true;
            }
            // Planned / application / other. No automatic override of unsaved-document prompts.
            bool accepted = ExitWindowsEx(flags, 0x80040000u);
            return accepted ? new(true, "POWER_REQUESTED") : new(false, "POWER_REFUSED", Marshal.GetLastWin32Error());
        }
        catch (Exception ex) when (ex is System.ComponentModel.Win32Exception or InvalidOperationException or UnauthorizedAccessException)
        { return new(false, "POWER_REFUSED"); }
        finally
        {
            if (adjusted && token is not null && !token.IsInvalid)
                _ = AdjustTokenPrivileges(token, false, ref previous, 0, nint.Zero, nint.Zero);
            token?.Dispose();
        }
    }
    [StructLayout(LayoutKind.Sequential)] private struct LUID { public uint Low; public int High; }
    [StructLayout(LayoutKind.Sequential)] private struct TOKEN_PRIVILEGES { public uint Count; public LUID Luid; public uint Attributes; }
    [DllImport("advapi32.dll", SetLastError=true)] [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool OpenProcessToken(nint process, uint access, out SafeAccessTokenHandle token);
    [DllImport("advapi32.dll", CharSet=CharSet.Unicode, SetLastError=true)] [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool LookupPrivilegeValue(string? system, string name, out LUID luid);
    [DllImport("advapi32.dll", SetLastError=true)] [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool AdjustTokenPrivileges(SafeAccessTokenHandle token, [MarshalAs(UnmanagedType.Bool)] bool disableAll,
        ref TOKEN_PRIVILEGES state, uint length, out TOKEN_PRIVILEGES previous, out uint required);
    [DllImport("advapi32.dll", SetLastError=true)] [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool AdjustTokenPrivileges(SafeAccessTokenHandle token, [MarshalAs(UnmanagedType.Bool)] bool disableAll,
        ref TOKEN_PRIVILEGES state, uint length, nint previous, nint required);
    [DllImport("user32.dll", SetLastError=true)] [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool ExitWindowsEx(uint flags, uint reason);
}
