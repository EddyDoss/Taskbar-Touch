using System.Diagnostics;
using System.Runtime.InteropServices;
using TaskbarTouch.Agent.Windows;
namespace TaskbarTouch.Agent.Remote;

/// <summary>Closed command catalogue: never accepts a remote executable, URL, or key sequence.</summary>
internal static class DesktopCommands
{
    private static readonly Dictionary<string,string> Settings = new(StringComparer.Ordinal)
    {
        ["settings"] = "ms-settings:", ["wifi"] = "ms-settings:network-wifi",
        ["bluetooth"] = "ms-settings:bluetooth", ["sound"] = "ms-settings:sound",
        ["display"] = "ms-settings:display", ["taskbar-settings"] = "ms-settings:taskbar"
    };
    public static WindowResult Run(string command, WindowManager windows)
    {
        try
        {
            if (Settings.TryGetValue(command, out var page))
            {
                Process.Start(new ProcessStartInfo(page) { UseShellExecute = true });
                return new(true, "Page de paramètres demandée sur le PC");
            }
            if (command == "previous") return windows.Previous();
            return command switch
            {
                "start" => Keys(0x5B),
                "desktop" => Keys(0x5B, 0x44),
                "media-play" => Keys(0xB3),
                "media-next" => Keys(0xB0),
                "media-previous" => Keys(0xB1),
                _ => new(false, "Commande non prise en charge")
            };
        }
        catch (Exception ex) when (ex is System.ComponentModel.Win32Exception or InvalidOperationException)
        { return new(false, "Windows a refusé cette commande"); }
    }
    // The call returns only input submission status, NOT a fabricated resulting Windows UI state.
    private static WindowResult Keys(params ushort[] keys)
    {
        foreach (var modifier in new[] { 0x10, 0x11, 0x12, 0x5B, 0x5C })
            if ((GetAsyncKeyState(modifier) & 0x8000) != 0)
                return new(false, "Relâchez les touches de modification du clavier du PC");
        var events = keys.Select(k => Input(k, false))
            .Concat(keys.Reverse().Select(k => Input(k, true))).ToArray();
        uint sent = SendInput((uint)events.Length, events, Marshal.SizeOf<INPUT>());
        if (sent != events.Length)
        {
            var releases = keys.Reverse().Select(k => Input(k, true)).ToArray();
            SendInput((uint)releases.Length, releases, Marshal.SizeOf<INPUT>());
            return new(false, "Windows refuse les touches (bureau protégé ou droits différents)");
        }
        return new(true, "Commande envoyée à Windows");
    }
    private static INPUT Input(ushort key, bool up) => new()
    { type = 1, data = new InputUnion { keyboard = new KEYBDINPUT { vk = key, flags = up ? 2u : 0u } } };
    [StructLayout(LayoutKind.Sequential)] private struct INPUT { public uint type; public InputUnion data; }
    [StructLayout(LayoutKind.Explicit)] private struct InputUnion
    {
        [FieldOffset(0)] public KEYBDINPUT keyboard;
        [FieldOffset(0)] public MOUSEINPUT mouse;
    }
    [StructLayout(LayoutKind.Sequential)] private struct KEYBDINPUT
    { public ushort vk, scan; public uint flags, time; public nuint extra; }
    [StructLayout(LayoutKind.Sequential)] private struct MOUSEINPUT
    { public int dx, dy; public uint data, flags, time; public nuint extra; }
    [DllImport("user32.dll", SetLastError=true)] private static extern uint SendInput(uint count, INPUT[] inputs, int size);
    [DllImport("user32.dll")] private static extern short GetAsyncKeyState(int key);
}
