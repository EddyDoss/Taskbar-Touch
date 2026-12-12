using System.Drawing;
using System.Drawing.Drawing2D;
using System.Windows.Forms;
using TaskbarTouch.Agent.Windows;
namespace TaskbarTouch.Agent;

/// <summary>Read-only topology preview, derived from the same real display data as the table.</summary>
internal sealed class AgentMonitorMap : Control
{
    public AgentPalette Theme {get;set;}
    private IReadOnlyList<DisplayInfo> _screens=Array.Empty<DisplayInfo>();
    public AgentMonitorMap(AgentPalette theme){Theme=theme;DoubleBuffered=true;SetStyle(ControlStyles.ResizeRedraw,true);AccessibleRole=AccessibleRole.Graphic;AccessibleName="Windows display arrangement";}
    public void UpdateScreens(IReadOnlyList<DisplayInfo> screens){if(_screens.SequenceEqual(screens))return;_screens=screens;Invalidate();}
    protected override void OnPaint(PaintEventArgs e)
    {
        e.Graphics.Clear(Theme.Surface);if(_screens.Count==0 || Width<40 || Height<40)return;
        double left=_screens.Min(x=>(double)x.x),top=_screens.Min(x=>(double)x.y);
        double right=_screens.Max(x=>(double)x.x+Math.Max(1,x.width)),bottom=_screens.Max(x=>(double)x.y+Math.Max(1,x.height));
        double scale=Math.Min((Width-24)/(right-left),(Height-24)/(bottom-top));
        double offsetX=(Width-(right-left)*scale)/2,offsetY=(Height-(bottom-top)*scale)/2;
        e.Graphics.SmoothingMode=SmoothingMode.AntiAlias;
        for(int i=0;i<_screens.Count;i++) {
            var screen=_screens[i];var box=new RectangleF((float)(offsetX+(screen.x-left)*scale),(float)(offsetY+(screen.y-top)*scale),(float)(Math.Max(1,screen.width)*scale),(float)(Math.Max(1,screen.height)*scale));
            box.Inflate(-2,-2);if(box.Width<3 || box.Height<3)continue;
            using var shape=AgentPalette.Rounded(box,4*DeviceDpi/96f);
            using var fill=new LinearGradientBrush(box,screen.primary?Theme.Selection:Theme.SurfaceEnd,Theme.Surface,90f);
            using var pen=new Pen(screen.primary?Theme.Accent:Theme.Border,screen.primary?2:1);
            e.Graphics.FillPath(fill,shape);e.Graphics.DrawPath(pen,shape);
            TextRenderer.DrawText(e.Graphics,(i+1).ToString(),Font,Rectangle.Round(box),Theme.Text,TextFormatFlags.HorizontalCenter|TextFormatFlags.VerticalCenter);
        }
    }
}
