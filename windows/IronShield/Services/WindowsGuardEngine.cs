using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Text;
using IronShield.Core;

namespace IronShield.Services;

public sealed record BlockEvent(string Title, string Subtitle, string Detail);

public sealed class WindowsGuardEngine : IDisposable
{
    private static readonly HashSet<string> BrowserProcessNames = new(StringComparer.OrdinalIgnoreCase)
    {
        "chrome", "msedge", "firefox", "brave", "opera", "opera_gx", "vivaldi",
        "tor", "waterfox", "librewolf", "duckduckgo", "arc"
    };

    private static readonly string[] TamperWindowKeywords =
    [
        "installierte apps", "installed apps", "apps & features", "apps und features",
        "programme und features", "programs and features", "programm deinstallieren",
        "uninstall or change a program", "aufgabenplanung", "task scheduler",
        "registrierungs-editor", "registry editor"
    ];

    private static readonly string[] TimeWindowKeywords =
    [
        "datum und uhrzeit", "datum & uhrzeit", "date and time", "date & time"
    ];

    private readonly ShieldStateManager _stateManager;
    private readonly Action<BlockEvent> _onBlocked;
    private CancellationTokenSource? _cts;
    private long _lastHostsSyncTick;
    private long _lastDnsSyncTick;
    private long _lastBlockToastTick;

    public WindowsGuardEngine(ShieldStateManager stateManager, Action<BlockEvent> onBlocked)
    {
        _stateManager = stateManager;
        _onBlocked = onBlocked;
    }

    public void Start()
    {
        if (_cts != null) return;
        _cts = new CancellationTokenSource();
        var token = _cts.Token;
        Task.Run(() => MonitorLoopAsync(token), token);
    }

    public void Stop()
    {
        _cts?.Cancel();
        _cts?.Dispose();
        _cts = null;
    }

    public void Dispose() => Stop();

    private async Task MonitorLoopAsync(CancellationToken ct)
    {
        while (!ct.IsCancellationRequested)
        {
            try
            {
                TickOnce();
            }
            catch
            {
                // Never crash the guard loop
            }
            await Task.Delay(350, ct).ConfigureAwait(false);
        }
    }

    private void TickOnce()
    {
        var cfg = _stateManager.Snapshot();
        var unlocked = _stateManager.IsTemporarilyUnlocked;
        if (unlocked) return;

        // 1. ALWAYS-ON Tamper & Uninstall Protection (active even when 18+ filter is off!)
        if (cfg.IsTamperProtectionEnabled)
        {
            CheckForegroundTamperAttempt(cfg, _stateManager.IsHardcoreTimedLockActive);
        }

        if (!cfg.IsProtectionActive) return;

        // 2. Periodically re-enforce hosts file (18+ + SafeSearch) every 5s and IPv4/IPv6 DNS + Browser policies every 15s
        var nowTick = Environment.TickCount64;
        if (cfg.IsHostsDnsFilterEnabled && nowTick - _lastHostsSyncTick > 5000)
        {
            _lastHostsSyncTick = nowTick;
            HostsAndDnsGuard.ApplyHostsBlock(cfg.CustomDomains, cfg.IsSafeSearchEnabled);
        }
        if (cfg.IsHostsDnsFilterEnabled && nowTick - _lastDnsSyncTick > 15000)
        {
            _lastDnsSyncTick = nowTick;
            HostsAndDnsGuard.EnsureDnsEnforced(cfg.DnsProvider, cfg.IsSafeSearchEnabled);
        }

        // 3. Extra App Blocker (terminate blocked .exe processes)
        if (cfg.BlockedProcesses.Count > 0)
        {
            var blockedSet = new HashSet<string>(cfg.BlockedProcesses, StringComparer.OrdinalIgnoreCase);
            foreach (var proc in Process.GetProcesses())
            {
                try
                {
                    if (blockedSet.Contains(proc.ProcessName) &&
                        !string.Equals(proc.ProcessName, "IronShield", StringComparison.OrdinalIgnoreCase))
                    {
                        var appName = proc.ProcessName;
                        proc.Kill(entireProcessTree: true);
                        EmitBlock(
                            "App blockiert",
                            $"{appName}.exe ist in Iron Shield gesperrt.",
                            $"Entsperre zuerst über den {cfg.HoldDurationSeconds / 60}-Minuten-Halteknopf in Iron Shield.",
                            $"App: {appName}.exe"
                        );
                    }
                }
                catch
                {
                    // Ignore protected system processes
                }
                finally
                {
                    proc.Dispose();
                }
            }
        }

        // 4. Live Browser Title, Keyword & Incognito Blocker
        if (cfg.IsBrowserTitleFilterEnabled)
        {
            CheckForegroundBrowser(cfg);
        }
    }

    private void CheckForegroundTamperAttempt(ShieldConfigData cfg, bool hardcoreActive)
    {
        var hwnd = GetForegroundWindow();
        if (hwnd == IntPtr.Zero) return;

        _ = GetWindowThreadProcessId(hwnd, out var pid);
        if (pid == Environment.ProcessId) return;

        var title = GetWindowTitle(hwnd);
        if (string.IsNullOrWhiteSpace(title)) return;
        var lowerTitle = title.ToLowerInvariant();

        string procName = "";
        try
        {
            using var p = Process.GetProcessById((int)pid);
            procName = p.ProcessName.ToLowerInvariant();
        }
        catch { }

        // Block Task Manager only if someone opens "Iron Shield" properties or tries to kill?
        // Note: Watchdog respawns IronShield automatically if killed via Task Manager!
        // Here we block Uninstallers, Apps & Features, Task Scheduler, Registry Editor, etc.
        var isTamperTool = procName is "regedit" or "mmc" ||
            TamperWindowKeywords.Any(k => lowerTitle.Contains(k, StringComparison.Ordinal));

        if (isTamperTool)
        {
            // Minimize/Close Settings/Uninstaller window
            PostMessage(hwnd, WM_CLOSE, IntPtr.Zero, IntPtr.Zero);
            EmitBlock(
                "Deinstallationsschutz aktiv",
                "Apps deinstallieren & System-Eingriffe sind durch Iron Shield gesperrt.",
                "Entsperre zuerst über den 5-Minuten-Halteknopf in Iron Shield.",
                $"Tamper-Schutz: {title}"
            );
            return;
        }

        if (hardcoreActive && TimeWindowKeywords.Any(k => lowerTitle.Contains(k, StringComparison.Ordinal)))
        {
            PostMessage(hwnd, WM_CLOSE, IntPtr.Zero, IntPtr.Zero);
            EmitBlock(
                "Hardcore-Zeitsperre aktiv",
                "Datum & Uhrzeit sind während der Hardcore-Sperre blockiert.",
                "Die Sperrzeit läuft weiter bis zum regulären Ende.",
                "Uhrzeit-Manipulation blockiert"
            );
        }
    }

    private void CheckForegroundBrowser(ShieldConfigData cfg)
    {
        var hwnd = GetForegroundWindow();
        if (hwnd == IntPtr.Zero) return;

        _ = GetWindowThreadProcessId(hwnd, out var pid);
        if (pid == Environment.ProcessId) return;

        string procName;
        try
        {
            using var p = Process.GetProcessById((int)pid);
            procName = p.ProcessName;
        }
        catch
        {
            return;
        }

        if (!BrowserProcessNames.Contains(procName)) return;

        var title = GetWindowTitle(hwnd);
        if (string.IsNullOrWhiteSpace(title)) return;

        if (cfg.IsBlockIncognitoEnabled && BlocklistEngine.IsIncognitoTitle(title))
        {
            CloseBrowserTabOrWindow(hwnd);
            EmitBlock(
                "Inkognito-Modus blockiert",
                "Privates Surfen ist durch Iron Shield gesperrt.",
                "Nutze ein reguläres Browser-Fenster mit aktivem 18+-Schutz.",
                $"Inkognito: {procName}"
            );
            return;
        }

        var res = BlocklistEngine.ShouldBlockWindowTitleOrUrl(
            title,
            cfg.CustomDomains,
            cfg.CustomKeywords
        );
        if (res.Blocked)
        {
            CloseBrowserTabOrWindow(hwnd);
            EmitBlock(
                "18+-Inhalt blockiert",
                res.Reason,
                $"Regel: {res.MatchedRule}",
                $"Browser: {res.MatchedRule}"
            );
        }
    }

    private static void CloseBrowserTabOrWindow(IntPtr hwnd)
    {
        // Send Ctrl+W to close only the offending tab, and minimize window as fallback
        try
        {
            SetForegroundWindow(hwnd);
            keybd_event(VK_CONTROL, 0, 0, UIntPtr.Zero);
            keybd_event(VK_W, 0, 0, UIntPtr.Zero);
            keybd_event(VK_W, 0, KEYEVENTF_KEYUP, UIntPtr.Zero);
            keybd_event(VK_CONTROL, 0, KEYEVENTF_KEYUP, UIntPtr.Zero);
        }
        catch
        {
            ShowWindow(hwnd, SW_MINIMIZE);
        }
    }

    private void EmitBlock(string title, string subtitle, string detail, string logItem)
    {
        var now = Environment.TickCount64;
        if (now - _lastBlockToastTick < 900) return;
        _lastBlockToastTick = now;
        _stateManager.RecordBlockedAttempt(logItem);
        _onBlocked(new BlockEvent(title, subtitle, detail));
    }

    private static string GetWindowTitle(IntPtr hwnd)
    {
        var len = GetWindowTextLength(hwnd);
        if (len <= 0) return string.Empty;
        var sb = new StringBuilder(len + 1);
        _ = GetWindowText(hwnd, sb, sb.Capacity);
        return sb.ToString();
    }

    private const uint WM_CLOSE = 0x0010;
    private const int SW_MINIMIZE = 6;
    private const byte VK_CONTROL = 0x11;
    private const byte VK_W = 0x57;
    private const uint KEYEVENTF_KEYUP = 0x0002;

    [DllImport("user32.dll")]
    private static extern IntPtr GetForegroundWindow();

    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    private static extern int GetWindowText(IntPtr hWnd, StringBuilder lpString, int nMaxCount);

    [DllImport("user32.dll")]
    private static extern int GetWindowTextLength(IntPtr hWnd);

    [DllImport("user32.dll")]
    private static extern uint GetWindowThreadProcessId(IntPtr hWnd, out uint lpdwProcessId);

    [DllImport("user32.dll")]
    private static extern bool PostMessage(IntPtr hWnd, uint msg, IntPtr wParam, IntPtr lParam);

    [DllImport("user32.dll")]
    private static extern bool SetForegroundWindow(IntPtr hWnd);

    [DllImport("user32.dll")]
    private static extern bool ShowWindow(IntPtr hWnd, int nCmdShow);

    [DllImport("user32.dll")]
    private static extern void keybd_event(byte bVk, byte bScan, uint dwFlags, UIntPtr dwExtraInfo);
}
