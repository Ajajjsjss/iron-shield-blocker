using System.Diagnostics;
using System.Net;
using System.Net.NetworkInformation;
using System.Text;
using IronShield.Core;
using Microsoft.Win32;

namespace IronShield.Services;

public sealed record DnsProviderConfig(
    string PrimaryV4,
    string SecondaryV4,
    string PrimaryV6,
    string SecondaryV6,
    string DohTemplate,
    string DisplayName
);

public static class HostsAndDnsGuard
{
    private const string StartMarker = "# >>> IRONSHIELD_18PLUS_START <<<";
    private const string EndMarker = "# <<< IRONSHIELD_18PLUS_END <<<";

    // Official SafeSearch VIP IPs (verified via live DNS resolution)
    private const string GoogleSafeSearchV4 = "216.239.38.120";
    private const string GoogleSafeSearchV6 = "2001:4860:4802:32::78";
    private const string BingStrictV4 = "150.171.27.16";
    private const string BingStrictV6 = "2620:1ec:33:1::16";
    private const string DuckDuckGoSafeV4 = "40.89.244.237";

    private static readonly string[] GoogleSafeSearchDomains =
    [
        "google.com", "www.google.com",
        "google.de", "www.google.de",
        "google.at", "www.google.at",
        "google.ch", "www.google.ch",
        "google.co.uk", "www.google.co.uk",
        "google.fr", "www.google.fr",
        "google.es", "www.google.es",
        "google.it", "www.google.it",
        "google.nl", "www.google.nl"
    ];

    private static readonly string[] BingSafeSearchDomains =
    [
        "bing.com", "www.bing.com"
    ];

    private static readonly string[] DuckDuckGoSafeSearchDomains =
    [
        "duckduckgo.com", "www.duckduckgo.com",
        "html.duckduckgo.com", "lite.duckduckgo.com"
    ];

    private static readonly string[] ChromiumPolicyKeys =
    [
        @"SOFTWARE\Policies\Google\Chrome",
        @"SOFTWARE\Policies\Microsoft\Edge",
        @"SOFTWARE\Policies\BraveSoftware\Brave"
    ];

    private const string FirefoxPolicyKey = @"SOFTWARE\Policies\Mozilla\Firefox\DNSOverHTTPS";

    private static string HostsFilePath =>
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.System), "drivers", "etc", "hosts");

    public static DnsProviderConfig GetDnsConfig(DnsProviderOption option) => option switch
    {
        DnsProviderOption.CleanBrowsingAdult => new DnsProviderConfig(
            PrimaryV4: "185.228.168.168",
            SecondaryV4: "185.228.169.168",
            PrimaryV6: "2a0d:2a00:1::",
            SecondaryV6: "2a0d:2a00:2::",
            DohTemplate: "https://doh.cleanbrowsing.org/doh/adult-filter/",
            DisplayName: "CleanBrowsing Adult (185.228.168.168)"
        ),
        DnsProviderOption.AdGuardFamily => new DnsProviderConfig(
            PrimaryV4: "94.140.14.15",
            SecondaryV4: "94.140.15.16",
            PrimaryV6: "2a10:50c0::bad1:ff",
            SecondaryV6: "2a10:50c0::bad2:ff",
            DohTemplate: "https://family.adguard-dns.com/dns-query",
            DisplayName: "AdGuard Family (94.140.14.15)"
        ),
        _ => new DnsProviderConfig(
            PrimaryV4: "1.1.1.3",
            SecondaryV4: "1.0.0.3",
            PrimaryV6: "2606:4700:4700::1113",
            SecondaryV6: "2606:4700:4700::1003",
            DohTemplate: "https://family.cloudflare-dns.com/dns-query",
            DisplayName: "Cloudflare Family (1.1.1.3)"
        )
    };

    private static readonly string[] AllowlistedGameHosts =
    [
        "repack-games.com", "www.repack-games.com",
        "repackgames.com", "www.repackgames.com",
        "online-fix.me", "www.online-fix.me"
    ];

    private static readonly HttpClient DohClient = new()
    {
        Timeout = TimeSpan.FromSeconds(4)
    };

    private static Dictionary<string, string> _cachedAllowlistIps = new(StringComparer.OrdinalIgnoreCase);
    private static long _lastAllowlistRefreshTick = -999_999_999L;

    public static void ApplyHostsBlock(IEnumerable<string> customDomains, bool enforceSafeSearch = true)
    {
        try
        {
            var path = HostsFilePath;
            if (!File.Exists(path)) return;

            RefreshAllowlistIpsIfNeeded();

            File.SetAttributes(path, FileAttributes.Normal);

            var existingLines = File.ReadAllLines(path, Encoding.UTF8);
            var cleaned = StripIronShieldSection(existingLines);

            var allDomains = new SortedSet<string>(BlocklistEngine.BuiltInDomains, StringComparer.OrdinalIgnoreCase);
            foreach (var d in customDomains)
            {
                var norm = BlocklistEngine.NormalizeDomain(d);
                if (!string.IsNullOrEmpty(norm) && !BlocklistEngine.IsAllowedDomain(norm))
                    allDomains.Add(norm);
            }

            var sb = new StringBuilder();
            foreach (var line in cleaned)
                sb.AppendLine(line);

            sb.AppendLine(StartMarker);

            if (_cachedAllowlistIps.Count > 0)
            {
                sb.AppendLine("# Allowlisted domains (bypass Cloudflare Family false-positives)");
                foreach (var kv in _cachedAllowlistIps.OrderBy(k => k.Key, StringComparer.OrdinalIgnoreCase))
                {
                    sb.AppendLine($"{kv.Value} {kv.Key}");
                }
            }

            if (enforceSafeSearch)
            {
                sb.AppendLine("# SafeSearch enforced by Iron Shield");
                foreach (var d in GoogleSafeSearchDomains)
                {
                    sb.AppendLine($"{GoogleSafeSearchV4} {d}");
                    sb.AppendLine($"{GoogleSafeSearchV6} {d}");
                }
                foreach (var d in BingSafeSearchDomains)
                {
                    sb.AppendLine($"{BingStrictV4} {d}");
                    sb.AppendLine($"{BingStrictV6} {d}");
                }
                foreach (var d in DuckDuckGoSafeSearchDomains)
                {
                    sb.AppendLine($"{DuckDuckGoSafeV4} {d}");
                }
            }

            sb.AppendLine("# 18+ Domains blocked by Iron Shield");
            foreach (var domain in allDomains)
            {
                sb.AppendLine($"0.0.0.0 {domain}");
                sb.AppendLine($"0.0.0.0 www.{domain}");
                sb.AppendLine($":: {domain}");
                sb.AppendLine($":: www.{domain}");
            }

            sb.AppendLine(EndMarker);

            var newContent = sb.ToString();
            var currentContent = File.ReadAllText(path, Encoding.UTF8);
            if (!string.Equals(currentContent, newContent, StringComparison.Ordinal))
            {
                File.WriteAllText(path, newContent, new UTF8Encoding(false));
                FlushDnsCache();
            }

            File.SetAttributes(path, FileAttributes.ReadOnly);
        }
        catch
        {
            // Ignore if not elevated during dev/test
        }
    }

    private static void RefreshAllowlistIpsIfNeeded()
    {
        var now = Environment.TickCount64;
        if (_cachedAllowlistIps.Count > 0 && now - _lastAllowlistRefreshTick < 900_000L) // 15 min cache
            return;

        _lastAllowlistRefreshTick = now;
        var updated = new Dictionary<string, string>(_cachedAllowlistIps, StringComparer.OrdinalIgnoreCase);

        foreach (var host in AllowlistedGameHosts)
        {
            var ip = ResolveViaUnfilteredDoh(host);
            if (!string.IsNullOrEmpty(ip) && ip != "0.0.0.0")
            {
                updated[host] = ip;
            }
        }

        _cachedAllowlistIps = updated;
    }

    private static string? ResolveViaUnfilteredDoh(string host)
    {
        try
        {
            using var req = new HttpRequestMessage(
                HttpMethod.Get,
                $"https://cloudflare-dns.com/dns-query?name={Uri.EscapeDataString(host)}&type=A"
            );
            req.Headers.Accept.ParseAdd("application/dns-json");
            using var resp = DohClient.Send(req);
            if (!resp.IsSuccessStatusCode) return null;
            using var stream = resp.Content.ReadAsStream();
            using var doc = System.Text.Json.JsonDocument.Parse(stream);
            if (!doc.RootElement.TryGetProperty("Answer", out var answers)) return null;
            foreach (var ans in answers.EnumerateArray())
            {
                if (ans.TryGetProperty("type", out var t) && t.GetInt32() == 1 &&
                    ans.TryGetProperty("data", out var data))
                {
                    var ipStr = data.GetString();
                    if (!string.IsNullOrEmpty(ipStr) && IPAddress.TryParse(ipStr, out _))
                        return ipStr;
                }
            }
        }
        catch
        {
            // Ignore transient offline failures
        }
        return null;
    }

    public static void RemoveHostsBlock()
    {
        try
        {
            var path = HostsFilePath;
            if (!File.Exists(path)) return;

            File.SetAttributes(path, FileAttributes.Normal);
            var existingLines = File.ReadAllLines(path, Encoding.UTF8);
            if (!existingLines.Any(l => l.Contains(StartMarker, StringComparison.Ordinal)))
                return;

            var cleaned = StripIronShieldSection(existingLines);
            File.WriteAllLines(path, cleaned, new UTF8Encoding(false));
            FlushDnsCache();
        }
        catch
        {
            // Ignore
        }
    }

    /// <summary>
    /// Enforces BOTH IPv4 and IPv6 DNS servers (so German ISP IPv6 DNS cannot bypass 1.1.1.3),
    /// registers Windows 11 DoH templates, and locks Chromium/Firefox browser SafeSearch + DoH policies.
    /// </summary>
    public static void ApplyFamilyDns(DnsProviderOption provider, bool enforceSafeSearch = true)
    {
        var cfg = GetDnsConfig(provider);

        // Register Windows 11 DoH templates for encrypted DNS lookup
        RegisterWindowsDohTemplate(cfg.PrimaryV4, cfg.DohTemplate);
        RegisterWindowsDohTemplate(cfg.SecondaryV4, cfg.DohTemplate);
        RegisterWindowsDohTemplate(cfg.PrimaryV6, cfg.DohTemplate);
        RegisterWindowsDohTemplate(cfg.SecondaryV6, cfg.DohTemplate);

        foreach (var ifaceName in GetActiveInterfaceNames())
        {
            // IPv4 DNS (validate=no prevents hangs/failures on networks blocking ping)
            RunHidden("netsh", $"interface ipv4 set dnsservers name=\"{ifaceName}\" source=static address={cfg.PrimaryV4} register=primary validate=no");
            RunHidden("netsh", $"interface ipv4 add dnsservers name=\"{ifaceName}\" address={cfg.SecondaryV4} index=2 validate=no");

            // IPv6 DNS (CRITICAL: prevents IPv6 DNS bypass on Telekom/Vodafone/o2/FRITZ!Box!)
            RunHidden("netsh", $"interface ipv6 set dnsservers name=\"{ifaceName}\" source=static address={cfg.PrimaryV6} register=primary validate=no");
            RunHidden("netsh", $"interface ipv6 add dnsservers name=\"{ifaceName}\" address={cfg.SecondaryV6} index=2 validate=no");
        }

        ApplyBrowserPolicies(enforceSafeSearch);
        FlushDnsCache();
    }

    /// <summary>
    /// Verifies that active network interfaces currently use the configured Family DNS (IPv4 & IPv6)
    /// and re-applies them automatically if DHCP / Wi-Fi reconnect reset them.
    /// </summary>
    public static void EnsureDnsEnforced(DnsProviderOption provider, bool enforceSafeSearch)
    {
        if (!IsConfiguredDnsActive(provider))
        {
            ApplyFamilyDns(provider, enforceSafeSearch);
        }
        else
        {
            // Always keep browser SafeSearch & DoH bypass policies locked
            ApplyBrowserPolicies(enforceSafeSearch);
        }
    }

    public static bool IsConfiguredDnsActive(DnsProviderOption provider)
    {
        try
        {
            var cfg = GetDnsConfig(provider);
            var expectedV4 = IPAddress.Parse(cfg.PrimaryV4);
            var hasActiveInterface = false;

            foreach (var ni in NetworkInterface.GetAllNetworkInterfaces())
            {
                if (ni.OperationalStatus != OperationalStatus.Up ||
                    ni.NetworkInterfaceType == NetworkInterfaceType.Loopback ||
                    ni.NetworkInterfaceType == NetworkInterfaceType.Tunnel)
                {
                    continue;
                }

                var props = ni.GetIPProperties();
                if (props.DnsAddresses.Count == 0) continue;
                hasActiveInterface = true;

                var hasV4 = props.DnsAddresses.Any(ip =>
                    ip.AddressFamily == System.Net.Sockets.AddressFamily.InterNetwork && ip.Equals(expectedV4));
                if (!hasV4) return false;
            }

            return hasActiveInterface;
        }
        catch
        {
            return false;
        }
    }

    public static void RestoreDhcpDns()
    {
        foreach (var ifaceName in GetActiveInterfaceNames())
        {
            RunHidden("netsh", $"interface ipv4 set dnsservers name=\"{ifaceName}\" source=dhcp");
            RunHidden("netsh", $"interface ipv6 set dnsservers name=\"{ifaceName}\" source=dhcp");
        }
        RemoveBrowserPolicies();
        FlushDnsCache();
    }

    /// <summary>
    /// Disables browser built-in DoH bypass (which otherwise ignores Windows 1.1.1.3 DNS & hosts file)
    /// and enforces SafeSearch directly in Chrome, Edge, Brave, and Firefox (without YouTube Restricted Mode
    /// so comments remain visible and writable).
    /// </summary>
    public static void ApplyBrowserPolicies(bool enforceSafeSearch)
    {
        if (!OperatingSystem.IsWindows()) return;

        // Always purge ForceYouTubeRestrict from BOTH HKLM and HKCU
        PurgeYouTubeRestrictPolicies();

        foreach (var subKeyPath in ChromiumPolicyKeys)
        {
            try
            {
                using var key = Registry.LocalMachine.CreateSubKey(subKeyPath, writable: true);
                if (key == null) continue;

                // Disable browser's private DoH so it MUST use Windows Cloudflare Family DNS + hosts SafeSearch
                key.SetValue("DnsOverHttpsMode", "off", RegistryValueKind.String);

                if (enforceSafeSearch)
                {
                    key.SetValue("ForceGoogleSafeSearch", 1, RegistryValueKind.DWord);
                    if (subKeyPath.Contains("Edge", StringComparison.OrdinalIgnoreCase))
                    {
                        key.SetValue("ForceBingSafeSearch", 2, RegistryValueKind.DWord); // 2 = Strict
                    }
                }
                else
                {
                    key.DeleteValue("ForceGoogleSafeSearch", false);
                    key.DeleteValue("ForceBingSafeSearch", false);
                }
            }
            catch
            {
                // Ignore if not elevated
            }
        }

        // Firefox policy: lock DoH off so it uses Windows DNS + hosts SafeSearch
        try
        {
            using var ffKey = Registry.LocalMachine.CreateSubKey(FirefoxPolicyKey, writable: true);
            if (ffKey != null)
            {
                ffKey.SetValue("Enabled", 0, RegistryValueKind.DWord);
                ffKey.SetValue("Locked", 1, RegistryValueKind.DWord);
            }
        }
        catch
        {
            // Ignore
        }
    }

    public static void PurgeYouTubeRestrictPolicies()
    {
        if (!OperatingSystem.IsWindows()) return;

        foreach (var hive in new[] { Registry.LocalMachine, Registry.CurrentUser })
        {
            foreach (var subKeyPath in ChromiumPolicyKeys)
            {
                try
                {
                    using var key = hive.OpenSubKey(subKeyPath, writable: true);
                    key?.DeleteValue("ForceYouTubeRestrict", false);
                }
                catch
                {
                    // Ignore
                }
            }
        }
    }

    public static void RemoveBrowserPolicies()
    {
        if (!OperatingSystem.IsWindows()) return;

        PurgeYouTubeRestrictPolicies();

        foreach (var subKeyPath in ChromiumPolicyKeys)
        {
            try
            {
                using var key = Registry.LocalMachine.OpenSubKey(subKeyPath, writable: true);
                if (key == null) continue;
                key.DeleteValue("DnsOverHttpsMode", false);
                key.DeleteValue("ForceGoogleSafeSearch", false);
                key.DeleteValue("ForceYouTubeRestrict", false);
                key.DeleteValue("ForceBingSafeSearch", false);
            }
            catch
            {
                // Ignore
            }
        }

        try
        {
            using var ffKey = Registry.LocalMachine.OpenSubKey(FirefoxPolicyKey, writable: true);
            if (ffKey != null)
            {
                ffKey.DeleteValue("Enabled", false);
                ffKey.DeleteValue("Locked", false);
            }
        }
        catch
        {
            // Ignore
        }
    }

    public static void FlushDnsCache()
    {
        RunHidden("ipconfig", "/flushdns");
    }

    private static void RegisterWindowsDohTemplate(string serverIp, string dohTemplate)
    {
        RunHidden(
            "netsh",
            $"dns add encryption server={serverIp} dohtemplate={dohTemplate} autoupgrade=yes udpfallback=no"
        );
    }

    private static List<string> StripIronShieldSection(string[] lines)
    {
        var result = new List<string>(lines.Length);
        var inside = false;
        foreach (var line in lines)
        {
            var trimmed = line.Trim();
            if (trimmed == StartMarker) { inside = true; continue; }
            if (trimmed == EndMarker) { inside = false; continue; }
            if (inside) continue;

            // Also scrub any stray YouTube Restricted Mode hosts redirects left over from older versions
            var lower = trimmed.ToLowerInvariant();
            if ((lower.Contains("youtube.com") || lower.Contains("youtubei.googleapis.com") ||
                 lower.Contains("youtube.googleapis.com") || lower.Contains("youtube-nocookie.com")) &&
                (lower.Contains("216.239.38.120") || lower.Contains("216.239.38.119") ||
                 lower.Contains("2001:4860:4802:32::78") || lower.Contains("2001:4860:4802:32::77")))
            {
                continue;
            }

            result.Add(line);
        }
        while (result.Count > 0 && string.IsNullOrWhiteSpace(result[^1]))
            result.RemoveAt(result.Count - 1);
        return result;
    }

    private static IEnumerable<string> GetActiveInterfaceNames()
    {
        var names = new List<string>();
        try
        {
            foreach (var ni in NetworkInterface.GetAllNetworkInterfaces())
            {
                if (ni.OperationalStatus == OperationalStatus.Up &&
                    ni.NetworkInterfaceType != NetworkInterfaceType.Loopback &&
                    ni.NetworkInterfaceType != NetworkInterfaceType.Tunnel)
                {
                    names.Add(ni.Name);
                }
            }
        }
        catch
        {
            // Ignore
        }
        return names;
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
