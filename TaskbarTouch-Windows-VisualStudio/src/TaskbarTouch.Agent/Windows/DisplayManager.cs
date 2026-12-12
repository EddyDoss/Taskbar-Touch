using System.Drawing;
using System.Windows.Forms;
using System.Text.RegularExpressions;

namespace TaskbarTouch.Agent.Windows;

internal sealed record DisplayInfo(string id, string label, bool primary,
    int x, int y, int width, int height, int workX, int workY, int workWidth, int workHeight);

internal static class DisplayManager
{
    // Favorise une numérotation cohérente d'un rafraîchissement à l'autre.
    // Les DeviceName Windows \\.\DISPLAY1, DISPLAY2, etc. sont des identifiants,
    // pas des positions physiques sur le bureau (les coordonnées sont séparées).
    private static int SortIndex(Screen s)
    {
        var match = Regex.Match(s.DeviceName, @"DISPLAY(\d+)$", RegexOptions.IgnoreCase);
        return match.Success && int.TryParse(match.Groups[1].Value, out var i) ? i : int.MaxValue;
    }

    public static IReadOnlyList<DisplayInfo> GetDisplays()
    {
        var all = Screen.AllScreens.OrderBy(SortIndex).ThenBy(s => s.DeviceName).ToArray();
        return all.Select((s, i) => new DisplayInfo(s.DeviceName, $"Écran {i + 1}", s.Primary,
            s.Bounds.X, s.Bounds.Y, s.Bounds.Width, s.Bounds.Height,
            s.WorkingArea.X, s.WorkingArea.Y, s.WorkingArea.Width, s.WorkingArea.Height)).ToList();
    }

    public static Screen? Find(string id) => Screen.AllScreens.FirstOrDefault(s =>
        string.Equals(s.DeviceName, id, StringComparison.OrdinalIgnoreCase));

    public static string ForWindow(nint hwnd) => Screen.FromHandle(hwnd).DeviceName;

    public static string ForRectangle(Rectangle r)
    {
        var s = Screen.FromRectangle(r);
        return s.DeviceName;
    }
}
