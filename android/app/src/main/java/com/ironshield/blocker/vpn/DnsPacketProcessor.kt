package com.ironshield.blocker.vpn

import java.nio.ByteBuffer

data class ParsedDnsRequest(
    val ipVersion: Int, // 4 or 6
    val sourceIp: ByteArray,
    val destIp: ByteArray,
    val sourcePort: Int,
    val destPort: Int,
    val dnsPayload: ByteArray,
    val domainName: String
)

/**
 * Low-level IPv4 & IPv6 UDP/53 DNS packet parser and response builder for the Local VPN TUN interface.
 */
object DnsPacketProcessor {

    private const val PROTOCOL_UDP = 17
    private const val DNS_PORT = 53

    fun parsePacket(packet: ByteArray, length: Int): ParsedDnsRequest? {
        if (length < 28) return null
        val version = (packet[0].toInt() ushr 4) and 0x0F
        return when (version) {
            4 -> parseIpv4Packet(packet, length)
            6 -> parseIpv6Packet(packet, length)
            else -> null
        }
    }

    private fun parseIpv4Packet(packet: ByteArray, length: Int): ParsedDnsRequest? {
        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || length < ihl + 8 + 12) return null

        val protocol = packet[9].toInt() and 0xFF
        if (protocol != PROTOCOL_UDP) return null

        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)

        val srcPort = readUInt16(packet, ihl)
        val dstPort = readUInt16(packet, ihl + 2)
        if (dstPort != DNS_PORT) return null

        val udpLength = readUInt16(packet, ihl + 4)
        val dnsOffset = ihl + 8
        val dnsLength = (udpLength - 8).coerceAtMost(length - dnsOffset)
        if (dnsLength < 12) return null

        val dnsPayload = packet.copyOfRange(dnsOffset, dnsOffset + dnsLength)
        val domain = extractDnsQueryDomain(dnsPayload) ?: return null

        return ParsedDnsRequest(
            ipVersion = 4,
            sourceIp = srcIp,
            destIp = dstIp,
            sourcePort = srcPort,
            destPort = dstPort,
            dnsPayload = dnsPayload,
            domainName = domain
        )
    }

    private fun parseIpv6Packet(packet: ByteArray, length: Int): ParsedDnsRequest? {
        val ipv6HeaderLen = 40
        if (length < ipv6HeaderLen + 8 + 12) return null

        val nextHeader = packet[6].toInt() and 0xFF
        if (nextHeader != PROTOCOL_UDP) return null

        val srcIp = packet.copyOfRange(8, 24)
        val dstIp = packet.copyOfRange(24, 40)

        val srcPort = readUInt16(packet, ipv6HeaderLen)
        val dstPort = readUInt16(packet, ipv6HeaderLen + 2)
        if (dstPort != DNS_PORT) return null

        val udpLength = readUInt16(packet, ipv6HeaderLen + 4)
        val dnsOffset = ipv6HeaderLen + 8
        val dnsLength = (udpLength - 8).coerceAtMost(length - dnsOffset)
        if (dnsLength < 12) return null

        val dnsPayload = packet.copyOfRange(dnsOffset, dnsOffset + dnsLength)
        val domain = extractDnsQueryDomain(dnsPayload) ?: return null

        return ParsedDnsRequest(
            ipVersion = 6,
            sourceIp = srcIp,
            destIp = dstIp,
            sourcePort = srcPort,
            destPort = dstPort,
            dnsPayload = dnsPayload,
            domainName = domain
        )
    }

    /**
     * Extracts QNAME from a DNS query payload (starts at byte 12).
     */
    fun extractDnsQueryDomain(dns: ByteArray): String? {
        if (dns.size < 13) return null
        val qdCount = readUInt16(dns, 4)
        if (qdCount < 1) return null

        val sb = StringBuilder()
        var pos = 12
        var guard = 0
        while (pos < dns.size && guard < 128) {
            val labelLen = dns[pos].toInt() and 0xFF
            if (labelLen == 0) {
                return if (sb.isNotEmpty()) sb.toString().lowercase() else null
            }
            // Reject pointers in question section
            if ((labelLen and 0xC0) != 0) return null
            pos++
            if (pos + labelLen > dns.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            for (i in 0 until labelLen) {
                sb.append((dns[pos + i].toInt() and 0xFF).toChar())
            }
            pos += labelLen
            guard++
        }
        return null
    }

    /**
     * Synthesizes a valid DNS NXDOMAIN (RCODE=3) response payload for a blocked domain.
     */
    fun buildNxDomainDnsPayload(queryPayload: ByteArray): ByteArray {
        if (queryPayload.size < 12) return queryPayload
        // Find end of first question (QNAME + QTYPE(2) + QCLASS(2))
        var pos = 12
        while (pos < queryPayload.size) {
            val len = queryPayload[pos].toInt() and 0xFF
            pos++
            if (len == 0) break
            if ((len and 0xC0) != 0) {
                pos++
                break
            }
            pos += len
        }
        val questionEnd = (pos + 4).coerceAtMost(queryPayload.size)
        val response = ByteArray(questionEnd)
        System.arraycopy(queryPayload, 0, response, 0, questionEnd)

        // Transaction ID preserved at [0..1]
        // Flags: QR=1 (0x80), Opcode preserved, AA=0, TC=0, RD preserved
        val rdBit = queryPayload[2].toInt() and 0x01
        response[2] = (0x80 or rdBit).toByte()
        // RA=1 (0x80), Z=0, RCODE=3 (NXDOMAIN)
        response[3] = 0x83.toByte()
        // QDCOUNT = 1
        response[4] = 0x00
        response[5] = 0x01
        // ANCOUNT = 0, NSCOUNT = 0, ARCOUNT = 0
        for (i in 6..11) response[i] = 0x00

        return response
    }

    /**
     * Wraps a DNS response payload into a complete IPv4 or IPv6 + UDP packet
     * ready to write back into the VPN TUN interface.
     */
    fun buildResponsePacket(request: ParsedDnsRequest, dnsResponsePayload: ByteArray): ByteArray {
        return when (request.ipVersion) {
            4 -> buildIpv4UdpPacket(
                srcIp = request.destIp,
                dstIp = request.sourceIp,
                srcPort = request.destPort,
                dstPort = request.sourcePort,
                payload = dnsResponsePayload
            )
            6 -> buildIpv6UdpPacket(
                srcIp = request.destIp,
                dstIp = request.sourceIp,
                srcPort = request.destPort,
                dstPort = request.sourcePort,
                payload = dnsResponsePayload
            )
            else -> ByteArray(0)
        }
    }

    private fun buildIpv4UdpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val ipHeaderLen = 20
        val udpLen = 8 + payload.size
        val totalLen = ipHeaderLen + udpLen
        val buf = ByteArray(totalLen)

        // IPv4 Header
        buf[0] = 0x45.toByte() // Version 4, IHL 5 (20 bytes)
        buf[1] = 0x00
        writeUInt16(buf, 2, totalLen)
        writeUInt16(buf, 4, (System.nanoTime() and 0xFFFF).toInt())
        buf[6] = 0x40.toByte() // Don't fragment
        buf[7] = 0x00
        buf[8] = 64.toByte() // TTL
        buf[9] = PROTOCOL_UDP.toByte()
        // Checksum initially 0
        buf[10] = 0x00
        buf[11] = 0x00
        System.arraycopy(srcIp, 0, buf, 12, 4)
        System.arraycopy(dstIp, 0, buf, 16, 4)

        val ipChecksum = computeChecksum(buf, 0, ipHeaderLen)
        writeUInt16(buf, 10, ipChecksum)

        // UDP Header
        writeUInt16(buf, 20, srcPort)
        writeUInt16(buf, 22, dstPort)
        writeUInt16(buf, 24, udpLen)
        // UDP checksum optional for IPv4, set 0 for speed & reliability
        buf[26] = 0x00
        buf[27] = 0x00

        System.arraycopy(payload, 0, buf, 28, payload.size)
        return buf
    }

    private fun buildIpv6UdpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val ipv6HeaderLen = 40
        val udpLen = 8 + payload.size
        val totalLen = ipv6HeaderLen + udpLen
        val buf = ByteArray(totalLen)

        // IPv6 Header
        buf[0] = 0x60.toByte() // Version 6
        buf[1] = 0x00
        buf[2] = 0x00
        buf[3] = 0x00
        writeUInt16(buf, 4, udpLen) // Payload length
        buf[6] = PROTOCOL_UDP.toByte() // Next header = UDP
        buf[7] = 64.toByte() // Hop limit
        System.arraycopy(srcIp, 0, buf, 8, 16)
        System.arraycopy(dstIp, 0, buf, 24, 16)

        // UDP Header
        writeUInt16(buf, 40, srcPort)
        writeUInt16(buf, 42, dstPort)
        writeUInt16(buf, 44, udpLen)
        buf[46] = 0x00
        buf[47] = 0x00
        System.arraycopy(payload, 0, buf, 48, payload.size)

        // IPv6 requires a valid UDP checksum over the IPv6 pseudo-header + UDP segment
        val udpChecksum = computeIpv6UdpChecksum(srcIp, dstIp, buf, 40, udpLen)
        writeUInt16(buf, 46, if (udpChecksum == 0) 0xFFFF else udpChecksum)

        return buf
    }

    private fun computeIpv6UdpChecksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        udpSegment: ByteArray,
        udpOffset: Int,
        udpLen: Int
    ): Int {
        var sum = 0L
        // Source IP (16 bytes)
        for (i in 0 until 16 step 2) {
            sum += readUInt16(srcIp, i)
        }
        // Dest IP (16 bytes)
        for (i in 0 until 16 step 2) {
            sum += readUInt16(dstIp, i)
        }
        // Upper-layer packet length (32-bit)
        sum += (udpLen ushr 16) and 0xFFFF
        sum += udpLen and 0xFFFF
        // Next Header = UDP (17)
        sum += PROTOCOL_UDP

        // UDP header + payload
        var i = 0
        while (i + 1 < udpLen) {
            sum += readUInt16(udpSegment, udpOffset + i)
            i += 2
        }
        if (i < udpLen) {
            sum += (udpSegment[udpOffset + i].toInt() and 0xFF) shl 8
        }

        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return (sum.inv() and 0xFFFF).toInt()
    }

    private fun computeChecksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        val end = offset + length
        while (i + 1 < end) {
            sum += readUInt16(data, i)
            i += 2
        }
        if (i < end) {
            sum += (data[i].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return (sum.inv() and 0xFFFF).toInt()
    }

    private fun readUInt16(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
    }

    private fun writeUInt16(data: ByteArray, offset: Int, value: Int) {
        data[offset] = ((value ushr 8) and 0xFF).toByte()
        data[offset + 1] = (value and 0xFF).toByte()
    }
}
