using System.Diagnostics;
using System.Reflection;
using System.Text.Json;

namespace IronShield.Services;

public sealed class RemoteVersionInfo
{
    public string Version { get; set; } = "";
    public string DownloadUrl { get; set; } = "";
    public string Notes { get; set; } = "";
}

public sealed record UpdateCheckResult(
    bool Success,
    bool UpdateAvailable,
    string CurrentVersion,
    string LatestVersion,
    string DownloadUrl,
    string Notes,
    string Message
);

public static class AutoUpdater
{
    public const string VersionJsonUrl =
        "https://raw.githubusercontent.com/Ajajjsjss/iron-shield-blocker/main/version.json";

    private static readonly JsonSerializerOptions JsonOptions = new()
    {
        PropertyNameCaseInsensitive = true
    };

    private static readonly HttpClient Http = new()
    {
        Timeout = TimeSpan.FromMinutes(3)
    };

    static AutoUpdater()
    {
        Http.DefaultRequestHeaders.UserAgent.ParseAdd("IronShield-AutoUpdater/1.4");
    }

    public static string CurrentVersionString
    {
        get
        {
            var v = Assembly.GetExecutingAssembly().GetName().Version;
            if (v == null) return "1.4.0";
            return $"{v.Major}.{v.Minor}.{Math.Max(0, v.Build)}";
        }
    }

    public static bool IsNewerVersion(string currentVer, string remoteVer)
    {
        if (!System.Version.TryParse(NormalizeVersion(currentVer), out var cur)) return false;
        if (!System.Version.TryParse(NormalizeVersion(remoteVer), out var rem)) return false;
        return rem > cur;
    }

    private static string NormalizeVersion(string raw)
    {
        var cleaned = raw.Trim().TrimStart('v', 'V');
        var parts = cleaned.Split('.');
        return parts.Length switch
        {
            1 => $"{parts[0]}.0.0",
            2 => $"{parts[0]}.{parts[1]}.0",
            _ => string.Join('.', parts.Take(3))
        };
    }

    public static async Task<UpdateCheckResult> CheckForUpdateAsync(CancellationToken ct = default)
    {
        var current = CurrentVersionString;
        try
        {
            var url = $"{VersionJsonUrl}?t={DateTimeOffset.UtcNow.ToUnixTimeSeconds()}";
            var json = await Http.GetStringAsync(url, ct).ConfigureAwait(false);
            var remote = JsonSerializer.Deserialize<RemoteVersionInfo>(json, JsonOptions);
            if (remote == null || string.IsNullOrWhiteSpace(remote.Version) || string.IsNullOrWhiteSpace(remote.DownloadUrl))
            {
                return new UpdateCheckResult(false, false, current, current, "", "", "Ungültige Update-Informationen erhalten.");
            }

            var hasUpdate = IsNewerVersion(current, remote.Version);
            var msg = hasUpdate
                ? $"Neues Update verfügbar: v{remote.Version} (aktuell: v{current})"
                : $"Du hast bereits die neueste Version (v{current}).";

            return new UpdateCheckResult(true, hasUpdate, current, remote.Version, remote.DownloadUrl, remote.Notes, msg);
        }
        catch (Exception ex)
        {
            return new UpdateCheckResult(false, false, current, current, "", "", $"Update-Prüfung fehlgeschlagen: {ex.Message}");
        }
    }

    public static async Task<string> DownloadUpdateAsync(string downloadUrl, IProgress<int>? progress = null, CancellationToken ct = default)
    {
        var tempDir = Path.Combine(Path.GetTempPath(), "IronShieldUpdate");
        Directory.CreateDirectory(tempDir);
        var tempExe = Path.Combine(tempDir, $"IronShield_update_{DateTimeOffset.UtcNow.ToUnixTimeSeconds()}.exe");

        using var response = await Http.GetAsync(downloadUrl, HttpCompletionOption.ResponseHeadersRead, ct).ConfigureAwait(false);
        response.EnsureSuccessStatusCode();

        var totalBytes = response.Content.Headers.ContentLength ?? -1L;
        await using var netStream = await response.Content.ReadAsStreamAsync(ct).ConfigureAwait(false);
        await using var fileStream = new FileStream(tempExe, FileMode.Create, FileAccess.Write, FileShare.None, 81920, true);

        var buffer = new byte[81920];
        long totalRead = 0;
        int read;
        int lastReported = -1;

        while ((read = await netStream.ReadAsync(buffer, ct).ConfigureAwait(false)) > 0)
        {
            await fileStream.WriteAsync(buffer.AsMemory(0, read), ct).ConfigureAwait(false);
            totalRead += read;
            if (totalBytes > 0)
            {
                var pct = (int)Math.Clamp((totalRead * 100L) / totalBytes, 0, 100);
                if (pct != lastReported)
                {
                    lastReported = pct;
                    progress?.Report(pct);
                }
            }
        }

        await fileStream.FlushAsync(ct).ConfigureAwait(false);
        fileStream.Close();

        if (!ValidatePeExecutable(tempExe))
        {
            try { File.Delete(tempExe); } catch { }
            throw new InvalidDataException("Die heruntergeladene Datei ist keine gültige IronShield.exe.");
        }

        return tempExe;
    }

    public static bool ValidatePeExecutable(string filePath)
    {
        var fi = new FileInfo(filePath);
        if (!fi.Exists || fi.Length < 10_000_000) return false; // Self-contained exe is ~69 MB
        using var fs = File.OpenRead(filePath);
        return fs.ReadByte() == 'M' && fs.ReadByte() == 'Z';
    }

    /// <summary>
    /// Launches the newly downloaded binary in --apply-update mode so it can cleanly
    /// replace C:\ProgramData\IronShield\IronShield.exe WITHOUT touching config.json
    /// or weakening tamper protection.
    /// </summary>
    public static void LaunchUpdateSwap(string downloadedExePath, bool restartMinimized)
    {
        var targetExe = AutostartAndWatchdog.InstalledExePath;
        var currentPid = Environment.ProcessId;
        var flag = restartMinimized ? "--minimized" : "--normal";

        Process.Start(new ProcessStartInfo
        {
            FileName = downloadedExePath,
            Arguments = $"--apply-update {currentPid} \"{downloadedExePath}\" \"{targetExe}\" {flag}",
            UseShellExecute = true,
            WorkingDirectory = Path.GetDirectoryName(downloadedExePath) ?? Path.GetTempPath()
        });
    }

    /// <summary>
    /// Executed by the newly downloaded EXE: stops old IronShield & watchdog processes,
    /// swaps C:\ProgramData\IronShield\IronShield.exe in place, preserves config.json,
    /// updates autostart task, and relaunches Iron Shield.
    /// </summary>
    public static void ApplyUpdateAndRelaunch(int oldPid, string sourceExe, string targetExe, bool startMinimized)
    {
        try
        {
            var myPid = Environment.ProcessId;
            for (int round = 0; round < 6; round++)
            {
                var others = Process.GetProcessesByName("IronShield")
                    .Where(p => p.Id != myPid)
                    .ToList();
                if (others.Count == 0) break;

                foreach (var proc in others)
                {
                    try
                    {
                        proc.Kill(entireProcessTree: true);
                        proc.WaitForExit(2000);
                    }
                    catch { }
                    finally { proc.Dispose(); }
                }
                Thread.Sleep(350);
            }

            if (oldPid != myPid)
            {
                try
                {
                    using var old = Process.GetProcessById(oldPid);
                    old.WaitForExit(2000);
                }
                catch { }
            }

            var targetDir = Path.GetDirectoryName(targetExe) ?? Environment.CurrentDirectory;
            if (!string.IsNullOrEmpty(targetDir))
                Directory.CreateDirectory(targetDir);

            bool copied = false;
            for (int attempt = 0; attempt < 20; attempt++)
            {
                try
                {
                    File.Copy(sourceExe, targetExe, overwrite: true);
                    copied = true;
                    break;
                }
                catch
                {
                    Thread.Sleep(500);
                }
            }

            if (!copied) return;

            // Allow Windows to fully release Global\IronShieldWindowsSingleInstance mutex
            Thread.Sleep(600);

            var launchArgs = startMinimized ? "--minimized" : "";
            var psi = new ProcessStartInfo
            {
                FileName = targetExe,
                Arguments = launchArgs,
                WorkingDirectory = targetDir,
                UseShellExecute = true
            };
            Process.Start(psi);
        }
        catch
        {
            // Ignore
        }
    }
}
