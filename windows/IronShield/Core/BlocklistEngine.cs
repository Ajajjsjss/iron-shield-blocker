namespace IronShield.Core;

public readonly record struct BlockResult(bool Blocked, string Reason = "", string MatchedRule = "");

public static class BlocklistEngine
{
    private static readonly string[] AdultTlds =
    [
        ".xxx", ".porn", ".sex", ".adult", ".sexy", ".webcam", ".cam"
    ];

    public static readonly HashSet<string> BuiltInDomains = new(StringComparer.OrdinalIgnoreCase)
    {
        "pornhub.com", "pornhubpremium.com", "xvideos.com", "xvideos2.com",
        "xnxx.com", "xnxx2.com", "xhamster.com", "xhamster2.com", "xhamsterlive.com",
        "redtube.com", "youporn.com", "tube8.com", "spankbang.com", "eporner.com",
        "youjizz.com", "beeg.com", "txxx.com", "hclips.com", "upornia.com",
        "hqporner.com", "daftsex.com", "sxyprn.com", "motherless.com", "tnaflix.com",
        "drtuber.com", "sunporno.com", "porntrex.com", "pornone.com", "porn.com",
        "porndoe.com", "pornzog.com", "porndig.com", "pornhat.com", "pornhits.com",
        "porngo.com", "porn300.com", "porn555.com", "fuq.com", "fapello.com",
        "fapvid.com", "faphouse.com", "efukt.com", "heavy-r.com", "xtube.com",
        "brazzers.com", "bangbros.com", "realitykings.com", "naughtyamerica.com",
        "mofos.com", "blacked.com", "blackedraw.com", "vixen.com", "tushy.com",
        "deeper.com", "digitalplayground.com", "evilangel.com", "kink.com",
        "teamskeet.com", "mylf.com", "twistys.com", "babes.com", "fakehub.com",
        "chaturbate.com", "stripchat.com", "bongacams.com", "livejasmin.com",
        "cam4.com", "camsoda.com", "myfreecams.com", "flirt4free.com", "imlive.com",
        "jerkmate.com", "xlovecam.com", "streamate.com", "camwhores.tv",
        "onlyfans.com", "fansly.com", "manyvids.com", "clips4sale.com",
        "iwantclips.com", "loyalfans.com", "justfor.fans", "admireme.vip",
        "bestfans.com", "4based.com", "maloum.com",
        "rule34.xxx", "rule34.paheal.net", "rule34video.com", "nhentai.net",
        "hanime.tv", "hentaihaven.xxx", "hentaifox.com", "hitomi.la",
        "e-hentai.org", "exhentai.org", "gelbooru.com", "danbooru.donmai.us",
        "e621.net", "luscious.net", "tsumino.com", "fakku.net", "kemono.su",
        "coomer.su", "erome.com", "bunkr.cr", "simpcity.su", "thothub.to",
        "mydirtyhobby.de", "mydirtyhobby.com", "visit-x.net", "fundorado.com",
        "joyclub.de", "poppen.de", "kaufmich.com", "ladies.de", "erotik.com",
        "sex.com", "sexvid.xxx", "ixxx.com", "thumbzilla.com", "vporn.com",
        "nuvid.com", "alohatube.com", "4tube.com", "3movs.com", "gotporn.com",
        "xxxbunker.com", "xozilla.com", "yespornplease.sx", "anyporn.com",
        "javhd.com", "javbus.com", "missav.com", "supjav.com", "jable.tv",
        "literotica.com", "asstr.org", "nifty.org", "fetlife.com",
        "redgifs.com", "scrolller.com", "nsfw.xxx", "pornpics.com",
        "imagefap.com", "nudevista.com", "pichunter.com", "jjgirls.com",
        "aebn.com", "adultdvdempire.com", "adultfriendfinder.com",
        "ashleymadison.com", "fling.com", "cams.com", "amateur.tv"
    };

    public static readonly HashSet<string> BuiltInKeywords = new(StringComparer.OrdinalIgnoreCase)
    {
        "porn", "porno", "pornos", "xvideos", "xnxx", "xhamster", "redtube",
        "youporn", "spankbang", "chaturbate", "stripchat", "bongacams",
        "livejasmin", "onlyfans", "fansly", "hentai", "rule34", "nhentai",
        "milf", "bdsm", "fickvideo", "ficken", "fickfilm", "sexvideo",
        "sexfilm", "sexclips", "sexcam", "livecam", "camgirl", "camsex",
        "nacktfoto", "nacktbilder", "nacktvideo", "erotikvideo", "erotikfilm",
        "blowjob", "handjob", "footjob", "cumshot", "creampie", "gangbang",
        "threesome", "bukkake", "deepthroat", "analporn", "lesbianporn",
        "gayporn", "shemale", "femdom", "cuckold", "upskirt", "voyeur",
        "nsfw", "xxxvideo", "xxxclips", "fapello", "redgifs", "erome",
        "mydirtyhobby", "escortservice", "huren", "nutten", "bordell",
        "masturbier", "wixen", "wichsen", "tittenfick", "schwanzlutsch",
        "muschi", "fotze", "dildo", "vibrator", "stripperin", "nudes"
    };

    private static readonly string[] SafeAllowlist =
    [
        "essex", "sussex", "middlesex", "wessex", "scunthorpe", "sextant",
        "sexton", "sexagesimal", "unisex", "bisexuell", "homosexuell",
        "heterosexuell", "sexualkunde", "sexualaufklaerung", "sexualbildung",
        "therapist", "analyst", "classic", "assassin", "cockpit", "peacock",
        "hancock", "hitchcock", "arsenal", "assistant", "password", "passport",
        "compass", "cassette", "ironshield", "iron shield"
    ];

    private static readonly string[] IncognitoIndicators =
    [
        "inkognito", "incognito", "inprivate", "privates fenster",
        "private browsing", "private window", "tor browser", "geheimes fenster"
    ];

    public static readonly HashSet<string> AllowedDomains = new(StringComparer.OrdinalIgnoreCase)
    {
        "repack-games.com",
        "repackgames.com",
        "online-fix.me"
    };

    public static bool IsAllowedDomain(string rawDomain)
    {
        var domain = NormalizeDomain(rawDomain);
        if (string.IsNullOrEmpty(domain)) return false;
        return MatchesDomainSet(domain, AllowedDomains);
    }

    public static int TotalBuiltInRuleCount =>
        BuiltInDomains.Count + BuiltInKeywords.Count + AdultTlds.Length;

    public static string NormalizeDomain(string raw)
    {
        if (string.IsNullOrWhiteSpace(raw)) return string.Empty;
        var s = raw.Trim().ToLowerInvariant();
        if (s.StartsWith("https://")) s = s[8..];
        else if (s.StartsWith("http://")) s = s[7..];

        var cutIdx = s.IndexOfAny(['/', '?', '#', ':']);
        if (cutIdx >= 0) s = s[..cutIdx];
        s = s.TrimEnd('.');
        if (s.StartsWith("www.")) s = s[4..];
        return s;
    }

    public static BlockResult ShouldBlockDomain(
        string rawDomain,
        IEnumerable<string>? customDomains = null,
        IEnumerable<string>? customKeywords = null)
    {
        var domain = NormalizeDomain(rawDomain);
        if (string.IsNullOrEmpty(domain) || !domain.Contains('.'))
            return new BlockResult(false);

        if (IsAllowedDomain(domain))
            return new BlockResult(false);

        foreach (var tld in AdultTlds)
        {
            if (domain.EndsWith(tld, StringComparison.OrdinalIgnoreCase))
                return new BlockResult(true, $"18+-Domain-Endung ({tld})", tld);
        }

        if (MatchesDomainSet(domain, BuiltInDomains))
            return new BlockResult(true, "18+-Domain blockiert", domain);

        if (customDomains != null)
        {
            var customSet = new HashSet<string>(customDomains.Select(NormalizeDomain), StringComparer.OrdinalIgnoreCase);
            if (MatchesDomainSet(domain, customSet))
                return new BlockResult(true, "Eigene gesperrte Domain", domain);
        }

        foreach (var safe in SafeAllowlist)
        {
            if (domain.Contains(safe, StringComparison.OrdinalIgnoreCase))
                return new BlockResult(false);
        }

        var lastDot = domain.LastIndexOf('.');
        var hostPart = lastDot > 0 ? domain[..lastDot] : domain;
        foreach (var kw in BuiltInKeywords)
        {
            if (kw.Length >= 4 && hostPart.Contains(kw, StringComparison.OrdinalIgnoreCase))
                return new BlockResult(true, "18+-Schlüsselwort in Domain", kw);
        }

        if (customKeywords != null)
        {
            foreach (var kw in customKeywords)
            {
                var clean = kw.Trim().ToLowerInvariant();
                if (clean.Length >= 3 && hostPart.Contains(clean, StringComparison.OrdinalIgnoreCase))
                    return new BlockResult(true, "Eigenes gesperrtes Wort", clean);
            }
        }

        return new BlockResult(false);
    }

    public static BlockResult ShouldBlockWindowTitleOrUrl(
        string rawText,
        IEnumerable<string>? customDomains = null,
        IEnumerable<string>? customKeywords = null)
    {
        if (string.IsNullOrWhiteSpace(rawText)) return new BlockResult(false);
        var text = rawText.Trim().ToLowerInvariant();
        if (text.Length < 3) return new BlockResult(false);
        if (text.Contains("iron shield") || text.Contains("ironshield")) return new BlockResult(false);

        var candidateDomain = NormalizeDomain(text);
        if (candidateDomain.Contains('.') && !candidateDomain.Contains(' '))
        {
            var domainRes = ShouldBlockDomain(candidateDomain, customDomains, customKeywords);
            if (domainRes.Blocked) return domainRes;
        }

        if (customDomains != null)
        {
            foreach (var d in customDomains)
            {
                var clean = NormalizeDomain(d);
                if (!string.IsNullOrEmpty(clean) && text.Contains(clean, StringComparison.OrdinalIgnoreCase))
                    return new BlockResult(true, "Eigene gesperrte Domain", clean);
            }
        }

        foreach (var d in BuiltInDomains)
        {
            var dotIdx = d.LastIndexOf('.');
            var core = dotIdx > 0 ? d[..dotIdx] : d;
            if (text.Contains(d, StringComparison.OrdinalIgnoreCase) ||
                (core.Length >= 6 && ContainsToken(text, core)))
            {
                return new BlockResult(true, "18+-Webseite erkannt", d);
            }
        }

        var sanitized = text;
        foreach (var safe in SafeAllowlist)
        {
            if (sanitized.Contains(safe, StringComparison.Ordinal))
                sanitized = sanitized.Replace(safe, " ", StringComparison.Ordinal);
        }

        if (customKeywords != null)
        {
            foreach (var kw in customKeywords)
            {
                var clean = kw.Trim().ToLowerInvariant();
                if (clean.Length >= 3 && sanitized.Contains(clean, StringComparison.Ordinal))
                    return new BlockResult(true, "Eigenes gesperrtes Keyword", clean);
            }
        }

        foreach (var kw in BuiltInKeywords)
        {
            if (ContainsToken(sanitized, kw) || (kw.Length >= 5 && sanitized.Contains(kw, StringComparison.Ordinal)))
                return new BlockResult(true, "18+-Inhalt / Suchbegriff", kw);
        }

        return new BlockResult(false);
    }

    public static bool IsIncognitoTitle(string rawTitle)
    {
        if (string.IsNullOrWhiteSpace(rawTitle)) return false;
        var lower = rawTitle.Trim().ToLowerInvariant();
        return IncognitoIndicators.Any(ind => lower.Contains(ind, StringComparison.Ordinal));
    }

    private static bool MatchesDomainSet(string domain, HashSet<string> set)
    {
        if (set.Count == 0) return false;
        if (set.Contains(domain)) return true;
        var idx = domain.IndexOf('.');
        while (idx != -1 && idx < domain.Length - 1)
        {
            var parent = domain[(idx + 1)..];
            if (set.Contains(parent)) return true;
            idx = domain.IndexOf('.', idx + 1);
        }
        return false;
    }

    private static bool ContainsToken(string text, string keyword)
    {
        var index = text.IndexOf(keyword, StringComparison.Ordinal);
        while (index >= 0)
        {
            var beforeOk = index == 0 || !char.IsLetterOrDigit(text[index - 1]);
            var afterIdx = index + keyword.Length;
            var afterOk = afterIdx >= text.Length || !char.IsLetterOrDigit(text[afterIdx]);
            if (beforeOk && afterOk) return true;
            index = text.IndexOf(keyword, index + 1, StringComparison.Ordinal);
        }
        return false;
    }
}
