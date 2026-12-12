using System.Drawing;
using System.Drawing.Drawing2D;
using System.Runtime.InteropServices;
using System.Text.Json;
using System.Windows.Forms;
using TaskbarTouch.Agent.Core;

namespace TaskbarTouch.Agent;

/// <summary>Visual preferences only. Never changes Windows system appearance or the pairing data.</summary>
internal sealed record AgentAppearance(bool Light = false, string Accent = "Bleu", bool ReduceMotion = false)
{
    private static string PathName => Path.Combine(AgentPaths.Root, "appearance-r101.json");
    public static AgentAppearance Load()
    {
        try { return JsonSerializer.Deserialize<AgentAppearance>(File.ReadAllText(PathName)) ?? new(); }
        catch { return new(); }
    }
    public void Save()
    {
        Directory.CreateDirectory(AgentPaths.Root);
        var temp = PathName + ".tmp";
        File.WriteAllText(temp, JsonSerializer.Serialize(this));
        File.Move(temp, PathName, true);
    }
}

/// <summary>Same navy, accents, restrained gradients and rounded shapes as Android DesignTokens.</summary>
internal sealed class AgentPalette
{
    public readonly bool Light;
    public readonly bool HighContrast = SystemInformation.HighContrast;
    public readonly Color Background, Surface, SurfaceEnd, Border, Text, Muted, Accent, Selection, OnAccent, AccentText;
    public AgentPalette(AgentAppearance appearance)
    {
        Light = appearance.Light;
        Accent = appearance.Accent switch {
            "Vert" => Color.FromArgb(38,207,139), "Orange" => Color.FromArgb(247,154,62),
            "Violet" => Color.FromArgb(167,113,255), "Rose" => Color.FromArgb(236,91,153),
            _ => Color.FromArgb(44,145,255)
        };
        Background = Light ? Color.FromArgb(241,245,250) : Color.FromArgb(7,18,31);
        Surface = Mix(Light ? Color.White : Color.FromArgb(24,43,67),Accent,Light ? .05f : .09f);
        SurfaceEnd = Mix(Surface,Background,.18f);
        Border = Mix(Light ? Color.FromArgb(185,201,220) : Color.FromArgb(52,81,111),Accent,.23f);
        Text = Light ? Color.FromArgb(19,36,58) : Color.FromArgb(242,247,252);
        Muted = Light ? Color.FromArgb(75,96,121) : Color.FromArgb(180,201,223);
        Selection = Mix(Surface,Accent,Light ? .17f : .24f);
        OnAccent = Contrast(Color.White, Accent) >= 4.5 ? Color.White : Color.FromArgb(7,18,31);
        AccentText=Accent;
        for(int step=0;step<=100;step++) {
            var candidate=Mix(Accent,Light?Color.FromArgb(7,18,31):Color.White,step/100f);
            if(new[]{Background,Surface,SurfaceEnd}.All(bg=>Contrast(candidate,bg)>=4.5)){AccentText=candidate;break;}
        }
        if (HighContrast) {
            Background=SystemColors.Window;Surface=SystemColors.Window;SurfaceEnd=SystemColors.Window;
            Border=SystemColors.WindowText;Text=SystemColors.WindowText;Muted=SystemColors.WindowText;
            Accent=SystemColors.Highlight;OnAccent=SystemColors.HighlightText;Selection=SystemColors.Highlight;AccentText=SystemColors.WindowText;
        }
    }
    public static Color Mix(Color a,Color b,float t)
    {
        t=Math.Clamp(t,0,1);
        return Color.FromArgb((int)MathF.Round(a.R*(1-t)+b.R*t),
            (int)MathF.Round(a.G*(1-t)+b.G*t),(int)MathF.Round(a.B*(1-t)+b.B*t));
    }
    private static double Luma(Color color)
    {
        static double C(byte b){double v=b/255d;return v<=.04045?v/12.92:Math.Pow((v+.055)/1.055,2.4);}
        return .2126*C(color.R)+.7152*C(color.G)+.0722*C(color.B);
    }
    private static double Contrast(Color a,Color b)=> (Math.Max(Luma(a),Luma(b))+.05)/(Math.Min(Luma(a),Luma(b))+.05);
    public static Color BackgroundOf(Control? parent,Color fallback)
    {
        for(var c=parent;c!=null;c=c.Parent)if(c.BackColor.A==255)return c.BackColor;
        return fallback;
    }
    public static GraphicsPath Rounded(RectangleF box,float radius)
    {
        var path=new GraphicsPath();float d=Math.Min(radius*2,Math.Min(box.Width,box.Height));
        if(d<1){path.AddRectangle(box);return path;}
        path.AddArc(box.X,box.Y,d,d,180,90);path.AddArc(box.Right-d,box.Y,d,d,270,90);
        path.AddArc(box.Right-d,box.Bottom-d,d,d,0,90);path.AddArc(box.X,box.Bottom-d,d,d,90,90);
        path.CloseFigure();return path;
    }
    [DllImport("dwmapi.dll")] private static extern int DwmSetWindowAttribute(nint hwnd,int attribute,ref int value,int size);
    public void ApplyFrame(Form form)
    {
        if(!form.IsHandleCreated || HighContrast)return;
        try { int dark=Light?0:1;_ = DwmSetWindowAttribute(form.Handle,20,ref dark,sizeof(int)); }
        catch(DllNotFoundException){} catch(EntryPointNotFoundException){}
    }
}

/// <summary>Native child controls keep their keyboard semantics. No screen blur or form-wide opacity.</summary>
// HF2: intentionally inheritable; AdaptiveStackPanel.cs defines StackCard : GlassCard.
internal class GlassCard : Panel
{
    public AgentPalette Theme { get; set; }
    public GlassCard(AgentPalette theme)
    {
        Theme=theme;DoubleBuffered=true;
        SetStyle(ControlStyles.AllPaintingInWmPaint|ControlStyles.OptimizedDoubleBuffer|ControlStyles.ResizeRedraw,true);
        BackColor=theme.Surface;
    }
    protected override void OnPaintBackground(PaintEventArgs e)
    {
        e.Graphics.Clear(AgentPalette.BackgroundOf(Parent,Theme.Background));
        if(Width<2 || Height<2)return;
        e.Graphics.SmoothingMode=SmoothingMode.AntiAlias;
        using var path=AgentPalette.Rounded(new RectangleF(.5f,.5f,Width-1,Height-1),18*DeviceDpi/96f);
        using var brush=new LinearGradientBrush(ClientRectangle,Theme.Surface,Theme.SurfaceEnd,90f);
        using var pen=new Pen(Theme.Border,Math.Max(1f,DeviceDpi/96f));
        e.Graphics.FillPath(brush,path);e.Graphics.DrawPath(pen,path);
    }
}

internal sealed class AgentButton : Button
{
    public AgentPalette Theme { get; set; }
    public bool Primary { get; set; }
    public bool Selected { get; set; }
    private bool _hover, _pressed;
    public AgentButton(AgentPalette theme)
    {
        Theme=theme;FlatStyle=FlatStyle.Flat;FlatAppearance.BorderSize=0;UseVisualStyleBackColor=false;
        BackColor=theme.Surface;ForeColor=theme.Text;Cursor=Cursors.Hand;
        DoubleBuffered=true;AutoSize=false;AccessibleRole=AccessibleRole.PushButton;
        SetStyle(ControlStyles.UserPaint|ControlStyles.OptimizedDoubleBuffer|ControlStyles.AllPaintingInWmPaint|ControlStyles.ResizeRedraw,true);
    }
    protected override void OnMouseEnter(EventArgs e){_hover=true;Invalidate();base.OnMouseEnter(e);}
    protected override void OnMouseLeave(EventArgs e){_hover=false;_pressed=false;Invalidate();base.OnMouseLeave(e);}
    protected override void OnMouseDown(MouseEventArgs e){_pressed=true;Invalidate();base.OnMouseDown(e);}
    protected override void OnMouseUp(MouseEventArgs e){_pressed=false;Invalidate();base.OnMouseUp(e);}
    protected override void OnGotFocus(EventArgs e){Invalidate();base.OnGotFocus(e);}
    protected override void OnLostFocus(EventArgs e){Invalidate();base.OnLostFocus(e);}
    protected override void OnPaint(PaintEventArgs e)
    {
        if(Width<2 || Height<2)return;
        e.Graphics.Clear(AgentPalette.BackgroundOf(Parent,Theme.Background));e.Graphics.SmoothingMode=SmoothingMode.AntiAlias;
        var baseColor=Primary?Theme.Accent:Selected?Theme.Selection:Theme.Surface;
        if(_hover || _pressed)baseColor=AgentPalette.Mix(baseColor,Primary?Theme.OnAccent:Theme.Accent,_pressed ? 0.17f : 0.08f);
        using var path=AgentPalette.Rounded(new RectangleF(.5f,.5f,Width-1,Height-1),12*DeviceDpi/96f);
        using var brush=new LinearGradientBrush(ClientRectangle,baseColor,AgentPalette.Mix(baseColor,Theme.Background,.035f),90f);
        using var pen=new Pen(Focused || Selected?Theme.Accent:Theme.Border,Math.Max(1f,DeviceDpi/96f));
        e.Graphics.FillPath(brush,path);e.Graphics.DrawPath(pen,path);
        var textColor=!Enabled?Theme.Muted:Primary?Theme.OnAccent:Theme.HighContrast && Selected?SystemColors.HighlightText:Theme.Text;
        var bounds=Rectangle.Inflate(ClientRectangle,-8*DeviceDpi/96,-3*DeviceDpi/96);
        TextRenderer.DrawText(e.Graphics,Text,Font,bounds,textColor,
            TextFormatFlags.HorizontalCenter|TextFormatFlags.VerticalCenter|TextFormatFlags.WordBreak|TextFormatFlags.NoPrefix);
        if(Focused && ShowFocusCues)ControlPaint.DrawFocusRectangle(e.Graphics,Rectangle.Inflate(ClientRectangle,-5,-5),textColor,baseColor);
    }
}

/// <summary>Updates retain selection and scroll; theme-drawn headers do not leave white strips in dark mode.</summary>
internal sealed class AgentListView : ListView
{
    public AgentPalette Theme { get; set; }
    public AgentListView(AgentPalette theme)
    {
        Theme=theme;DoubleBuffered=true;View=View.Details;FullRowSelect=true;HideSelection=false;MultiSelect=false;
        BorderStyle=BorderStyle.None;GridLines=false;OwnerDraw=true;HeaderStyle=ColumnHeaderStyle.Nonclickable;
        BackColor=theme.Surface;ForeColor=theme.Text;
    }
    protected override void OnDrawColumnHeader(DrawListViewColumnHeaderEventArgs e)
    {
        using var b=new SolidBrush(Theme.SurfaceEnd);e.Graphics.FillRectangle(b,e.Bounds);
        using var p=new Pen(Theme.Border);e.Graphics.DrawLine(p,e.Bounds.Left,e.Bounds.Bottom-1,e.Bounds.Right,e.Bounds.Bottom-1);
        TextRenderer.DrawText(e.Graphics,e.Header?.Text ?? "",Font,Rectangle.Inflate(e.Bounds,-6,0),Theme.Muted,
            TextFormatFlags.VerticalCenter|TextFormatFlags.EndEllipsis|TextFormatFlags.NoPrefix);
    }
    protected override void OnDrawItem(DrawListViewItemEventArgs e){if(View!=View.Details)e.DrawDefault=true;}
    protected override void OnDrawSubItem(DrawListViewSubItemEventArgs e)
    {
        bool selected=e.Item?.Selected==true;
        using var b=new SolidBrush(selected?Theme.Selection:((e.ItemIndex&1)==0?Theme.Surface:Theme.SurfaceEnd));
        e.Graphics.FillRectangle(b,e.Bounds);
        TextRenderer.DrawText(e.Graphics,e.SubItem?.Text ?? "",Font,Rectangle.Inflate(e.Bounds,-6,0),
            selected && Theme.HighContrast?SystemColors.HighlightText:Theme.Text,
            TextFormatFlags.VerticalCenter|TextFormatFlags.EndEllipsis|TextFormatFlags.NoPrefix);
        if(selected && Focused && e.ColumnIndex==0)ControlPaint.DrawFocusRectangle(e.Graphics,Rectangle.Inflate(e.Bounds,-2,-2));
    }
}
