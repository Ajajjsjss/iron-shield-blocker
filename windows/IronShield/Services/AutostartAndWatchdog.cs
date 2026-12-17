using System.Diagnostics;
using IronShield.Core;

namespace IronShield.Services;

public static class AutostartAndWatchdog
{
    private const string TaskName = "IronShieldAutostart";

    public static string InstalledExePath =>
        Path.Combine(ShieldStateManager.DefaultConfigDirectory, "IronShield.exe");

    public static bool IsInstalledInProgramData()
    {
        var current = Environment.ProcessPath;
        if (string.IsNullOrEmpty(current)) return false;
        return string.Equals(
            Path.GetFullPath(current),
            Path.GetFullPath(InstalledExePath),
            StringComparison.OrdinalIgnoreCase
        );
    }

    public static void EnsureInstalledAndAutostart()
    {
        try
        {
            Directory.CreateDirectory(ShieldStateManager.DefaultConfigDirectory);
            var currentExe = Environment.ProcessPath;
            if (!string.IsNullOrEmpty(currentExe) &&
                !string.Equals(Path.GetFullPath(currentExe), Path.GetFullPath(InstalledExePath), StringComparison.OrdinalIgnoreCase))
            {
                File.Copy(currentExe, InstalledExePath, overwrite: true);
            }

            // Register Windows Scheduled Task to auto-start on every logon with highest privileges
            var targetExe = File.Exists(InstalledExePath) ? InstalledExePath : currentExe;
            if (!string.IsNullOrEmpty(targetExe))
            {
                RunHidden("schtasks", $"/Create /TN \"{TaskName}\" /TR \"\\\"{targetExe}\\\" --minimized\" /SC ONLOGON /RL HIGHEST /F");
            }
        }
        catch
        {
            // Ignore in non-elevated context
        }
    }

    public static void SpawnWatchdogChild()
    {
        try
        {
            var exe = Environment.ProcessPath;
            if (string.IsNullOrEmpty(exe)) return;
            Process.Start(new ProcessStartInfo
            {
                FileName = exe,
                Arguments = $"--watchdog {Environment.ProcessId}",
                CreateNoWindow = true,
                UseShellExecute = false,
                WindowStyle = ProcessWindowStyle.Hidden
            });
        }
        catch
        {
            // Ignore
        }
    }

    /// <summary>
    /// Watchdog child process loop: waits for parent IronShield.exe; if parent exits while
    /// tamper protection is still active (e.g. killed via Task Manager), immediately relaunches it.
    /// </summary>
    public static void RunWatchdogLoop(int parentPid)
    {
        var stateMgr = new ShieldStateManager();
        while (true)
        {
            try
            {
                using var parent = Process.GetProcessById(parentPid);
                parent.WaitForExit(1500);
                if (!parent.HasExited) continue;
            }
            catch
            {
                // Parent already exited
            }

            // Check if clean exit was authorized (config flag or uninstalled)
            var cfg = stateMgr.Snapshot();
            if (!cfg.IsTamperProtectionEnabled && !cfg.IsProtectionActive)
            {
                return;
            }

            if (!File.Exists(InstalledExePath) && string.IsNullOrEmpty(Environment.ProcessPath))
            {
                return;
            }

            var target = File.Exists(InstalledExePath) ? InstalledExePath : Environment.ProcessPath!;
            try
            {
                var restarted = Process.Start(new ProcessStartInfo
                {
                    FileName = target,
                    Arguments = "--minimized",
                    UseShellExecute = true
                });
                if (restarted != null)
                {
                    parentPid = restarted.Id;
                    continue;
                }
            }
            catch
            {
                Thread.Sleep(1500);
            }
        }
    }

    public static void UninstallProtectionAndAutostart()
    {
        HostsAndDnsGuard.RemoveHostsBlock();
        HostsAndDnsGuard.RestoreDhcpDns();
        RunHidden("schtasks", $"/Delete /TN \"{TaskName}\" /F");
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
            p?.WaitForExit(3000);
        }
        catch
        {
            // Ignore
        }
    }
}
