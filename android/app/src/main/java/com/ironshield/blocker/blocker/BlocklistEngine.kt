package com.ironshield.blocker.blocker

data class BlockResult(
    val blocked: Boolean,
    val reason: String = "",
    val matchedRule: String = ""
)

/**
 * High-speed local 18+ domain, TLD, URL, and keyword filter engine.
 * Works alongside Upstream Adult-Blocking DNS (Cloudflare Family / CleanBrowsing / AdGuard)
 * for multi-layered coverage with safe-word false-positive protection.
 */
object BlocklistEngine {

    private val ADULT_TLDS = setOf(
        ".xxx", ".porn", ".sex", ".adult", ".sexy", ".webcam", ".cam"
    )

    // Curated high-traffic adult, cam, NSFW, tube, hentai & German 18+ domains
    val BUILT_IN_DOMAINS: Set<String> = setOf(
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
    )

    // High-confidence adult keywords (German & English)
    val BUILT_IN_KEYWORDS: Set<String> = setOf(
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
    )

    // Words containing substrings like "sex" or "porn" that must NEVER trigger false positives
    private val SAFE_ALLOWLIST = setOf(
        "essex", "sussex", "middlesex", "wessex", "scunthorpe", "sextant",
        "sexton", "sexagesimal", "unisex", "bisexuell", "homosexuell",
        "heterosexuell", "sexualkunde", "sexualaufklaerung", "sexualbildung",
        "therapist", "analyst", "classic", "assassin", "cockpit", "peacock",
        "hancock", "hitchcock", "arsenal", "assistant", "password", "passport",
        "compass", "cassette", "ironshield"
    )

    private val INCOGNITO_INDICATORS = setOf(
        "du surfst im inkognitomodus",
        "you’ve gone incognito",
        "you've gone incognito",
        "du nutzt einen privaten tab",
        "dies ist ein privater tab",
        "privates surfen ist aktiv",
        "private browsing is on",
        "you're in a private tab",
        "you’re in a private tab",
        "du befindest dich im geheimen modus",
        "secret mode is turned on",
        "you're browsing inprivate",
        "you’re browsing inprivate",
        "inprivate-browsen"
    )

    // Explicitly allowlisted non-adult domains (bypass 18+ keyword rules & Cloudflare Family malware false-positives)
    val ALLOWED_DOMAINS: Set<String> = setOf(
        "repack-games.com",
        "repackgames.com",
        "online-fix.me"
    )

    fun isAllowedDomain(rawDomain: String): Boolean {
        val domain = normalizeDomain(rawDomain)
        if (domain.isEmpty()) return false
        return matchesDomainSet(domain, ALLOWED_DOMAINS)
    }

    fun totalBuiltInRuleCount(): Int =
        BUILT_IN_DOMAINS.size + BUILT_IN_KEYWORDS.size + ADULT_TLDS.size

    fun normalizeDomain(raw: String): String {
        return raw.trim()
            .lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
            .substringBefore(":")
            .trimEnd('.')
            .removePrefix("www.")
    }

    fun shouldBlockDomain(
        rawDomain: String,
        customDomains: Set<String> = emptySet(),
        customKeywords: Set<String> = emptySet()
    ): BlockResult {
        val domain = normalizeDomain(rawDomain)
        if (domain.isEmpty() || !domain.contains(".")) {
            return BlockResult(false)
        }

        if (isAllowedDomain(domain)) {
            return BlockResult(false)
        }

        // Never block our own app or critical Android / DNS infrastructure
        if (domain.endsWith(".googleapis.com") ||
            domain.endsWith(".gstatic.com") ||
            domain == "connectivitycheck.gstatic.com" ||
            domain == "clients3.google.com"
        ) {
            return BlockResult(false)
        }

        // 1. Adult TLD check
        for (tld in ADULT_TLDS) {
            if (domain.endsWith(tld)) {
                return BlockResult(
                    blocked = true,
                    reason = "18+-Domain-Endung ($tld)",
                    matchedRule = tld
                )
            }
        }

        // 2. Exact or subdomain match against built-in and custom domain lists
        if (matchesDomainSet(domain, BUILT_IN_DOMAINS)) {
            return BlockResult(
                blocked = true,
                reason = "18+-Domain blockiert",
                matchedRule = domain
            )
        }
        if (matchesDomainSet(domain, customDomains)) {
            return BlockResult(
                blocked = true,
                reason = "Eigene gesperrte Domain",
                matchedRule = domain
            )
        }

        // 3. Domain label keyword check (excluding safe allowlisted words)
        if (SAFE_ALLOWLIST.any { domain.contains(it) }) {
            return BlockResult(false)
        }

        val labels = domain.split(".")
        val hostPart = labels.dropLast(1).joinToString(".")
        for (kw in BUILT_IN_KEYWORDS) {
            if (kw.length >= 4 && hostPart.contains(kw)) {
                return BlockResult(
                    blocked = true,
                    reason = "18+-Schlüsselwort in Domain",
                    matchedRule = kw
                )
            }
        }
        for (kw in customKeywords) {
            val cleanKw = kw.trim().lowercase()
            if (cleanKw.length >= 3 && hostPart.contains(cleanKw)) {
                return BlockResult(
                    blocked = true,
                    reason = "Eigenes gesperrtes Wort",
                    matchedRule = cleanKw
                )
            }
        }

        return BlockResult(false)
    }

    fun shouldBlockUrlOrText(
        rawText: String,
        customDomains: Set<String> = emptySet(),
        customKeywords: Set<String> = emptySet()
    ): BlockResult {
        val text = rawText.trim().lowercase()
        if (text.length < 3) return BlockResult(false)

        // Never block Iron Shield UI itself
        if (text.contains("ironshield") || text.contains("iron shield")) return BlockResult(false)

        // Extract candidate domain if text looks like a URL
        val candidateDomain = normalizeDomain(text)
        if (candidateDomain.contains(".") && !candidateDomain.contains(" ")) {
            val domainRes = shouldBlockDomain(candidateDomain, customDomains, customKeywords)
            if (domainRes.blocked) return domainRes
        }

        // Check if any blocked domain appears inside a search query or full URL
        for (d in customDomains) {
            val clean = normalizeDomain(d)
            if (clean.isNotEmpty() && text.contains(clean)) {
                return BlockResult(true, "Eigene gesperrte Domain", clean)
            }
        }
        for (d in BUILT_IN_DOMAINS) {
            val core = d.substringBeforeLast(".")
            if (text.contains(d) || (core.length >= 6 && containsToken(text, core))) {
                return BlockResult(true, "18+-Webseite erkannt", d)
            }
        }

        // Strip safe words before keyword scan
        var sanitized = text
        for (safe in SAFE_ALLOWLIST) {
            if (sanitized.contains(safe)) {
                sanitized = sanitized.replace(safe, " ")
            }
        }

        for (kw in customKeywords) {
            val clean = kw.trim().lowercase()
            if (clean.length == 2 && containsToken(sanitized, clean)) {
                return BlockResult(true, "Eigenes gesperrtes Wort", clean)
            } else if (clean.length >= 3 && sanitized.contains(clean)) {
                return BlockResult(true, "Eigenes gesperrtes Keyword", clean)
            }
        }
        for (kw in BUILT_IN_KEYWORDS) {
            if (containsToken(sanitized, kw) || (kw.length >= 5 && sanitized.contains(kw))) {
                return BlockResult(true, "18+-Suchbegriff / Inhalt", kw)
            }
        }

        return BlockResult(false)
    }

    fun isIncognitoIndicator(rawText: String): Boolean {
        val lower = rawText.trim().lowercase()
        if (lower.isEmpty()) return false
        return INCOGNITO_INDICATORS.any { lower.contains(it) }
    }

    private fun matchesDomainSet(domain: String, domainSet: Set<String>): Boolean {
        if (domainSet.isEmpty()) return false
        if (domain in domainSet) return true
        // Walk parent domains: a.b.pornhub.com -> b.pornhub.com -> pornhub.com
        var idx = domain.indexOf('.')
        while (idx != -1 && idx < domain.length - 1) {
            val parent = domain.substring(idx + 1)
            if (parent in domainSet) return true
            idx = domain.indexOf('.', idx + 1)
        }
        return false
    }

    private fun containsToken(text: String, keyword: String): Boolean {
        var index = text.indexOf(keyword)
        while (index >= 0) {
            val beforeOk = index == 0 || !text[index - 1].isLetterOrDigit()
            val afterIdx = index + keyword.length
            val afterOk = afterIdx >= text.length || !text[afterIdx].isLetterOrDigit()
            if (beforeOk && afterOk) return true
            index = text.indexOf(keyword, index + 1)
        }
        return false
    }
}
