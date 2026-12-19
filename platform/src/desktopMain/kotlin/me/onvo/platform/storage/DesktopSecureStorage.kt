package me.onvo.platform.storage

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.SecureRandom
import java.util.Base64
import java.util.Properties
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * File-backed secure storage in `~/.onvo/secure.properties`, with values **AES/GCM encrypted at
 * rest** under a locally-generated key (`~/.onvo/secure.key`, owner-only permissions).
 *
 * This is best-effort on Desktop without an OS keychain: the key sits on the same disk, so it
 * raises the bar against casual reads / grep / accidental file sharing / shared-machine snooping,
 * but not a determined local attacker with full disk access. A true OS-backed mechanism
 * (Windows DPAPI / macOS Keychain / libsecret) remains the long-term goal (ARCHITECTURE.md §7).
 * All accessors are `@Synchronized` so concurrent writers (e.g. a token refresh racing a logout)
 * cannot interleave or corrupt the file.
 */
class DesktopFileStorage : SecureStorage {
    private val dir: File by lazy { File(System.getProperty("user.home"), ".onvo").apply { mkdirs() } }
    private val file: File by lazy { File(dir, "secure.properties") }
    private val secretKey: SecretKey by lazy { loadOrCreateKey() }
    private val props: Properties by lazy {
        Properties().apply { if (file.exists()) file.inputStream().use { load(it) } }
    }

    @Synchronized
    override fun putString(
        key: String,
        value: String,
    ) {
        props.setProperty(key, encrypt(value))
        persist()
    }

    @Synchronized
    override fun getString(key: String): String? = props.getProperty(key)?.let(::decrypt)

    @Synchronized
    override fun remove(key: String) {
        props.remove(key)
        persist()
    }

    @Synchronized
    override fun clear() {
        props.clear()
        persist()
    }

    @Synchronized
    override fun contains(key: String): Boolean = props.containsKey(key)

    private fun persist() {
        file.outputStream().use { props.store(it, null) }
        restrictPermissions(file)
    }

    private fun encrypt(plain: String): String {
        val iv = ByteArray(GcmIvBytes).also { SecureRandom().nextBytes(it) }
        val cipher =
            Cipher.getInstance(Transformation).apply {
                init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GcmTagBits, iv))
            }
        val ciphertext = cipher.doFinal(plain.encodeToByteArray())
        return Base64.getEncoder().encodeToString(iv + ciphertext)
    }

    private fun decrypt(stored: String): String? = try {
        val bytes = Base64.getDecoder().decode(stored)
        val iv = bytes.copyOfRange(0, GcmIvBytes)
        val ciphertext = bytes.copyOfRange(GcmIvBytes, bytes.size)
        val cipher =
            Cipher.getInstance(Transformation).apply {
                init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GcmTagBits, iv))
            }
        cipher.doFinal(ciphertext).decodeToString()
    } catch (_: Exception) {
        // Corrupt or legacy-plaintext value (pre-encryption installs) — treat as absent
        // (the user re-authenticates) rather than crashing.
        null
    }

    private fun loadOrCreateKey(): SecretKey {
        val keyFile = File(dir, "secure.key")
        if (keyFile.exists()) {
            return SecretKeySpec(Base64.getDecoder().decode(keyFile.readText().trim()), "AES")
        }
        val generated = KeyGenerator.getInstance("AES").apply { init(AesBits) }.generateKey()
        keyFile.writeText(Base64.getEncoder().encodeToString(generated.encoded))
        restrictPermissions(keyFile)
        return generated
    }

    private fun restrictPermissions(target: File) {
        try {
            Files.setPosixFilePermissions(target.toPath(), PosixFilePermissions.fromString("rw-------"))
        } catch (_: Exception) {
            // Non-POSIX filesystem (Windows): rely on the per-user home-directory ACL.
        }
    }

    private companion object {
        const val Transformation = "AES/GCM/NoPadding"
        const val AesBits = 256
        const val GcmIvBytes = 12
        const val GcmTagBits = 128
    }
}

actual class SecureStorageFactory {
    actual fun create(): SecureStorage = DesktopFileStorage()
}
