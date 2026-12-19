using System.Text.Json;
using System.Text.Json.Serialization;

namespace IronShield.Core;

public enum DnsProviderOption
{
    CloudflareFamily,
    CleanBrowsingAdult,
    AdGuardFamily
}

public sealed class ShieldConfigData
{
    public bool IsProtectionActive { get; set; }
    public int HoldDurationSeconds { get; set; } = HoldTimerController.MinHoldSeconds;
    public long HardcoreLockUntilUtcMs { get; set; }
    public long HardcoreRemainingAnchorMs { get; set; }
    public long HardcoreTickAnchorMs { get; set; }

    public bool IsHostsDnsFilterEnabled { get; set; } = true;
    public bool IsSafeSearchEnabled { get; set; } = true;
    public bool IsBrowserTitleFilterEnabled { get; set; } = true;
    public bool IsBlockIncognitoEnabled { get; set; }
    public bool IsTamperProtectionEnabled { get; set; } = true;
    public DnsProviderOption DnsProvider { get; set; } = DnsProviderOption.CloudflareFamily;

    public List<string> BlockedProcesses { get; set; } = [];
    public List<string> CustomDomains { get; set; } = [];
    public List<string> CustomKeywords { get; set; } = [];

    public long BlockedAttemptsTotal { get; set; }
    public string LastBlockedItem { get; set; } = "";
}

public sealed class ShieldStateManager
{
    public const long UnlockWindowMs = 180_000L; // 3 minutes

    private static readonly JsonSerializerOptions JsonOptions = new()
    {
        WriteIndented = true,
        Converters = { new JsonStringEnumConverter() }
    };

    private readonly string _configPath;
    private readonly object _lock = new();
    private ShieldConfigData _data;
    private long _temporaryUnlockUntilTickMs;

    public static string DefaultConfigDirectory =>
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.CommonApplicationData), "IronShield");

    public ShieldStateManager(string? configPath = null)
    {
        _configPath = configPath ?? Path.Combine(DefaultConfigDirectory, "config.json");
        _data = Load();
    }

    public ShieldConfigData Snapshot()
    {
        lock (_lock)
        {
            return new ShieldConfigData
            {
                IsProtectionActive = _data.IsProtectionActive,
                HoldDurationSeconds = Math.Clamp(_data.HoldDurationSeconds, HoldTimerController.MinHoldSeconds, HoldTimerController.MaxHoldSeconds),
                HardcoreLockUntilUtcMs = _data.HardcoreLockUntilUtcMs,
                HardcoreRemainingAnchorMs = _data.HardcoreRemainingAnchorMs,
                HardcoreTickAnchorMs = _data.HardcoreTickAnchorMs,
                IsHostsDnsFilterEnabled = _data.IsHostsDnsFilterEnabled,
                IsSafeSearchEnabled = _data.IsSafeSearchEnabled,
                IsBrowserTitleFilterEnabled = _data.IsBrowserTitleFilterEnabled,
                IsBlockIncognitoEnabled = _data.IsBlockIncognitoEnabled,
                IsTamperProtectionEnabled = _data.IsTamperProtectionEnabled,
                DnsProvider = _data.DnsProvider,
                BlockedProcesses = [.. _data.BlockedProcesses],
                CustomDomains = [.. _data.CustomDomains],
                CustomKeywords = [.. _data.CustomKeywords],
                BlockedAttemptsTotal = _data.BlockedAttemptsTotal,
                LastBlockedItem = _data.LastBlockedItem
            };
        }
    }

    public bool IsTemporarilyUnlocked
    {
        get
        {
            lock (_lock)
            {
                return _temporaryUnlockUntilTickMs > Environment.TickCount64;
            }
        }
    }

    public long TemporaryUnlockRemainingMs
    {
        get
        {
            lock (_lock)
            {
                var rem = _temporaryUnlockUntilTickMs - Environment.TickCount64;
                return rem > 0 ? rem : 0;
            }
        }
    }

    public bool IsLockedForModifications
    {
        get
        {
            lock (_lock)
            {
                return _data.IsProtectionActive && !IsTemporarilyUnlocked;
            }
        }
    }

    public long GetHardcoreRemainingMs()
    {
        lock (_lock)
        {
            if (_data.HardcoreLockUntilUtcMs <= 0) return 0;

            var nowUtc = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
            var wallRemaining = Math.Max(0, _data.HardcoreLockUntilUtcMs - nowUtc);

            var nowTick = Environment.TickCount64;
            long monotonicRemaining;
            if (_data.HardcoreRemainingAnchorMs > 0 && nowTick >= _data.HardcoreTickAnchorMs)
            {
                monotonicRemaining = Math.Max(0, _data.HardcoreRemainingAnchorMs - (nowTick - _data.HardcoreTickAnchorMs));
            }
            else
            {
                if (wallRemaining > 0)
                {
                    _data.HardcoreRemainingAnchorMs = wallRemaining;
                    _data.HardcoreTickAnchorMs = nowTick;
                    SaveInternal();
                }
                monotonicRemaining = wallRemaining;
            }

            var effective = Math.Max(wallRemaining, monotonicRemaining);
            if (effective <= 0)
            {
                _data.HardcoreLockUntilUtcMs = 0;
                _data.HardcoreRemainingAnchorMs = 0;
                _data.HardcoreTickAnchorMs = 0;
                SaveInternal();
                return 0;
            }
            return effective;
        }
    }

    public bool IsHardcoreTimedLockActive
    {
        get
        {
            lock (_lock)
            {
                return _data.IsProtectionActive && GetHardcoreRemainingMs() > 0;
            }
        }
    }

    public void ActivateProtection()
    {
        lock (_lock)
        {
            _temporaryUnlockUntilTickMs = 0;
            _data.IsProtectionActive = true;
            SaveInternal();
        }
    }

    public bool GrantTemporaryUnlockWindow()
    {
        lock (_lock)
        {
            if (GetHardcoreRemainingMs() > 0) return false;
            _temporaryUnlockUntilTickMs = Environment.TickCount64 + UnlockWindowMs;
            return true;
        }
    }

    public void RelockImmediately()
    {
        lock (_lock)
        {
            _temporaryUnlockUntilTickMs = 0;
        }
    }

    public bool DeactivateProtection()
    {
        lock (_lock)
        {
            if (GetHardcoreRemainingMs() > 0) return false;
            if (_data.IsProtectionActive && !IsTemporarilyUnlocked) return false;
            _temporaryUnlockUntilTickMs = 0;
            _data.IsProtectionActive = false;
            SaveInternal();
            return true;
        }
    }

    public void StartHardcoreTimedLock(long durationMs)
    {
        lock (_lock)
        {
            var safeDuration = Math.Max(60_000L, durationMs);
            var currentRem = GetHardcoreRemainingMs();
            var target = Math.Max(safeDuration, currentRem);
            _temporaryUnlockUntilTickMs = 0;
            _data.IsProtectionActive = true;
            _data.HardcoreLockUntilUtcMs = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds() + target;
            _data.HardcoreRemainingAnchorMs = target;
            _data.HardcoreTickAnchorMs = Environment.TickCount64;
            SaveInternal();
        }
    }

    public bool SetHoldDurationSeconds(int seconds)
    {
        lock (_lock)
        {
            var clamped = Math.Clamp(seconds, HoldTimerController.MinHoldSeconds, HoldTimerController.MaxHoldSeconds);
            if (_data.IsProtectionActive && !IsTemporarilyUnlocked && clamped < _data.HoldDurationSeconds)
                return false;
            _data.HoldDurationSeconds = clamped;
            SaveInternal();
            return true;
        }
    }

    public bool SetHostsDnsFilterEnabled(bool enabled)
    {
        lock (_lock)
        {
            if (!enabled && _data.IsProtectionActive && !IsTemporarilyUnlocked) return false;
            _data.IsHostsDnsFilterEnabled = enabled;
            SaveInternal();
            return true;
        }
    }

    public bool SetSafeSearchEnabled(bool enabled)
    {
        lock (_lock)
        {
            if (!enabled && _data.IsProtectionActive && !IsTemporarilyUnlocked) return false;
            _data.IsSafeSearchEnabled = enabled;
            SaveInternal();
            return true;
        }
    }

    public bool SetBrowserTitleFilterEnabled(bool enabled)
    {
        lock (_lock)
        {
            if (!enabled && _data.IsProtectionActive && !IsTemporarilyUnlocked) return false;
            _data.IsBrowserTitleFilterEnabled = enabled;
            SaveInternal();
            return true;
        }
    }

    public bool SetBlockIncognitoEnabled(bool enabled)
    {
        lock (_lock)
        {
            if (!enabled && _data.IsProtectionActive && !IsTemporarilyUnlocked) return false;
            _data.IsBlockIncognitoEnabled = enabled;
            SaveInternal();
            return true;
        }
    }

    public bool SetTamperProtectionEnabled(bool enabled)
    {
        lock (_lock)
        {
            // Always locked unless temporarily unlocked (general uninstall protection)
            if (!enabled && !IsTemporarilyUnlocked) return false;
            _data.IsTamperProtectionEnabled = enabled;
            SaveInternal();
            return true;
        }
    }

    public void SetDnsProvider(DnsProviderOption provider)
    {
        lock (_lock)
        {
            _data.DnsProvider = provider;
            SaveInternal();
        }
    }

    public void AddBlockedProcess(string processName)
    {
        lock (_lock)
        {
            var clean = NormalizeProcessName(processName);
            if (string.IsNullOrEmpty(clean)) return;
            if (!_data.BlockedProcesses.Contains(clean, StringComparer.OrdinalIgnoreCase))
            {
                _data.BlockedProcesses.Add(clean);
                SaveInternal();
            }
        }
    }

    public bool RemoveBlockedProcess(string processName)
    {
        lock (_lock)
        {
            if (_data.IsProtectionActive && !IsTemporarilyUnlocked) return false;
            var clean = NormalizeProcessName(processName);
            var removed = _data.BlockedProcesses.RemoveAll(p => string.Equals(p, clean, StringComparison.OrdinalIgnoreCase)) > 0;
            if (removed) SaveInternal();
            return removed;
        }
    }

    public void AddCustomDomain(string domain)
    {
        lock (_lock)
        {
            var clean = BlocklistEngine.NormalizeDomain(domain);
            if (string.IsNullOrEmpty(clean) || !clean.Contains('.')) return;
            if (!_data.CustomDomains.Contains(clean, StringComparer.OrdinalIgnoreCase))
            {
                _data.CustomDomains.Add(clean);
                SaveInternal();
            }
        }
    }

    public bool RemoveCustomDomain(string domain)
    {
        lock (_lock)
        {
            if (_data.IsProtectionActive && !IsTemporarilyUnlocked) return false;
            var clean = BlocklistEngine.NormalizeDomain(domain);
            var removed = _data.CustomDomains.RemoveAll(d => string.Equals(d, clean, StringComparison.OrdinalIgnoreCase)) > 0;
            if (removed) SaveInternal();
            return removed;
        }
    }

    public void AddCustomKeyword(string keyword)
    {
        lock (_lock)
        {
            var clean = keyword.Trim().ToLowerInvariant();
            if (clean.Length < 3) return;
            if (!_data.CustomKeywords.Contains(clean, StringComparer.OrdinalIgnoreCase))
            {
                _data.CustomKeywords.Add(clean);
                SaveInternal();
            }
        }
    }

    public bool RemoveCustomKeyword(string keyword)
    {
        lock (_lock)
        {
            if (_data.IsProtectionActive && !IsTemporarilyUnlocked) return false;
            var clean = keyword.Trim().ToLowerInvariant();
            var removed = _data.CustomKeywords.RemoveAll(k => string.Equals(k, clean, StringComparison.OrdinalIgnoreCase)) > 0;
            if (removed) SaveInternal();
            return removed;
        }
    }

    public void RecordBlockedAttempt(string item)
    {
        lock (_lock)
        {
            _data.BlockedAttemptsTotal++;
            _data.LastBlockedItem = item.Length > 80 ? item[..80] : item;
            SaveInternal();
        }
    }

    public static string NormalizeProcessName(string raw)
    {
        var s = Path.GetFileNameWithoutExtension(raw.Trim()).ToLowerInvariant();
        return s;
    }

    private ShieldConfigData Load()
    {
        try
        {
            if (File.Exists(_configPath))
            {
                var json = File.ReadAllText(_configPath);
                var loaded = JsonSerializer.Deserialize<ShieldConfigData>(json, JsonOptions);
                if (loaded != null) return loaded;
            }
        }
        catch
        {
            // Fallback to default
        }
        return new ShieldConfigData();
    }

    private void SaveInternal()
    {
        try
        {
            var dir = Path.GetDirectoryName(_configPath);
            if (!string.IsNullOrEmpty(dir)) Directory.CreateDirectory(dir);
            var json = JsonSerializer.Serialize(_data, JsonOptions);
            File.WriteAllText(_configPath, json);
        }
        catch
        {
            // Ignore write errors in non-elevated test context
        }
    }
}
