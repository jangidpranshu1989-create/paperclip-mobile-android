package ing.paperclip.mobile.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface SecretCipher {
    fun encrypt(plaintext: String): String
    fun decrypt(ciphertextBase64: String): String
}

class AesGcmSecretCipher(
    private val keyProvider: () -> SecretKey
) : SecretCipher {
    override fun encrypt(plaintext: String): String {
        val iv = ByteArray(IV_SIZE_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val payload = ByteArray(1 + iv.size + encrypted.size)
        payload[0] = FORMAT_VERSION
        System.arraycopy(iv, 0, payload, 1, iv.size)
        System.arraycopy(encrypted, 0, payload, 1 + iv.size, encrypted.size)
        return Base64.getEncoder().encodeToString(payload)
    }

    override fun decrypt(ciphertextBase64: String): String {
        val payload = Base64.getDecoder().decode(ciphertextBase64)
        require(payload.size > 1 + IV_SIZE_BYTES + 16) { "Corrupted encrypted secret payload" }
        require(payload[0] == FORMAT_VERSION) { "Unsupported secret envelope version" }
        val iv = payload.copyOfRange(1, 1 + IV_SIZE_BYTES)
        val encrypted = payload.copyOfRange(1 + IV_SIZE_BYTES, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, keyProvider(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE_BYTES = 12
        private const val TAG_LENGTH_BITS = 128
        private const val FORMAT_VERSION: Byte = 1
    }
}

interface SecretsStore {
    fun put(vaultKey: String, value: String)
    fun get(vaultKey: String): String?
    fun remove(vaultKey: String)
}

class AndroidKeystoreSecretsVault(
    context: Context,
    private val keyAlias: String = "paperclip_mobile_secrets_master_v1"
) : SecretsStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val cipher = AesGcmSecretCipher { getOrCreateKey() }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null)
        if (existing is SecretKey) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    override fun put(vaultKey: String, value: String) {
        val encoded = cipher.encrypt(value)
        prefs.edit().putString(vaultKey, encoded).apply()
    }

    override fun get(vaultKey: String): String? {
        val encoded = prefs.getString(vaultKey, null) ?: return null
        return runCatching { cipher.decrypt(encoded) }.getOrNull()
    }

    override fun remove(vaultKey: String) {
        prefs.edit().remove(vaultKey).apply()
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val PREFS_NAME = "paperclip_encrypted_vault"
    }
}

class InMemorySecretsVault(cipher: SecretCipher) : SecretsStore {
    private val storage = mutableMapOf<String, String>()
    private val activeCipher = cipher

    override fun put(vaultKey: String, value: String) {
        storage[vaultKey] = activeCipher.encrypt(value)
    }

    override fun get(vaultKey: String): String? {
        val encoded = storage[vaultKey] ?: return null
        return activeCipher.decrypt(encoded)
    }

    override fun remove(vaultKey: String) {
        storage.remove(vaultKey)
    }
}

fun maskSecretValue(value: String): String {
    val trimmed = value.trim()
    if (trimmed.length <= 6) return "••••••"
    return "${trimmed.take(4)}••••${trimmed.takeLast(3)}"
}
