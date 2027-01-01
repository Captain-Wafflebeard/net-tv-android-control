package com.shizuku.nettvremote.adb

import java.security.KeyFactory
import java.security.interfaces.RSAPrivateCrtKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.RSAPrivateKeySpec
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AdbKeyTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val privateBytes = Base64.getDecoder().decode(THROWAWAY_KEY)
    private val key = AdbKey.fromPkcs8(privateBytes)

    @Test
    fun publicKeyMatchesGooglesAdb() {
        assertEquals("$EXPECTED_PUBLIC_KEY phone\u0000", key.publicKeyMessage("phone").decodeToString())
    }

    @Test
    fun signatureWrapsTheTokenAsSha1Digest() {
        val token = ByteArray(20) { it.toByte() }
        val factory = KeyFactory.getInstance("RSA")
        val private = factory.generatePrivate(PKCS8EncodedKeySpec(privateBytes)) as RSAPrivateCrtKey
        val public = factory.generatePublic(RSAPublicKeySpec(private.modulus, private.publicExponent))

        val opened = Cipher.getInstance("RSA/ECB/PKCS1Padding")
            .apply { init(Cipher.DECRYPT_MODE, public) }
            .doFinal(key.sign(token))

        assertEquals(35, opened.size)
        assertArrayEquals(token, opened.copyOfRange(15, 35))
    }

    /** Android hands back this plainer kind of key when reading one from a file. */
    @Test
    fun worksWithAKeyThatIsNotACrtKey() {
        val factory = KeyFactory.getInstance("RSA")
        val full = factory.generatePrivate(PKCS8EncodedKeySpec(privateBytes)) as RSAPrivateCrtKey
        val plain = factory.generatePrivate(RSAPrivateKeySpec(full.modulus, full.privateExponent))
        assertFalse(plain is RSAPrivateCrtKey)
        assertArrayEquals(key.publicKeyMessage("p"), AdbKey(plain).publicKeyMessage("p"))
        assertArrayEquals(key.sign(ByteArray(20)), AdbKey(plain).sign(ByteArray(20)))
    }

    @Test
    fun keepsTheSameKeyBetweenStarts() {
        val file = temporary.root.resolve("adbkey")
        val first = AdbKey.loadOrCreate(file).publicKeyMessage("p")
        assertArrayEquals(first, AdbKey.loadOrCreate(file).publicKeyMessage("p"))
    }

    private companion object {
        /** Made for this test only and used nowhere else. */
        const val THROWAWAY_KEY = "MIIEvQIBADANBgkqhkiG9w0BAQEFAASCBKcwggSjAgEAAoIBAQCror5O2lPqSehfAGlGoBhTjmE0YB55Mnk3F/cmcWwf0Ahzof7yQCWZLW2mImq1MNstNvtvMtkSK2P02gEYdzjYW75fJu+8PttA8yMl++vz/PMZgHH2w2sAMC+el/EZ3qFZNWz8BH67QAQi6lFQwWXiJPz4Zu39vcOw9YAYx4BbetSgXcA7jNftzXrTpVg12KSWhOIfoAgL7Fo6Z36RLf62NDEzgkknhtugF250i0DrhDUV1/Q694yR2e6V+J9rFbEqn48/U5L0i5oag3ak2NBvvlir63lEn//rc++RL1yFRYRB+Cqyh8kjvBxTacIkc6C3UqrhyHQ0V51BEIHIuValAgMBAAECggEAIkiV+HS6ZdZg/Nb9cF7KtSf/ySE4/Q8EsOlP1CU8Sod4pLZTUUrYZ8Yv/Isr4ujxItE0fJP80ZkKtI42QU+RMoBy4JlLsj+g9pKKbwwo57nbSjkCqp6CuU0muehSP89dTc8y540zTk5ddSb2Wqni4r7uK+UNfU2CMQ78yRZSkJL+yoxE2X3+kiYquQLv2Le3T+jvUHTV1z8VfaG1qE3j3yTM4bTY/dsdSvLApylkD0BWENpePtuE7GNMmr44bpt1jVfDVbsoG4Pz1RqPxzX+FimrQoiAXSaZ29rSzxRA/ITXX1Vj5IjDKSQwfJmkGEZpkyJZGV6EBpFzHFGwSzdt+QKBgQDfp2aOmkzDbo+ulzN3oUcU73mqoskLIG6FKnaEjTb4lm/aHFtII4Gv9feuVYLt8VgP1Ft/Tp+758sxH2IAd8QTd5/Js2Cm+wJNte1840vZK1PgzgxEkReMlH6Vvj/CZnsiDV5DKyizIkSGQ+kRTIPEL8+LMVj3Y+z2SeMj+njoDQKBgQDEdWmgaIljfCbdwm7g06AB5R5tCdbKnuwbjoMkB+UMeCLfVeSD6c74AbaqWjee0RP2ppEDSPQ/BPpWslvzOYG12r/3qJQpljiW+QQxwi5QnpjqLRZZrudji1rGF3VNv+PBJntOEPGC02lJ04/LOJTgTD13ZIcGZvPkKj8HKmOq+QKBgCb2SbaECOVu6Fb4/j1T+kcaZO6mBzIKB1bpi9YRp8bspjWwBPLvRJN73RcgzHtZNQck7n+iGc+pVMuM9Qyx0JW3nD2OI0NTrRYOoH3GNxtxId6i5p43TIvv/pFloEPkiITpIUfASAnU6W0efYbG9pmB3r0X7rDCVrCdNJW6978tAoGBAL2nZ0/OewtKWC7uu6FZSvdpW0UCIZO7dc1od5s579loxKl7vr3F4eKzrMapj1ZHGpGa3RUhwYBw6sb1KiUUl+6Z/YY0/Mtk1L6SKIVsos97O72dxxzO51vGtNvU244yN8lHv/NuEegs9VCq5v7VYYtirlfq+RqqGrpiOjRNrKfpAoGARbO0VMy1GuFC+Y0lF8q/FdBOB4Q8wHMHsMyFo3J4X7wfxnPPMVnjgOTpn22dTyinmPRSx14/hDtHFN1iRMVcF7sb03hGo9xVp23MlTIcSjXoRJqjRG9IMeRL19YFPAgX69rx+BZC/XO6EQMfGNNhyRtvisXfZt/Ew6ST9SfgYEM="

        /** Printed by "adb pubkey" from Google's platform-tools for the key above. */
        const val EXPECTED_PUBLIC_KEY = "QAAAANNeKU2lVrnIgRBBnVc0dMjhqlK3oHMkwmlTHLwjyYeyKvhBhEWFXC+R73Pr/59EeeurWL5v0NikdoMamov0klM/j58qsRVrn/iV7tmRjPc69NcVNYTrQIt0bheg24YnSYIzMTS2/i2Rfmc6WuwLCKAf4oSWpNg1WKXTes3t14w7wF2g1HpbgMcYgPWww7397Wb4/CTiZcFQUeoiBEC7fgT8bDVZod4Z8ZeeLzAAa8P2cYAZ8/zz6/slI/NA2z687yZfvlvYOHcYAdr0YysS2TJv+zYt2zC1aiKmbS2ZJUDy/qFzCNAfbHEm9xc3eTJ5HmA0YY5TGKBGaQBf6EnqU9pOvqKrZ0BNrbCZr1vszqTKWI1S6LJznuj3duuSZvOgQuzopgxVEh7CDi66NKqkKSMIOjjkLTT5oTWsLGSmEcxl2vlFIt1Ct5dim72tGbbbjWAT6N9VEiy6so6ke2AMGM+FPudEcz7jGB59twwqUpc1p8G3fGK19yJt0AqqxA4Bbs2MZ4hVD8PvKL7+JxH8yrPNddMSWwgAUBxzO8NpV6TLHbAI6Gc+uKyL2w0URiFMjF9aDzoQEl+QoKnvlisDdXIeYl1E8UeMwxLKAEKZGc4lEP10f35JUAUH9rBExU+JeVHbIrFy6ocJR6AgrHzaxBhVMji2jXB5HXDQkv92sDWruoNFfgEAAQA="
    }
}
