using System.Diagnostics;
using System.Net.NetworkInformation;
using System.Text;
using IronShield.Core;

namespace IronShield.Services;

public static class HostsAndDnsGuard
{
    private const string StartMarker = "# >>> IRONSHIELD_18PLUS_START <<<";
    private const string EndMarker = "# <<< IRONSHIELD_18PLUS_END <<<";

    private static string HostsFilePath =>
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.System), "drivers", "etc", "hosts");

    public static (string Primary, string Secondary, string DisplayName) GetDnsIps(DnsProviderOption option) => option switch
    {
        DnsProviderOption.CleanBrowsingAdult => ("185.228.168.168", "185.228.169.168", "CleanBrowsing Adult (185.228.168.168)"),
        DnsProviderOption.AdGuardFamily => ("94.140.14.15", "94.140.15.16", "AdGuard Family (94.140.14.15)"),
        _ => ("1.1.1.3", "1.0.0.3", "Cloudflare Family (1.1.1.3)")
    };

    public static void ApplyHostsBlock(IEnumerable<string> customDomains)
    {
        try
        {
            var path = HostsFilePath;
            if (!File.Exists(path)) return;

            // Remove ReadOnly/System temporarily to update
            File.SetAttributes(path, FileAttributes.Normal);

            var existingLines = File.ReadAllLines(path, Encoding.UTF8);
            var cleaned = StripIronShieldSection(existingLines);

            var allDomains = new SortedSet<string>(BlocklistEngine.BuiltInDomains, StringComparer.OrdinalIgnoreCase);
            foreach (var d in customDomains)
            {
                var norm = BlocklistEngine.NormalizeDomain(d);
                if (!string.IsNullOrEmpty(norm)) allDomains.Add(norm);
            }

            var sb = new StringBuilder();
            foreach (var line in cleaned)
                sb.AppendLine(line);

            sb.AppendLine(StartMarker);
            foreach (var domain in allDomains)
            {
                sb.AppendLine($"0.0.0.0 {domain}");
                sb.AppendLine($"0.0.0.0 www.{domain}");
                sb.AppendLine($"::1 {domain}");
            }
            sb.AppendLine(EndMarker);

            var newContent = sb.ToString();
            var currentContent = File.ReadAllText(path, Encoding.UTF8);
            if (!string.Equals(currentContent, newContent, StringComparison.Ordinal))
            {
                File.WriteAllText(path, newContent, new UTF8Encoding(false));
                FlushDnsCache();
            }

            // Protect hosts file from casual editing
            File.SetAttributes(path, FileAttributes.ReadOnly);
        }
        catch
        {
            // Ignore if not elevated during dev/test
        }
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

    public static void ApplyFamilyDns(DnsProviderOption provider)
    {
        var (primary, secondary, _) = GetDnsIps(provider);
        foreach (var ifaceName in GetActiveInterfaceNames())
        {
            RunHidden("netsh", $"interface ip set dns name=\"{ifaceName}\" static {primary}");
            RunHidden("netsh", $"interface ip add dns name=\"{ifaceName}\" {secondary} index=2");
        }
        FlushDnsCache();
    }

    public static void RestoreDhcpDns()
    {
        foreach (var ifaceName in GetActiveInterfaceNames())
        {
            RunHidden("netsh", $"interface ip set dns name=\"{ifaceName}\" dhcp");
        }
        FlushDnsCache();
    }

    public static void FlushDnsCache()
    {
        RunHidden("ipconfig", "/flushdns");
    }

    private static List<string> StripIronShieldSection(string[] lines)
    {
        var result = new List<string>(lines.Length);
        var inside = false;
        foreach (var line in lines)
        {
            if (line.Trim() == StartMarker) { inside = true; continue; }
            if (line.Trim() == EndMarker) { inside = false; continue; }
            if (!inside) result.Add(line);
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
            p?.WaitForExit(2500);
        }
        catch
        {
            // Ignore
        }
    }
}
