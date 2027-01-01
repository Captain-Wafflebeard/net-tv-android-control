package com.shizuku.nettvremote.adb

import java.io.File
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.interfaces.RSAPrivateKey
import java.security.spec.InvalidKeySpecException
import java.security.spec.PKCS8EncodedKeySpec
import javax.crypto.Cipher
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** This phone's identity. The box remembers it once "Always allow" is ticked on the TV. */
class AdbKey(privateKey: PrivateKey) {
    // Not RSAPrivateCrtKey: Android returns that for a new key but not for one read back from a file.
    private val key = privateKey as RSAPrivateKey

    /** Signs the 20-byte challenge the box sends (it is treated as a ready-made SHA-1 digest). */
    fun sign(token: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return cipher.doFinal(SHA1_DIGEST_INFO + token)
    }

    /** The public key in Android's own format, as sent when the box doesn't know us yet. */
    @OptIn(ExperimentalEncodingApi::class)
    fun publicKeyMessage(name: String): ByteArray =
        "${Base64.encode(encodePublicKey())} $name\u0000".toByteArray()

    private fun encodePublicKey(): ByteArray {
        val word = BigInteger.ONE.shiftLeft(32)
        val r = BigInteger.ONE.shiftLeft(KEY_BYTES * 8)
        val n0inv = word - key.modulus.modInverse(word)
        return ByteBuffer.allocate(4 + 4 + KEY_BYTES + KEY_BYTES + 4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(KEY_BYTES / 4)
            .putInt(n0inv.toInt())
            .put(key.modulus.toLittleEndian())
            .put((r * r).mod(key.modulus).toLittleEndian())
            .putInt(PUBLIC_EXPONENT)
            .array()
    }

    private fun BigInteger.toLittleEndian(): ByteArray {
        val bigEndian = toByteArray()
        return ByteArray(KEY_BYTES) { i -> bigEndian.getOrElse(bigEndian.size - 1 - i) { 0 } }
    }

    companion object {
        private const val KEY_BYTES = 256

        /** What key generators use, and the usual value for adb keys. */
        private const val PUBLIC_EXPONENT = 65537

        /** ASN.1 header that says "the next 20 bytes are a SHA-1 digest". */
        private val SHA1_DIGEST_INFO = intArrayOf(
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14,
        ).map { it.toByte() }.toByteArray()

        fun fromPkcs8(bytes: ByteArray) =
            AdbKey(KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(bytes)))

        /** Reads the key kept in the app's private storage, creating it on first use. */
        @Synchronized
        fun loadOrCreate(file: File): AdbKey {
            if (file.exists()) {
                try {
                    return fromPkcs8(file.readBytes())
                } catch (_: InvalidKeySpecException) {
                    // Damaged file: make a new key, which the TV will ask about again.
                }
            }
            val generator = KeyPairGenerator.getInstance("RSA").apply { initialize(KEY_BYTES * 8) }
            val privateKey = generator.generateKeyPair().private
            val temporary = File(file.path + ".tmp")
            temporary.writeBytes(privateKey.encoded)
            temporary.renameTo(file)
            return AdbKey(privateKey)
        }
    }
}
