package com.example.system

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object DrxKeystoreCryptoManager {
  private const val ANDROID_KEYSTORE_PROVIDER = "AndroidKeyStore"
  private const val KEY_ALIAS = "drx_prefs_aes_gcm_key_v1"
  private const val TRANSFORMATION = "AES/GCM/NoPadding"
  private const val GCM_TAG_BITS = 128
  private const val IV_LENGTH_BYTES = 12
  private const val CIPHERTEXT_PREFIX = "enc:v1:"

  @Volatile
  private var testRuntimeFallbackKey: SecretKey? = null

  fun isEncryptedValue(raw: String?): Boolean =
    !raw.isNullOrBlank() && raw.startsWith(CIPHERTEXT_PREFIX)

  fun encrypt(context: Context, plaintext: String): String {
    if (plaintext.isBlank()) return ""
    return runCatching {
      val key = resolveOrCreateSecretKey(context)
      val cipher = Cipher.getInstance(TRANSFORMATION)
      val androidKeyStoreAvailable = isAndroidKeyStoreAvailable()
      if (androidKeyStoreAvailable) {
        cipher.init(Cipher.ENCRYPT_MODE, key)
      } else {
        val iv = ByteArray(IV_LENGTH_BYTES).also { SecureRandom().nextBytes(it) }
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
      }
      val iv = cipher.iv
      val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
      val combined = ByteArray(iv.size + ciphertext.size)
      System.arraycopy(iv, 0, combined, 0, iv.size)
      System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
      CIPHERTEXT_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrDefault(plaintext)
  }

  fun decrypt(context: Context, storedValue: String): String {
    if (storedValue.isBlank()) return ""
    if (!storedValue.startsWith(CIPHERTEXT_PREFIX)) {
      // Transparently handle legacy plaintext preferences created prior to v1.53.1
      return storedValue
    }
    return runCatching {
      val encoded = storedValue.removePrefix(CIPHERTEXT_PREFIX)
      val combined = Base64.decode(encoded, Base64.NO_WRAP)
      if (combined.size <= IV_LENGTH_BYTES) return@runCatching ""
      val iv = combined.copyOfRange(0, IV_LENGTH_BYTES)
      val ciphertext = combined.copyOfRange(IV_LENGTH_BYTES, combined.size)
      val key = resolveOrCreateSecretKey(context)
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
      String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrDefault("")
  }

  private fun isAndroidKeyStoreAvailable(): Boolean =
    runCatching { KeyStore.getInstance(ANDROID_KEYSTORE_PROVIDER) }.isSuccess

  @Synchronized
  private fun resolveOrCreateSecretKey(@Suppress("UNUSED_PARAMETER") context: Context): SecretKey {
    val ks = runCatching { KeyStore.getInstance(ANDROID_KEYSTORE_PROVIDER).apply { load(null) } }.getOrNull()
    if (ks != null) {
      val existing = runCatching { ks.getKey(KEY_ALIAS, null) as? SecretKey }.getOrNull()
      if (existing != null) return existing

      val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE_PROVIDER)
      val builder =
        KeyGenParameterSpec.Builder(
          KEY_ALIAS,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
          .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
          .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
          .setKeySize(256)
          .setRandomizedEncryptionRequired(true)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        builder.setUnlockedDeviceRequired(false)
      }
      keyGenerator.init(builder.build())
      return keyGenerator.generateKey()
    }

    // Ephemeral runtime key used strictly in JVM unit tests where AndroidKeyStore does not exist
    testRuntimeFallbackKey?.let { return it }
    val generated =
      KeyGenerator.getInstance("AES").apply {
        init(256, SecureRandom())
      }.generateKey()
    testRuntimeFallbackKey = generated
    return generated
  }
}
