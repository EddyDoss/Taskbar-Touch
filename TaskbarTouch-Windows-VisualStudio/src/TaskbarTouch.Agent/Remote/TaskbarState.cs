using System.Runtime.InteropServices;
namespace TaskbarTouch.Agent.Remote;

internal sealed record TaskbarSnapshot(bool available, bool autoHide, string? message = null);
internal static class TaskbarState
{
    public static TaskbarSnapshot Read()
    {
        var hwnd = FindWindow("Shell_TrayWnd", null);
        if (hwnd == 0) return new(false, false, "Barre Windows introuvable");
        var data = new APPBARDATA { cbSize = (uint)Marshal.SizeOf<APPBARDATA>(), hWnd = hwnd };
        return new(true, (SHAppBarMessage(4, ref data).ToUInt64() & 1) != 0);
    }
    public static TaskbarSnapshot Set(bool autoHide)
    {
        var hwnd = FindWindow("Shell_TrayWnd", null);
        if (hwnd == 0) return new(false, false, "Barre Windows introuvable");
        var data = new APPBARDATA { cbSize = (uint)Marshal.SizeOf<APPBARDATA>(), hWnd = hwnd };
        var flags = SHAppBarMessage(4, ref data).ToUInt64();
        data.lParam = (nint)(autoHide ? flags | 1UL : flags & ~1UL);
        SHAppBarMessage(10, ref data); // ABM_SETSTATE; preserve other state bits.
        var actual = Read();
        return actual with { message = actual.available && actual.autoHide == autoHide
            ? null : "Le masquage automatique demandé n’a pas été confirmé par Windows" };
    }
    [StructLayout(LayoutKind.Sequential)] private struct APPBARDATA
    { public uint cbSize; public nint hWnd; public uint callback, edge; public int left, top, right, bottom; public nint lParam; }
    [DllImport("user32.dll", CharSet=CharSet.Unicode)] private static extern nint FindWindow(string cls, string? title);
    [DllImport("shell32.dll")] private static extern UIntPtr SHAppBarMessage(uint message, ref APPBARDATA data);
}
