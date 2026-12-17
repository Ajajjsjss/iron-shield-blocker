using System.Drawing;

namespace IronShield.UI;

public static class ShieldPalette
{
    public static readonly Color Background = Color.FromArgb(9, 12, 18);
    public static readonly Color Surface = Color.FromArgb(17, 23, 34);
    public static readonly Color SurfaceElevated = Color.FromArgb(26, 35, 51);
    public static readonly Color Border = Color.FromArgb(37, 50, 72);
    public static readonly Color Crimson = Color.FromArgb(225, 29, 72);
    public static readonly Color CrimsonDark = Color.FromArgb(136, 19, 55);
    public static readonly Color Emerald = Color.FromArgb(16, 185, 129);
    public static readonly Color Amber = Color.FromArgb(245, 158, 11);
    public static readonly Color TextPrimary = Color.FromArgb(248, 250, 252);
    public static readonly Color TextSecondary = Color.FromArgb(148, 163, 184);
    public static readonly Color TextMuted = Color.FromArgb(100, 116, 139);

    public static string FormatDurationHuman(long ms)
    {
        if (ms <= 0) return "00:00";
        var totalSeconds = (ms + 999) / 1000;
        var days = totalSeconds / 86_400;
        var hours = (totalSeconds % 86_400) / 3_600;
        var minutes = (totalSeconds % 3_600) / 60;
        var seconds = totalSeconds % 60;
        if (days > 0) return $"{days}T {hours}Std {minutes}Min";
        if (hours > 0) return $"{hours}:{minutes:00}:{seconds:00}";
        return $"{minutes:00}:{seconds:00}";
    }
}
