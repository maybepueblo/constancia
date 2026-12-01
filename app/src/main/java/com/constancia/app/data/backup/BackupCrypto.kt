package com.constancia.app.data.backup

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class WrongPasswordException : Exception("Contraseña incorrecta o archivo dañado")

/**
 * Cifrado opcional de copias: AES-256-GCM con clave derivada por PBKDF2-HMAC-SHA256.
 * Formato: MAGIC (7 bytes) | iteraciones (int) | sal (16) | IV (12) | texto cifrado + etiqueta GCM.
 * GCM autentica el contenido: una contraseña errónea o un archivo manipulado se detectan.
 * Solo usa javax.crypto (disponible en Android 8+ y en la JVM, así que es testeable).
 */
object BackupCrypto {
    private val MAGIC = "CSTENC1".toByteArray(Charsets.US_ASCII)
    private const val ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128

    private val random = SecureRandom()

    fun isEncrypted(data: ByteArray): Boolean =
        data.size > MAGIC.size && data.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

    fun encrypt(plain: ByteArray, password: CharArray): ByteArray {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, ITERATIONS), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(MAGIC)
        val encrypted = cipher.doFinal(plain)
        return ByteBuffer.allocate(MAGIC.size + 4 + SALT_BYTES + IV_BYTES + encrypted.size)
            .put(MAGIC)
            .putInt(ITERATIONS)
            .put(salt)
            .put(iv)
            .put(encrypted)
            .array()
    }

    /** @throws WrongPasswordException si la contraseña no es correcta o el archivo está dañado. */
    fun decrypt(data: ByteArray, password: CharArray): ByteArray {
        require(isEncrypted(data)) { "No es una copia cifrada" }
        try {
            val buffer = ByteBuffer.wrap(data, MAGIC.size, data.size - MAGIC.size)
            val iterations = buffer.int
            if (iterations !in 10_000..10_000_000) throw WrongPasswordException()
            val salt = ByteArray(SALT_BYTES).also { buffer.get(it) }
            val iv = ByteArray(IV_BYTES).also { buffer.get(it) }
            val encrypted = ByteArray(buffer.remaining()).also { buffer.get(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(MAGIC)
            return cipher.doFinal(encrypted)
        } catch (e: AEADBadTagException) {
            throw WrongPasswordException()
        } catch (e: java.nio.BufferUnderflowException) {
            throw WrongPasswordException()
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
