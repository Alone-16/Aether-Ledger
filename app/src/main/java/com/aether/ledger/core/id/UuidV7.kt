package com.aether.ledger.core.id

import java.security.SecureRandom
import java.util.UUID

/**
 * Generates RFC 9562 UUIDv7 identifiers: time-ordered, client-generated, collision-free
 * across offline Android writes and future Cloudflare D1 web sync.
 */
object UuidV7 {
    private val random = SecureRandom()

    fun generate(timestampMs: Long = System.currentTimeMillis()): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)

        // 48-bit big-endian unix epoch ms
        bytes[0] = ((timestampMs ushr 40) and 0xFF).toByte()
        bytes[1] = ((timestampMs ushr 32) and 0xFF).toByte()
        bytes[2] = ((timestampMs ushr 24) and 0xFF).toByte()
        bytes[3] = ((timestampMs ushr 16) and 0xFF).toByte()
        bytes[4] = ((timestampMs ushr 8) and 0xFF).toByte()
        bytes[5] = (timestampMs and 0xFF).toByte()

        // Version 7 (0111)
        bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x70).toByte()
        // Variant 10xx
        bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()

        var msb = 0L
        var lsb = 0L
        for (i in 0..7) msb = (msb shl 8) or (bytes[i].toLong() and 0xFF)
        for (i in 8..15) lsb = (lsb shl 8) or (bytes[i].toLong() and 0xFF)
        return UUID(msb, lsb).toString()
    }
}
