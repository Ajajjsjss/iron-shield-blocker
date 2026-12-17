using System.Drawing;
using System.Drawing.Drawing2D;
using System.Windows.Forms;
using IronShield.Core;

namespace IronShield.UI;

public sealed class HoldToUnlockForm : Form
{
    private readonly HoldTimerController _controller;
    private readonly System.Windows.Forms.Timer _tickTimer;
    private readonly Label _timerLabel;
    private readonly Label _statusLabel;
    private readonly Label _promptLabel;
    private readonly Label _resetBanner;
    private readonly Panel _holdCircle;

    public bool UnlockSucceeded { get; private set; }

    public HoldToUnlockForm(int requiredDurationSeconds, string actionDescription)
    {
        _controller = new HoldTimerController(requiredDurationSeconds);

        Text = "Iron Shield – Entsperren";
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false;
        MinimizeBox = false;
        StartPosition = FormStartPosition.CenterParent;
        Size = new Size(520, 620);
        BackColor = ShieldPalette.Background;
        TopMost = true;

        var headerLbl = new Label
        {
            Text = "SCHUTZ ENTSPERREN",
            ForeColor = ShieldPalette.Crimson,
            Font = new Font("Segoe UI", 10F, FontStyle.Bold),
            Location = new Point(24, 18),
            Size = new Size(450, 22)
        };

        var actionLbl = new Label
        {
            Text = actionDescription,
            ForeColor = ShieldPalette.TextPrimary,
            Font = new Font("Segoe UI", 14F, FontStyle.Bold),
            Location = new Point(24, 42),
            Size = new Size(450, 30)
        };

        _timerLabel = new Label
        {
            Text = _controller.FormattedRemaining(),
            ForeColor = ShieldPalette.TextPrimary,
            Font = new Font("Consolas", 38F, FontStyle.Bold),
            Location = new Point(24, 86),
            Size = new Size(456, 62),
            TextAlign = ContentAlignment.MiddleCenter
        };

        _statusLabel = new Label
        {
            Text = $"Mindest-Haltezeit: {requiredDurationSeconds / 60} Minuten am Stück",
            ForeColor = ShieldPalette.TextSecondary,
            Font = new Font("Segoe UI", 10F, FontStyle.Bold),
            Location = new Point(24, 150),
            Size = new Size(456, 24),
            TextAlign = ContentAlignment.MiddleCenter
        };

        _holdCircle = new DoubleBufferedPanel
        {
            Size = new Size(220, 220),
            Location = new Point(142, 188),
            BackColor = ShieldPalette.Background,
            Cursor = Cursors.Hand
        };
        _holdCircle.Paint += PaintHoldCircle;

        _holdCircle.MouseDown += (_, e) =>
        {
            if (e.Button != MouseButtons.Left) return;
            if (!IsInsideCircle(e.Location)) return;
            _controller.OnPressStart(Environment.TickCount64);
            _resetBanner.Visible = false;
            UpdateLabels();
            _holdCircle.Invalidate();
        };

        _holdCircle.MouseMove += (_, e) =>
        {
            if (_controller.IsHolding && !IsInsideCircle(e.Location))
            {
                CancelHold("Mauszeiger hat den Kreis verlassen – Timer sofort auf 00:00 zurückgesetzt!");
            }
        };

        _holdCircle.MouseUp += (_, _) =>
        {
            if (_controller.IsHolding && !_controller.IsCompleted)
            {
                CancelHold("Maustaste zu früh losgelassen – Timer sofort auf 00:00 zurückgesetzt!");
            }
        };

        _holdCircle.MouseLeave += (_, _) =>
        {
            if (_controller.IsHolding && !_controller.IsCompleted)
            {
                CancelHold("Kreis verlassen – Timer sofort auf 00:00 zurückgesetzt!");
            }
        };

        _promptLabel = new Label
        {
            Text = _controller.MotivationalPrompt(),
            ForeColor = ShieldPalette.TextSecondary,
            Font = new Font("Segoe UI", 10F, FontStyle.Regular),
            BackColor = ShieldPalette.Surface,
            Location = new Point(28, 424),
            Size = new Size(448, 66),
            Padding = new Padding(10),
            TextAlign = ContentAlignment.MiddleCenter
        };

        _resetBanner = new Label
        {
            Text = "",
            ForeColor = Color.White,
            BackColor = ShieldPalette.CrimsonDark,
            Font = new Font("Segoe UI", 9.5F, FontStyle.Bold),
            Location = new Point(28, 500),
            Size = new Size(448, 40),
            TextAlign = ContentAlignment.MiddleCenter,
            Visible = false
        };

        var hintLbl = new Label
        {
            Text = "Nach erfolgreichem Halten hast du 3 Minuten Zeit für Änderungen.",
            ForeColor = ShieldPalette.TextMuted,
            Font = new Font("Segoe UI", 8.5F, FontStyle.Regular),
            Location = new Point(24, 548),
            Size = new Size(456, 22),
            TextAlign = ContentAlignment.MiddleCenter
        };

        Controls.AddRange([headerLbl, actionLbl, _timerLabel, _statusLabel, _holdCircle, _promptLabel, _resetBanner, hintLbl]);

        // Reset immediately if window loses focus (Alt+Tab, Win+D, etc.)
        Deactivate += (_, _) =>
        {
            if (_controller.IsHolding && !_controller.IsCompleted)
            {
                CancelHold("Fensterfokus verloren – Timer sofort auf 00:00 zurückgesetzt!");
            }
        };

        _tickTimer = new System.Windows.Forms.Timer { Interval = 50 };
        _tickTimer.Tick += (_, _) =>
        {
            if (!_controller.IsHolding || _controller.IsCompleted) return;
            var done = _controller.OnTick(Environment.TickCount64);
            UpdateLabels();
            _holdCircle.Invalidate();

            if (done)
            {
                _tickTimer.Stop();
                UnlockSucceeded = true;
                DialogResult = DialogResult.OK;
                Close();
            }
        };
        _tickTimer.Start();

        FormClosed += (_, _) => _tickTimer.Dispose();
    }

    private bool IsInsideCircle(Point p)
    {
        var cx = _holdCircle.Width / 2f;
        var cy = _holdCircle.Height / 2f;
        var dx = p.X - cx;
        var dy = p.Y - cy;
        var radius = Math.Min(cx, cy) - 4f;
        return (dx * dx + dy * dy) <= radius * radius;
    }

    private void CancelHold(string reason)
    {
        _controller.OnCancel(reason);
        _resetBanner.Text = $"{reason} (Versuch #{_controller.ResetCount})";
        _resetBanner.Visible = true;
        UpdateLabels();
        _holdCircle.Invalidate();
    }

    private void UpdateLabels()
    {
        _timerLabel.Text = _controller.FormattedRemaining();
        _timerLabel.ForeColor = _controller.IsHolding ? ShieldPalette.Crimson : ShieldPalette.TextPrimary;
        _statusLabel.Text = _controller.IsHolding
            ? $"NICHT LOSLASSEN • {(int)(_controller.Progress * 100)}%"
            : $"Mindest-Haltezeit: {_controller.RequiredDurationMs / 60_000} Minuten am Stück";
        _statusLabel.ForeColor = _controller.IsHolding ? ShieldPalette.Amber : ShieldPalette.TextSecondary;
        _promptLabel.Text = _controller.MotivationalPrompt();
    }

    private void PaintHoldCircle(object? sender, PaintEventArgs e)
    {
        var g = e.Graphics;
        g.SmoothingMode = SmoothingMode.AntiAlias;

        const int stroke = 12;
        var rect = new Rectangle(stroke, stroke, _holdCircle.Width - stroke * 2, _holdCircle.Height - stroke * 2);

        using var trackPen = new Pen(ShieldPalette.SurfaceElevated, stroke) { StartCap = LineCap.Round, EndCap = LineCap.Round };
        g.DrawArc(trackPen, rect, 0, 360);

        var arcColor = _controller.Progress > 0.85f ? ShieldPalette.Emerald : ShieldPalette.Crimson;
        using var progressPen = new Pen(arcColor, stroke) { StartCap = LineCap.Round, EndCap = LineCap.Round };
        if (_controller.Progress > 0f)
        {
            g.DrawArc(progressPen, rect, -90f, 360f * _controller.Progress);
        }

        var innerRect = new Rectangle(24, 24, _holdCircle.Width - 48, _holdCircle.Height - 48);
        using var innerBrush = new SolidBrush(_controller.IsHolding ? Color.FromArgb(65, 225, 29, 72) : ShieldPalette.Surface);
        g.FillEllipse(innerBrush, innerRect);

        using var borderPen = new Pen(_controller.IsHolding ? ShieldPalette.Crimson : ShieldPalette.Border, 2);
        g.DrawEllipse(borderPen, innerRect);

        var btnText = _controller.IsHolding ? "WEITER\nHALTEN" : "GEDRÜCKT\nHALTEN";
        using var font = new Font("Segoe UI", 13F, FontStyle.Bold);
        using var textBrush = new SolidBrush(ShieldPalette.TextPrimary);
        using var sf = new StringFormat { Alignment = StringAlignment.Center, LineAlignment = StringAlignment.Center };
        g.DrawString(btnText, font, textBrush, innerRect, sf);
    }

    private sealed class DoubleBufferedPanel : Panel
    {
        public DoubleBufferedPanel() => DoubleBuffered = true;
    }
}
