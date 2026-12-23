using System.Diagnostics;
using System.Drawing;
using System.Text.Json;
using System.Windows.Forms;

namespace IronShieldSetup;

internal sealed class RemoteVersionInfo
{
    public string Version { get; set; } = "";
    public string DownloadUrl { get; set; } = "";
    public string Notes { get; set; } = "";
}

internal static class Program
{
    [STAThread]
    private static void Main()
    {
        ApplicationConfiguration.Initialize();
        Application.Run(new SetupForm());
    }
}

internal sealed class SetupForm : Form
{
    private const string VersionJsonUrl =
        "https://raw.githubusercontent.com/Ajajjsjss/iron-shield-blocker/main/version.json";
    private const string FallbackDownloadUrl =
        "https://github.com/Ajajjsjss/iron-shield-blocker/raw/main/downloads/IronShield.exe";
    private const string TaskName = "IronShieldAutostart";

    private static string InstallDir =>
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.CommonApplicationData), "IronShield");
    private static string TargetExe => Path.Combine(InstallDir, "IronShield.exe");

    private static readonly Color Bg = Color.FromArgb(9, 12, 18);
    private static readonly Color Surface = Color.FromArgb(17, 23, 34);
    private static readonly Color Crimson = Color.FromArgb(225, 29, 72);
    private static readonly Color Emerald = Color.FromArgb(16, 185, 129);
    private static readonly Color TextPrimary = Color.FromArgb(248, 250, 252);
    private static readonly Color TextSecondary = Color.FromArgb(148, 163, 184);

    private readonly Label _titleLbl;
    private readonly Label _descLbl;
    private readonly Label _statusLbl;
    private readonly ProgressBar _progressBar;
    private readonly Button _actionBtn;
    private readonly bool _isUpgrade;

    public SetupForm()
    {
        _isUpgrade = File.Exists(TargetExe);

        Text = "Iron Shield – Installer & Updater";
        Size = new Size(540, 380);
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false;
        MinimizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        BackColor = Bg;
        ForeColor = TextPrimary;
        Font = new Font("Segoe UI", 10F);

        var card = new Panel
        {
            BackColor = Surface,
            Location = new Point(22, 22),
            Size = new Size(480, 298)
        };

        var badge = new Label
        {
            Text = _isUpgrade ? "UPDATE-MODUS ERKANNT" : "IRON SHIELD SETUP",
            ForeColor = _isUpgrade ? Emerald : Crimson,
            Font = new Font("Segoe UI", 9.5F, FontStyle.Bold),
            Location = new Point(24, 20),
            Size = new Size(432, 22)
        };

        _titleLbl = new Label
        {
            Text = _isUpgrade ? "Iron Shield aktualisieren" : "Iron Shield installieren",
            ForeColor = TextPrimary,
            Font = new Font("Segoe UI", 20F, FontStyle.Bold),
            Location = new Point(24, 46),
            Size = new Size(432, 38)
        };

        _descLbl = new Label
        {
            Text = _isUpgrade
                ? "Lädt die neueste Version direkt herunter und tauscht sie sicher aus.\nDeine Sperren, Apps, Hardcore-Timer & Einstellungen bleiben 100 % erhalten."
                : "Installiert Iron Shield dauerhaft mit Autostart, Auto-Updates, Cloudflare\nFamily DNS (IPv4 + IPv6), SafeSearch und Manipulationsschutz.",
            ForeColor = TextSecondary,
            Font = new Font("Segoe UI", 9.5F),
            Location = new Point(24, 92),
            Size = new Size(432, 54)
        };

        _statusLbl = new Label
        {
            Text = "Bereit – klicke unten, um die neueste Version zu installieren.",
            ForeColor = TextPrimary,
            Font = new Font("Segoe UI", 9.5F, FontStyle.Bold),
            Location = new Point(24, 158),
            Size = new Size(432, 26)
        };

        _progressBar = new ProgressBar
        {
            Location = new Point(24, 190),
            Size = new Size(432, 24),
            Minimum = 0,
            Maximum = 100,
            Value = 0
        };

        _actionBtn = new Button
        {
            Text = _isUpgrade ? "Jetzt aktualisieren & starten" : "Jetzt installieren & starten",
            BackColor = _isUpgrade ? Emerald : Crimson,
            ForeColor = _isUpgrade ? Color.Black : Color.White,
            FlatStyle = FlatStyle.Flat,
            Font = new Font("Segoe UI", 12F, FontStyle.Bold),
            Location = new Point(24, 232),
            Size = new Size(432, 46),
            Cursor = Cursors.Hand
        };
        _actionBtn.FlatAppearance.BorderSize = 0;
        _actionBtn.Click += async (_, _) => await RunInstallOrUpdateAsync();

        card.Controls.AddRange([badge, _titleLbl, _descLbl, _statusLbl, _progressBar, _actionBtn]);
        Controls.Add(card);
    }

    private async Task RunInstallOrUpdateAsync()
    {
        _actionBtn.Enabled = false;
        try
        {
            using var http = new HttpClient { Timeout = TimeSpan.FromMinutes(4) };
            http.DefaultRequestHeaders.UserAgent.ParseAdd("IronShield-Setup/1.4");

            _statusLbl.Text = "Prüfe neueste Version auf GitHub...";
            string downloadUrl = FallbackDownloadUrl;
            string versionLabel = "latest";

            try
            {
                var json = await http.GetStringAsync($"{VersionJsonUrl}?t={DateTimeOffset.UtcNow.ToUnixTimeSeconds()}");
                var info = JsonSerializer.Deserialize<RemoteVersionInfo>(json, new JsonSerializerOptions { PropertyNameCaseInsensitive = true });
                if (info != null && !string.IsNullOrWhiteSpace(info.DownloadUrl))
                {
                    downloadUrl = info.DownloadUrl;
                    versionLabel = $"v{info.Version}";
                }
            }
            catch
            {
                // Fallback to direct raw URL
            }

            _statusLbl.Text = $"Lade Iron Shield ({versionLabel}) herunter... 0%";
            var tempDir = Path.Combine(Path.GetTempPath(), "IronShieldSetup");
            Directory.CreateDirectory(tempDir);
            var tempExe = Path.Combine(tempDir, $"IronShield_{DateTimeOffset.UtcNow.ToUnixTimeSeconds()}.exe");

            using (var resp = await http.GetAsync(downloadUrl, HttpCompletionOption.ResponseHeadersRead))
            {
                resp.EnsureSuccessStatusCode();
                var total = resp.Content.Headers.ContentLength ?? -1L;
                await using var net = await resp.Content.ReadAsStreamAsync();
                await using var fs = new FileStream(tempExe, FileMode.Create, FileAccess.Write, FileShare.None, 81920, true);
                var buf = new byte[81920];
                long readTotal = 0;
                int n;
                int lastPct = -1;
                while ((n = await net.ReadAsync(buf)) > 0)
                {
                    await fs.WriteAsync(buf.AsMemory(0, n));
                    readTotal += n;
                    if (total > 0)
                    {
                        var pct = (int)Math.Clamp((readTotal * 100L) / total, 0, 100);
                        if (pct != lastPct)
                        {
                            lastPct = pct;
                            _progressBar.Value = pct;
                            _statusLbl.Text = $"Lade Iron Shield ({versionLabel}) herunter... {pct}%";
                        }
                    }
                }
            }

            // Verify PE executable header
            var fi = new FileInfo(tempExe);
            if (!fi.Exists || fi.Length < 10_000_000)
                throw new InvalidDataException("Download unvollständig oder beschädigt.");

            using (var check = File.OpenRead(tempExe))
            {
                if (check.ReadByte() != 'M' || check.ReadByte() != 'Z')
                    throw new InvalidDataException("Ungültige EXE-Datei.");
            }

            _statusLbl.Text = "Stoppe alte Instanz (falls aktiv) & installiere...";
            _progressBar.Value = 100;

            await Task.Run(() =>
            {
                // Stop running IronShield / watchdog instances ONLY for swapping binary
                // (config.json in C:\ProgramData\IronShield is NEVER deleted or reset!)
                foreach (var p in Process.GetProcessesByName("IronShield"))
                {
                    try
                    {
                        p.Kill(entireProcessTree: true);
                        p.WaitForExit(3000);
                    }
                    catch { }
                    finally { p.Dispose(); }
                }

                Directory.CreateDirectory(InstallDir);

                for (int i = 0; i < 15; i++)
                {
                    try
                    {
                        File.Copy(tempExe, TargetExe, overwrite: true);
                        break;
                    }
                    catch
                    {
                        Thread.Sleep(400);
                    }
                }

                try { File.Delete(tempExe); } catch { }

                // Register persistent high-privilege logon Scheduled Task
                RunHidden("schtasks", $"/Create /TN \"{TaskName}\" /TR \"\\\"{TargetExe}\\\" --minimized\" /SC ONLOGON /RL HIGHEST /F");

                // Create Desktop shortcut (no Uninstaller entry is registered in Windows Apps & Features!)
                CreateDesktopShortcut();

                // Launch Iron Shield immediately
                Process.Start(new ProcessStartInfo
                {
                    FileName = TargetExe,
                    UseShellExecute = true
                });
            });

            _statusLbl.Text = $"Fertig! Iron Shield ({versionLabel}) läuft jetzt.";
            _statusLbl.ForeColor = Emerald;
            MessageBox.Show(this,
                $"Iron Shield ({versionLabel}) wurde erfolgreich installiert/aktualisiert und gestartet!\n\n" +
                "• Automatische Updates sind ab jetzt eingebaut.\n" +
                "• Alle Einstellungen, Sperren und der Schutz bleiben aktiv.\n" +
                "• Es gibt keinen Deinstallations-Eintrag in Windows.",
                "Iron Shield Setup",
                MessageBoxButtons.OK,
                MessageBoxIcon.Information);
            Close();
        }
        catch (Exception ex)
        {
            _statusLbl.Text = "Fehler: " + ex.Message;
            _statusLbl.ForeColor = Crimson;
            _actionBtn.Enabled = true;
        }
    }

    private static void CreateDesktopShortcut()
    {
        try
        {
            var desktop = Environment.GetFolderPath(Environment.SpecialFolder.CommonDesktopDirectory);
            var lnkPath = Path.Combine(desktop, "Iron Shield.lnk");
            var ps = $"$s=(New-Object -COM WScript.Shell).CreateShortcut('{lnkPath.Replace("'", "''")}');" +
                     $"$s.TargetPath='{TargetExe.Replace("'", "''")}';" +
                     $"$s.WorkingDirectory='{InstallDir.Replace("'", "''")}';" +
                     $"$s.Description='Iron Shield 18+ Blocker';" +
                     $"$s.Save();";
            RunHidden("powershell", $"-NoProfile -ExecutionPolicy Bypass -Command \"{ps}\"");
        }
        catch { }
    }

    private static void RunHidden(string exe, string args)
    {
        try
        {
            using var p = Process.Start(new ProcessStartInfo
            {
                FileName = exe,
                Arguments = args,
                CreateNoWindow = true,
                UseShellExecute = false,
                WindowStyle = ProcessWindowStyle.Hidden
            });
            p?.WaitForExit(5000);
        }
        catch { }
    }
}
