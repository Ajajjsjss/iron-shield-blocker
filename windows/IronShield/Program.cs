using System.Windows.Forms;
using IronShield.Core;
using IronShield.Services;
using IronShield.UI;

namespace IronShield;

internal static class Program
{
    private static Mutex? _singleInstanceMutex;

    [STAThread]
    private static void Main(string[] args)
    {
        // Self-update swap mode: executed by the freshly downloaded IronShield.exe
        if (args.Length >= 4 && args[0] == "--apply-update" && int.TryParse(args[1], out var oldPid))
        {
            var sourceExe = args[2];
            var targetExe = args[3];
            var minimized = args.Length >= 5 && args[4] == "--minimized";
            AutoUpdater.ApplyUpdateAndRelaunch(oldPid, sourceExe, targetExe, minimized);
            return;
        }

        // Watchdog mode: silently monitors parent IronShield.exe and respawns if killed
        if (args.Length >= 2 && args[0] == "--watchdog" && int.TryParse(args[1], out var parentPid))
        {
            AutostartAndWatchdog.RunWatchdogLoop(parentPid);
            return;
        }

        _singleInstanceMutex = new Mutex(true, "Global\\IronShieldWindowsSingleInstance", out var isNewInstance);
        if (!isNewInstance)
        {
            return;
        }

        ApplicationConfiguration.Initialize();

        var state = new ShieldStateManager();
        var cfg = state.Snapshot();
        if (cfg.IsTamperProtectionEnabled || cfg.IsProtectionActive)
        {
            AutostartAndWatchdog.EnsureInstalledAndAutostart();
            AutostartAndWatchdog.SpawnWatchdogChild();
        }

        var startMinimized = args.Contains("--minimized", StringComparer.OrdinalIgnoreCase);
        Application.Run(new MainForm(state, startMinimized));
    }
}
