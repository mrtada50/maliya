package com.maliya
import java.security.SecureRandom
import javax.crypto.*
import javax.crypto.spec.*

object Crypto {
    private val magic = "MLY1".toByteArray()
    private fun cipher(mode: Int, password: String, salt: ByteArray, iv: ByteArray): Cipher {
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(password.toCharArray(), salt, 210_000, 256)).encoded
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv)) }
    }
    fun seal(data: ByteArray, password: String): ByteArray {
        val salt = ByteArray(16); val iv = ByteArray(12)
        SecureRandom().apply { nextBytes(salt); nextBytes(iv) }
        return magic + salt + iv + cipher(Cipher.ENCRYPT_MODE, password, salt, iv).doFinal(data)
    }
    fun open(data: ByteArray, password: String): ByteArray {
        if (data.size < 4 || !data.copyOfRange(0, 4).contentEquals(magic)) return data
        require(password.isNotEmpty())
        val salt = data.copyOfRange(4, 20); val iv = data.copyOfRange(20, 32)
        return cipher(Cipher.DECRYPT_MODE, password, salt, iv).doFinal(data, 32, data.size - 32)
    }
}
