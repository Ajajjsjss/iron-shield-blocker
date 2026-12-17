using System.Drawing;
using System.Windows.Forms;
using IronShield.Services;

namespace IronShield.UI;

public sealed class BlockedOverlayForm : Form
{
    public BlockedOverlayForm(BlockEvent evt)
    {
        Text = "Iron Shield – Blockiert";
        FormBorderStyle = FormBorderStyle.None;
        WindowState = FormWindowState.Maximized;
        TopMost = true;
        ShowInTaskbar = false;
        BackColor = ShieldPalette.Background;
        StartPosition = FormStartPosition.CenterScreen;

        var container = new Panel
        {
            Size = new Size(560, 400),
            BackColor = ShieldPalette.Surface
        };
        container.Paint += (_, e) =>
        {
            using var pen = new Pen(ShieldPalette.Crimson, 2);
            e.Graphics.DrawRectangle(pen, 1, 1, container.Width - 2, container.Height - 2);
        };

        var badge = new Label
        {
            Text = "ZUGRIFF BLOCKIERT",
            ForeColor = ShieldPalette.Crimson,
            Font = new Font("Segoe UI", 11F, FontStyle.Bold),
            AutoSize = false,
            Size = new Size(520, 28),
            Location = new Point(20, 28),
            TextAlign = ContentAlignment.MiddleCenter
        };

        var titleLbl = new Label
        {
            Text = evt.Title,
            ForeColor = ShieldPalette.TextPrimary,
            Font = new Font("Segoe UI", 24F, FontStyle.Bold),
            AutoSize = false,
            Size = new Size(520, 48),
            Location = new Point(20, 64),
            TextAlign = ContentAlignment.MiddleCenter
        };

        var subLbl = new Label
        {
            Text = evt.Subtitle,
            ForeColor = ShieldPalette.Crimson,
            Font = new Font("Segoe UI", 13F, FontStyle.Bold),
            AutoSize = false,
            Size = new Size(520, 36),
            Location = new Point(20, 120),
            TextAlign = ContentAlignment.MiddleCenter
        };

        var detailLbl = new Label
        {
            Text = $"{evt.Detail}\n\nErinnere dich daran, warum du Iron Shield aktiviert hast.\nJeder abgewehrte Impuls macht dich stärker.",
            ForeColor = ShieldPalette.TextSecondary,
            Font = new Font("Segoe UI", 11F, FontStyle.Regular),
            AutoSize = false,
            Size = new Size(500, 110),
            Location = new Point(30, 170),
            TextAlign = ContentAlignment.MiddleCenter
        };

        var closeBtn = new Button
        {
            Text = "Verstanden – Schließen",
            BackColor = ShieldPalette.Crimson,
            ForeColor = Color.White,
            FlatStyle = FlatStyle.Flat,
            Font = new Font("Segoe UI", 12F, FontStyle.Bold),
            Size = new Size(280, 48),
            Location = new Point(140, 310),
            Cursor = Cursors.Hand
        };
        closeBtn.FlatAppearance.BorderSize = 0;
        closeBtn.Click += (_, _) => Close();

        container.Controls.AddRange([badge, titleLbl, subLbl, detailLbl, closeBtn]);
        Controls.Add(container);

        Resize += (_, _) =>
        {
            container.Location = new Point(
                (ClientSize.Width - container.Width) / 2,
                (ClientSize.Height - container.Height) / 2
            );
        };
        KeyPreview = true;
        KeyDown += (_, e) =>
        {
            if (e.KeyCode == Keys.Escape || e.KeyCode == Keys.Enter) Close();
        };
    }
}
