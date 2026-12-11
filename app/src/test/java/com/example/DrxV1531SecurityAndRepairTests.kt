package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.DrxUpdateCatalog
import com.example.data.model.UpdateManifest
import com.example.data.prefs.DrxPreferences
import com.example.data.remote.DrxControlRemoteRepository
import com.example.data.remote.OperationType
import com.example.data.remote.SocialMetricsRepository
import com.example.data.remote.handleFirestoreError
import com.example.i18n.EnglishStrings
import com.example.i18n.IndonesianStrings
import com.example.system.DrxKeystoreCryptoManager
import com.example.system.DrxUpdateManager
import com.example.system.UpdatePolicyEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DrxV1531SecurityAndRepairTests {

  @Test
  fun `version 1_53_1 versionCode 18 is synced across BuildConfig, UpdateLogData, and update-manifest`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("1.53.1", BuildConfig.VERSION_NAME)
    assertEquals(18, BuildConfig.VERSION_CODE)
    assertEquals("1.53.1", DrxUpdateCatalog.latestVersion)
    val manifests = DrxUpdateManager(context).loadBundledManifests()
    assertTrue(manifests.isNotEmpty())
    assertEquals("1.53.1", manifests.first().versionName)
    assertEquals(18, manifests.first().versionCode)
  }

  @Test
  fun `personal email strings are completely absent from i18n, update catalog, and Firestore error logs`() {
    val forbiddenSuffix = "@gmail.com"
    val stringsToCheck =
      listOf(
        IndonesianStrings.premiumSub,
        IndonesianStrings.premiumGoogleRequiredBody,
        IndonesianStrings.premiumPermanentVipDesc,
        EnglishStrings.premiumSub,
        EnglishStrings.premiumGoogleRequiredBody,
        EnglishStrings.premiumPermanentVipDesc,
      )
    stringsToCheck.forEach { text ->
      assertFalse(text.contains(forbiddenSuffix, ignoreCase = true))
    }

    DrxUpdateCatalog.entries.forEach { entry ->
      assertFalse(entry.title.contains(forbiddenSuffix, ignoreCase = true))
      assertFalse(entry.additionalNotes.contains(forbiddenSuffix, ignoreCase = true))
      entry.newFeatures.forEach { assertFalse(it.contains(forbiddenSuffix, ignoreCase = true)) }
      entry.bugFixes.forEach { assertFalse(it.contains(forbiddenSuffix, ignoreCase = true)) }
    }

    val errorJson =
      handleFirestoreError(
        exception = IllegalStateException("Permission denied"),
        operationType = OperationType.GET,
        path = "users/test_uid",
      )
    val parsed = JSONObject(errorJson)
    val authInfo = parsed.getJSONObject("authInfo")
    assertFalse(authInfo.has("email"))
    assertTrue(authInfo.has("hasEmail"))
  }

  @Test
  fun `keystore crypto manager encrypts sensitive values and migrates legacy plaintext transparently`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val secretValue = "https://control.derrex.example/api"
      val encrypted = DrxKeystoreCryptoManager.encrypt(context, secretValue)
      assertTrue(DrxKeystoreCryptoManager.isEncryptedValue(encrypted))
      assertNotEquals(secretValue, encrypted)
      assertEquals(secretValue, DrxKeystoreCryptoManager.decrypt(context, encrypted))

      // Legacy plaintext string created before v1.53.1 still decrypts cleanly
      assertEquals("legacy-id-123", DrxKeystoreCryptoManager.decrypt(context, "legacy-id-123"))

      val prefs = DrxPreferences(context)
      prefs.resetAll()
      prefs.setControlApiBaseUrl(secretValue)
      val installId = prefs.ensureInstallationId()
      assertTrue(installId.startsWith("drx-"))
      val loaded = prefs.prefsFlow.first()
      assertEquals(secretValue, loaded.controlApiBaseUrl)
      assertEquals(installId, loaded.deviceInstallationId)
    }

  @Test
  fun `network helpers enforce HTTPS and reject cleartext non-loopback endpoints`() {
    assertTrue(DrxControlRemoteRepository.isValidControlBaseUrl("https://control.drx.example"))
    assertTrue(DrxControlRemoteRepository.isValidControlBaseUrl("http://127.0.0.1:8080"))
    assertTrue(DrxControlRemoteRepository.isValidControlBaseUrl("http://localhost:3000"))
    assertFalse(DrxControlRemoteRepository.isValidControlBaseUrl("http://192.168.1.50:8080"))
    assertFalse(DrxControlRemoteRepository.isValidControlBaseUrl("http://10.0.0.5:8080"))
    assertFalse(DrxControlRemoteRepository.isValidControlBaseUrl("http://api.example.com"))

    assertTrue(SocialMetricsRepository.isAllowedProxyUrl("https://social.drx.example"))
    assertTrue(SocialMetricsRepository.isAllowedProxyUrl("http://127.0.0.1:9000"))
    assertFalse(SocialMetricsRepository.isAllowedProxyUrl("http://social.drx.example"))
    assertFalse(SocialMetricsRepository.isAllowedProxyUrl("http://192.168.0.10"))

    val resolved =
      UpdatePolicyEngine.resolveDownloadUrlsAgainstManifest(
        manifests =
          listOf(
            UpdateManifest(
              versionName = "1.54.0",
              versionCode = 19,
              releaseDate = "2026-12-10",
              releaseNotes = "Test",
              apkType = "release",
              downloadUrl = "http://untrusted.example.com/bad.apk",
            ),
            UpdateManifest(
              versionName = "1.54.0",
              versionCode = 19,
              releaseDate = "2026-12-10",
              releaseNotes = "Test",
              apkType = "release",
              downloadUrl = "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.54.0/app.apk",
            ),
          ),
        manifestUrl = "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/latest/download/update-manifest.json",
      )
    assertEquals("", resolved[0].downloadUrl)
    assertTrue(resolved[1].downloadUrl.startsWith("https://"))
  }
}
