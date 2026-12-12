using System.Drawing;
using System.Windows.Forms;

namespace TaskbarTouch.Agent;

/// <summary>Width-constrained vertical layout. No AutoSize width feedback between a card and a FlowLayoutPanel.</summary>
internal sealed class AdaptiveStackPanel : Panel
{
    private bool _arranging;
    public AdaptiveStackPanel()
    {
        DoubleBuffered = true;
        AutoSize = false;
        SetStyle(ControlStyles.SupportsTransparentBackColor | ControlStyles.ResizeRedraw, true);
    }
    private int ContentWidth(int proposed) => Math.Max(1, proposed - Padding.Horizontal
        - (AutoScroll ? SystemInformation.VerticalScrollBarWidth : 0));
    private static int HeightFor(Control child, int width)
    {
        width = Math.Max(1, width);
        if (child is Label label)
        {
            return Math.Max(label.MinimumSize.Height, TextRenderer.MeasureText(
                string.IsNullOrEmpty(label.Text) ? " " : label.Text, label.Font,
                new Size(Math.Max(1, width - label.Padding.Horizontal), int.MaxValue),
                TextFormatFlags.WordBreak | TextFormatFlags.TextBoxControl | TextFormatFlags.NoPrefix).Height + label.Padding.Vertical + 2);
        }
        if (child is CheckBox check)
        {
            int glyph = (int)Math.Ceiling(28 * child.DeviceDpi / 96f);
            return Math.Max(glyph, TextRenderer.MeasureText(check.Text, check.Font,
                new Size(Math.Max(1, width - glyph), int.MaxValue), TextFormatFlags.WordBreak | TextFormatFlags.NoPrefix).Height + 6);
        }
        if (child is TextBox box && !box.Multiline) return box.PreferredHeight;
        if (child is StackCard || child is AdaptiveStackPanel || child is FlowLayoutPanel)
            return child.GetPreferredSize(new Size(width, 0)).Height;
        if (child is AgentButton button)
        {
            var text = TextRenderer.MeasureText(button.Text, button.Font,
                new Size(Math.Max(1, width - 24), int.MaxValue), TextFormatFlags.WordBreak | TextFormatFlags.NoPrefix);
            return Math.Max(button.MinimumSize.Height, text.Height + (int)Math.Ceiling(16 * child.DeviceDpi / 96f));
        }
        return Math.Max(child.MinimumSize.Height, child.Height);
    }
    public override Size GetPreferredSize(Size proposedSize)
    {
        int outer = proposedSize.Width > 0 ? proposedSize.Width : Math.Max(1, Width);
        int width = ContentWidth(outer), total = Padding.Vertical;
        foreach (Control child in Controls)
            total += child.Margin.Vertical + HeightFor(child, width - child.Margin.Horizontal);
        return new Size(outer, total);
    }
    protected override void OnLayout(LayoutEventArgs e)
    {
        base.OnLayout(e);
        if (_arranging || ClientSize.Width <= 0) return;
        _arranging = true;
        try
        {
            int width = ContentWidth(ClientSize.Width), y = Padding.Top;
            var scroll = AutoScrollPosition;
            foreach (Control child in Controls)
            {
                int available = Math.Max(1, width - child.Margin.Horizontal);
                int h = HeightFor(child, available);
                y += child.Margin.Top;
                if (child is Label || child is CheckBox || child is FlowLayoutPanel) child.AutoSize = false;
                child.SetBounds(Padding.Left + child.Margin.Left + scroll.X, y + scroll.Y, available, h);
                y += h + child.Margin.Bottom;
            }
            if (AutoScroll) AutoScrollMinSize = new Size(0, y + Padding.Bottom);
        }
        finally { _arranging = false; }
    }
}

/// <summary>Rounded card: its measured width never shrinks to an unconstrained child's preferred width.</summary>
internal sealed class StackCard : GlassCard
{
    public AdaptiveStackPanel Content { get; } = new() { BackColor = Color.Transparent, Tag = "design-card-content" };
    public StackCard(AgentPalette theme) : base(theme)
    {
        AutoSize = false;
        Controls.Add(Content);
    }
    public override Size GetPreferredSize(Size proposedSize)
    {
        int width = proposedSize.Width > 0 ? proposedSize.Width : Math.Max(1, Width);
        if (Content is null) return new Size(width, MinimumSize.Height);
        var size = Content.GetPreferredSize(new Size(Math.Max(1, width - Padding.Horizontal), 0));
        return new Size(width, Math.Max(MinimumSize.Height, size.Height + Padding.Vertical));
    }
    protected override void OnLayout(LayoutEventArgs e)
    {
        base.OnLayout(e);
        if (Content is null) return;
        Content.SetBounds(Padding.Left, Padding.Top, Math.Max(1, ClientSize.Width - Padding.Horizontal),
            Math.Max(1, ClientSize.Height - Padding.Vertical));
    }
}
