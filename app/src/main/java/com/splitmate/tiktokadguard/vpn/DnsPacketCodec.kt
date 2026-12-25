package com.splitmate.tiktokadguard.vpn

import java.nio.ByteBuffer

data class ParsedDnsPacket(
    val ipHeaderLength: Int,
    val srcIp: ByteArray,
    val dstIp: ByteArray,
    val srcPort: Int,
    val dstPort: Int,
    val dnsPayload: ByteArray,
    val queryDomain: String
)

object DnsPacketCodec {
    private const val PROTOCOL_UDP = 17
    private const val DNS_PORT = 53

    fun parseIpv4UdpDns(packet: ByteArray, length: Int): ParsedDnsPacket? {
        if (length < 28) return null

        val version = (packet[0].toInt() ushr 4) and 0x0F
        if (version != 4) return null

        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || length < ihl + 8) return null

        val protocol = packet[9].toInt() and 0xFF
        if (protocol != PROTOCOL_UDP) return null

        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)

        val srcPort = ((packet[ihl].toInt() and 0xFF) shl 8) or (packet[ihl + 1].toInt() and 0xFF)
        val dstPort = ((packet[ihl + 2].toInt() and 0xFF) shl 8) or (packet[ihl + 3].toInt() and 0xFF)
        if (dstPort != DNS_PORT) return null

        val udpLength = ((packet[ihl + 4].toInt() and 0xFF) shl 8) or (packet[ihl + 5].toInt() and 0xFF)
        if (udpLength < 20 || ihl + udpLength > length) return null

        val dnsPayload = packet.copyOfRange(ihl + 8, ihl + udpLength)
        val queryDomain = parseDnsQueryDomain(dnsPayload) ?: return null

        return ParsedDnsPacket(
            ipHeaderLength = ihl,
            srcIp = srcIp,
            dstIp = dstIp,
            srcPort = srcPort,
            dstPort = dstPort,
            dnsPayload = dnsPayload,
            queryDomain = queryDomain
        )
    }

    fun parseDnsQueryDomain(dns: ByteArray): String? {
        if (dns.size < 13) return null
        val qdCount = ((dns[4].toInt() and 0xFF) shl 8) or (dns[5].toInt() and 0xFF)
        if (qdCount < 1) return null

        val labels = mutableListOf<String>()
        var offset = 12
        var steps = 0

        while (offset < dns.size && steps < 128) {
            steps++
            val len = dns[offset].toInt() and 0xFF
            if (len == 0) break
            // Reject compression pointers in question section to keep parser bounded
            if ((len and 0xC0) != 0) return null
            offset++
            if (offset + len > dns.size) return null
            labels.add(String(dns, offset, len, Charsets.US_ASCII))
            offset += len
        }

        return if (labels.isEmpty()) null else labels.joinToString(".")
    }

    fun buildNxDomainDnsResponse(queryDns: ByteArray): ByteArray {
        if (queryDns.size < 12) return queryDns
        val resp = queryDns.copyOf()
        // QR = 1 (response), preserve RD (bit 0 of byte 2)
        val rd = queryDns[2].toInt() and 0x01
        resp[2] = (0x80 or rd).toByte()
        // RA = 1 (0x80), RCODE = 3 (NXDOMAIN)
        resp[3] = 0x83.toByte()
        // ANCOUNT = 0, NSCOUNT = 0, ARCOUNT = 0
        resp[6] = 0
        resp[7] = 0
        resp[8] = 0
        resp[9] = 0
        resp[10] = 0
        resp[11] = 0
        return resp
    }

    fun buildIpv4UdpResponsePacket(
        request: ParsedDnsPacket,
        dnsResponse: ByteArray
    ): ByteArray {
        val ipHeaderLen = 20
        val udpLen = 8 + dnsResponse.size
        val totalLen = ipHeaderLen + udpLen

        val buf = ByteBuffer.allocate(totalLen)

        // IPv4 Header (20 bytes)
        buf.put(0x45.toByte()) // Version 4, IHL 5
        buf.put(0x00.toByte()) // TOS
        buf.putShort(totalLen.toShort())
        buf.putShort(0) // Identification
        buf.putShort(0x4000.toShort()) // Don't fragment
        buf.put(64.toByte()) // TTL
        buf.put(PROTOCOL_UDP.toByte())
        buf.putShort(0) // Checksum placeholder
        buf.put(request.dstIp) // Swap src/dst IP
        buf.put(request.srcIp)

        // UDP Header (8 bytes)
        buf.putShort(request.dstPort.toShort())
        buf.putShort(request.srcPort.toShort())
        buf.putShort(udpLen.toShort())
        buf.putShort(0) // UDP checksum placeholder
        buf.put(dnsResponse)

        val out = buf.array()
        val ipChecksum = computeChecksum(out, 0, ipHeaderLen)
        out[10] = ((ipChecksum ushr 8) and 0xFF).toByte()
        out[11] = (ipChecksum and 0xFF).toByte()

        val udpChecksum = computeUdpChecksum(out, ipHeaderLen, udpLen, request.dstIp, request.srcIp)
        out[ipHeaderLen + 6] = ((udpChecksum ushr 8) and 0xFF).toByte()
        out[ipHeaderLen + 7] = (udpChecksum and 0xFF).toByte()

        return out
    }

    private fun computeChecksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0
        var i = offset
        val end = offset + length
        while (i + 1 < end) {
            val word = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        if (i < end) {
            sum += (data[i].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return sum.inv() and 0xFFFF
    }

    private fun computeUdpChecksum(
        packet: ByteArray,
        udpOffset: Int,
        udpLength: Int,
        srcIp: ByteArray,
        dstIp: ByteArray
    ): Int {
        var sum = 0
        for (i in 0 until 4 step 2) {
            sum += ((srcIp[i].toInt() and 0xFF) shl 8) or (srcIp[i + 1].toInt() and 0xFF)
            sum += ((dstIp[i].toInt() and 0xFF) shl 8) or (dstIp[i + 1].toInt() and 0xFF)
        }
        sum += PROTOCOL_UDP
        sum += udpLength

        var i = udpOffset
        val end = udpOffset + udpLength
        while (i + 1 < end) {
            val word = ((packet[i].toInt() and 0xFF) shl 8) or (packet[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        if (i < end) {
            sum += (packet[i].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        val checksum = sum.inv() and 0xFFFF
        return if (checksum == 0) 0xFFFF else checksum
    }
}
