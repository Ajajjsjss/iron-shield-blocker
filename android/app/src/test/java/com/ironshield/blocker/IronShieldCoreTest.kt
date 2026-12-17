package com.ironshield.blocker

import com.ironshield.blocker.blocker.BlocklistEngine
import com.ironshield.blocker.blocker.HoldTimerController
import com.ironshield.blocker.vpn.DnsPacketProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IronShieldCoreTest {

    @Test
    fun blocklistBlocksMajorAdultDomainsAndSubdomains() {
        assertTrue(BlocklistEngine.shouldBlockDomain("pornhub.com").blocked)
        assertTrue(BlocklistEngine.shouldBlockDomain("de.pornhub.com").blocked)
        assertTrue(BlocklistEngine.shouldBlockDomain("www.xvideos.com").blocked)
        assertTrue(BlocklistEngine.shouldBlockDomain("cdn.onlyfans.com").blocked)
        assertTrue(BlocklistEngine.shouldBlockDomain("anything.xxx").blocked)
        assertTrue(BlocklistEngine.shouldBlockDomain("mysite.adult").blocked)
    }

    @Test
    fun blocklistAllowsLegitimateAndSafeAllowlistDomains() {
        assertFalse(BlocklistEngine.shouldBlockDomain("google.com").blocked)
        assertFalse(BlocklistEngine.shouldBlockDomain("wikipedia.org").blocked)
        assertFalse(BlocklistEngine.shouldBlockDomain("essex.gov.uk").blocked)
        assertFalse(BlocklistEngine.shouldBlockDomain("sussex.ac.uk").blocked)
        assertFalse(BlocklistEngine.shouldBlockDomain("classiccars.de").blocked)
        assertFalse(BlocklistEngine.shouldBlockDomain("connectivitycheck.gstatic.com").blocked)
    }

    @Test
    fun blocklistSupportsCustomDomainsAndKeywords() {
        assertTrue(
            BlocklistEngine.shouldBlockDomain(
                rawDomain = "sub.distraction.io",
                customDomains = setOf("distraction.io")
            ).blocked
        )
        assertTrue(
            BlocklistEngine.shouldBlockUrlOrText(
                rawText = "https://google.com/search?q=fickvideo+hd"
            ).blocked
        )
        assertTrue(
            BlocklistEngine.shouldBlockUrlOrText(
                rawText = "suche nach meinverboteneswort",
                customKeywords = setOf("meinverboteneswort")
            ).blocked
        )
        assertTrue(BlocklistEngine.isIncognitoIndicator("Du surfst im Inkognitomodus"))
    }

    @Test
    fun holdTimerEnforcesMinimumFiveMinutesAndResetsOnCancel() {
        // Attempting to construct with 10 seconds must clamp to 300 seconds (5 minutes)
        val controller = HoldTimerController(requiredDurationSeconds = 10)
        assertEquals(300_000L, controller.requiredDurationMs)

        controller.onPressStart(1_000L)
        assertTrue(controller.isHolding)
        assertFalse(controller.onTick(151_000L)) // 2m 30s
        assertEquals(0.5f, controller.progress, 0.01f)

        // Releasing early resets immediately to 0
        controller.onCancel("Finger losgelassen")
        assertFalse(controller.isHolding)
        assertFalse(controller.isCompleted)
        assertEquals(0L, controller.currentElapsedMs)
        assertEquals(1, controller.resetCount)

        // Holding continuously for the full 5 minutes completes successfully
        controller.onPressStart(500_000L)
        assertFalse(controller.onTick(799_999L))
        assertTrue(controller.onTick(800_000L))
        assertTrue(controller.isCompleted)
    }

    @Test
    fun dnsPacketProcessorParsesIpv4QueryAndBuildsNxDomainResponse() {
        val dnsQuery = buildSampleDnsQuery("pornhub.com")
        val ipv4UdpPacket = buildSampleIpv4UdpPacket(dnsQuery)

        val parsed = DnsPacketProcessor.parsePacket(ipv4UdpPacket, ipv4UdpPacket.size)
        assertNotNull(parsed)
        assertEquals(4, parsed!!.ipVersion)
        assertEquals("pornhub.com", parsed.domainName)
        assertEquals(53, parsed.destPort)

        val nxPayload = DnsPacketProcessor.buildNxDomainDnsPayload(parsed.dnsPayload)
        // Verify QR=1 and RCODE=3 (NXDOMAIN)
        assertEquals(0x80, nxPayload[2].toInt() and 0x80)
        assertEquals(0x03, nxPayload[3].toInt() and 0x0F)

        val responsePacket = DnsPacketProcessor.buildResponsePacket(parsed, nxPayload)
        assertTrue(responsePacket.size >= 28 + nxPayload.size)
        // Source/Dest ports should be swapped in response
        val respSrcPort = ((responsePacket[20].toInt() and 0xFF) shl 8) or (responsePacket[21].toInt() and 0xFF)
        val respDstPort = ((responsePacket[22].toInt() and 0xFF) shl 8) or (responsePacket[23].toInt() and 0xFF)
        assertEquals(53, respSrcPort)
        assertEquals(parsed.sourcePort, respDstPort)
    }

    private fun buildSampleDnsQuery(domain: String): ByteArray {
        val out = mutableListOf<Byte>()
        // Header (12 bytes): TXID=0x1234, Flags=0x0100 (RD=1), QDCOUNT=1
        out.addAll(listOf(0x12, 0x34, 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00).map { it.toByte() })
        for (label in domain.split(".")) {
            out.add(label.length.toByte())
            label.forEach { out.add(it.code.toByte()) }
        }
        out.add(0x00) // End of QNAME
        out.addAll(listOf(0x00, 0x01, 0x00, 0x01).map { it.toByte() }) // QTYPE=A, QCLASS=IN
        return out.toByteArray()
    }

    private fun buildSampleIpv4UdpPacket(dnsPayload: ByteArray): ByteArray {
        val udpLen = 8 + dnsPayload.size
        val totalLen = 20 + udpLen
        val pkt = ByteArray(totalLen)
        pkt[0] = 0x45.toByte()
        pkt[2] = ((totalLen ushr 8) and 0xFF).toByte()
        pkt[3] = (totalLen and 0xFF).toByte()
        pkt[8] = 64
        pkt[9] = 17 // UDP
        // src 10.215.173.1 -> dst 10.215.173.2
        pkt[12] = 10; pkt[13] = 215.toByte(); pkt[14] = 173.toByte(); pkt[15] = 1
        pkt[16] = 10; pkt[17] = 215.toByte(); pkt[18] = 173.toByte(); pkt[19] = 2
        // src port 51234 -> dst port 53
        pkt[20] = (51234 ushr 8).toByte(); pkt[21] = (51234 and 0xFF).toByte()
        pkt[22] = 0; pkt[23] = 53
        pkt[24] = (udpLen ushr 8).toByte(); pkt[25] = (udpLen and 0xFF).toByte()
        System.arraycopy(dnsPayload, 0, pkt, 28, dnsPayload.size)
        return pkt
    }
}
