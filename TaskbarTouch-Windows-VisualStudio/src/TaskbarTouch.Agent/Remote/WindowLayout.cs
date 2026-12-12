using System.Drawing;
namespace TaskbarTouch.Agent.Remote;

/// <summary>Geometry only. No dependency on undocumented Windows 11 Snap Groups.</summary>
internal static class WindowLayout
{
    public static Rectangle? Calculate(Rectangle area, string layout)
    {
        if (area.Width < 200 || area.Height < 160) return null;
        var half = area.Width / 2;
        return layout switch
        {
            "left" => new Rectangle(area.X, area.Y, half, area.Height),
            "right" => new Rectangle(area.X + half, area.Y, area.Width - half, area.Height),
            "top" => new Rectangle(area.X, area.Y, area.Width, area.Height / 2),
            "bottom" => new Rectangle(area.X, area.Y + area.Height / 2, area.Width, area.Height - area.Height / 2),
            _ => null
        };
    }
}
