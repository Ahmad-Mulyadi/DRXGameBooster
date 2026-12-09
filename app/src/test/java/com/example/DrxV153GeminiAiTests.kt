package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.InfoLiveFilter
import com.example.data.model.InfoLiveItem
import com.example.data.model.LanguageMode
import com.example.data.remote.DrxGeminiChatResult
import com.example.data.remote.DrxGeminiClient
import com.example.data.remote.DrxUpdateImagePromptBuilder
import com.example.i18n.EnglishStrings
import com.example.i18n.LocalStrings
import com.example.system.configureAppCheck
import com.example.ui.screens.DrxBotScreen
import com.example.ui.screens.UpdateNewsScreen
import com.example.ui.theme.DrxAetherBackground
import com.example.ui.theme.DrxGameTurboTheme
import com.example.ui.viewmodel.DrxAiViewModel
import com.example.ui.viewmodel.DrxBotGenerationState
import com.example.ui.viewmodel.DrxBotRole
import com.example.ui.viewmodel.DrxUpdateViewModel
import com.example.ui.viewmodel.LiveInfoImageState
import com.google.firebase.FirebaseApp
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class DrxV153GeminiAiTests {

  @get:Rule
  val composeRule = createComposeRule()

  private val app: Application
    get() = ApplicationProvider.getApplicationContext()

  @After
  fun cleanupAiImages() {
    File(app.filesDir, "drx_live_info_ai_images").deleteRecursively()
  }

  private class FakeDrxGeminiClient(
    var chatHandler: suspend (List<Pair<String, String>>, String, String?, (String) -> Unit) -> DrxGeminiChatResult =
      { _, prompt, _, onPartial ->
        onPartial("DRXBOT ")
        onPartial("DRXBOT analyzing: $prompt")
        DrxGeminiChatResult("DRXBOT analyzing: $prompt", "gemini-4-hydrogen")
      },
    var imageHandler: suspend (String, File) -> File = { _, outFile ->
      outFile.parentFile?.mkdirs()
      val bmp = Bitmap.createBitmap(32, 18, Bitmap.Config.ARGB_8888)
      FileOutputStream(outFile).use { fos -> bmp.compress(Bitmap.CompressFormat.PNG, 90, fos) }
      outFile
    },
  ) : DrxGeminiClient {
    val chatCalls = mutableListOf<Triple<List<Pair<String, String>>, String, String?>>()
    val imageCalls = mutableListOf<Pair<String, File>>()

    override suspend fun streamChatTurn(
      history: List<Pair<String, String>>,
      userMessage: String,
      telemetryContext: String?,
      onPartialText: (String) -> Unit,
    ): DrxGeminiChatResult {
      chatCalls.add(Triple(history, userMessage, telemetryContext))
      return chatHandler(history, userMessage, telemetryContext, onPartialText)
    }

    override suspend fun generateFeatureImageToFile(
      prompt: String,
      outputFile: File,
    ): File {
      imageCalls.add(prompt to outputFile)
      return imageHandler(prompt, outputFile)
    }
  }

  @Test
  fun `configureAppCheck persists debug secret synchronously from launch intent`() {
    val debugToken = "test-debug-token-drxbot-153"
    val intent = Intent().putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", debugToken)
    configureAppCheck(app, intent)

    val persistenceKey = FirebaseApp.getInstance().persistenceKey
    val prefs =
      app.getSharedPreferences(
        "com.google.firebase.appcheck.debug.store.$persistenceKey",
        Context.MODE_PRIVATE,
      )
    assertEquals(debugToken, prefs.getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null))
  }

  @Test
  fun `drxbot multi-turn chat preserves history and propagates errors transparently`() = runBlocking {
    val client = FakeDrxGeminiClient()
    val vm = DrxAiViewModel(app, client)

    assertEquals(DrxBotGenerationState.Idle, vm.drxBotState.value.generationState)
    assertTrue(vm.drxBotState.value.messages.isEmpty())

    vm.sendMessage("Who are you?")
    delay(100)

    val stateAfterFirst = vm.drxBotState.value
    assertTrue(stateAfterFirst.generationState is DrxBotGenerationState.Success)
    assertEquals(2, stateAfterFirst.messages.size)
    assertEquals(DrxBotRole.USER, stateAfterFirst.messages[0].role)
    assertEquals(DrxBotRole.MODEL, stateAfterFirst.messages[1].role)
    assertEquals("gemini-4-hydrogen", stateAfterFirst.messages[1].modelUsed)

    // Turn 2 should pass Turn 1 history
    vm.sendMessage("Give me thermal tips")
    delay(100)
    assertEquals(2, client.chatCalls[1].first.size)
    assertEquals("user" to "Who are you?", client.chatCalls[1].first[0])
    assertEquals(4, vm.drxBotState.value.messages.size)

    // Failure should surface real Error state and allow Retry without duplicating User message
    client.chatHandler = { _, _, _, _ -> throw IllegalStateException("HTTP 403 App Check failed") }
    vm.sendMessage("Retryable question")
    delay(100)
    val errState = vm.drxBotState.value.generationState
    assertTrue(errState is DrxBotGenerationState.Error)
    assertEquals("HTTP 403 App Check failed", (errState as DrxBotGenerationState.Error).message)
    assertEquals(5, vm.drxBotState.value.messages.size)

    client.chatHandler = { _, _, _, onPartial ->
      onPartial("Recovered!")
      DrxGeminiChatResult("Recovered!", "gemini-3.5-flash-lite")
    }
    vm.retryLastMessage()
    delay(100)
    assertTrue(vm.drxBotState.value.generationState is DrxBotGenerationState.Success)
    assertEquals(6, vm.drxBotState.value.messages.size)
  }

  @Test
  fun `live info image generator identifies updates, uses disk cache, and surfaces errors`() = runBlocking {
    val client = FakeDrxGeminiClient()
    val vm = DrxAiViewModel(app, client)

    val updateItem =
      InfoLiveItem(
        key = "changelog_1.52.5",
        filterCategory = InfoLiveFilter.UPDATE_LOG,
        secondaryCategories = setOf(InfoLiveFilter.LATEST_UPDATES),
        badgeText = "LATEST v1.52.5",
        title = "v1.52.5 — Smart Startup Engine",
        summary = "Adaptive booting & diagnostics",
        fullBody = "Full details",
        bullets = listOf("Adaptive 4-stage engine"),
        timestampLabel = "2026-12-07",
        sortTimeMs = 1000L,
      )
    val nonUpdateTip =
      InfoLiveItem(
        key = "activity_session_1",
        filterCategory = InfoLiveFilter.DRX_ACTIVITY,
        badgeText = "SESSION",
        title = "Session Finished",
        summary = "15m session",
        fullBody = "Details",
        timestampLabel = "Today",
        sortTimeMs = 900L,
      )

    assertTrue(DrxUpdateImagePromptBuilder.isUpdateFeatureItem(updateItem))
    assertFalse(DrxUpdateImagePromptBuilder.isUpdateFeatureItem(nonUpdateTip))

    vm.ensureUpdateImagesGenerated(listOf(updateItem, nonUpdateTip))
    val deadlineMs = System.currentTimeMillis() + 3_000L
    while (vm.liveInfoImages.value[updateItem.key] !is LiveInfoImageState.Ready &&
      System.currentTimeMillis() < deadlineMs
    ) {
      org.robolectric.shadows.ShadowLooper.shadowMainLooper().idleFor(java.time.Duration.ofMillis(25))
      delay(20)
    }

    assertEquals(1, client.imageCalls.size)
    val readyState = vm.liveInfoImages.value[updateItem.key]
    assertTrue(readyState is LiveInfoImageState.Ready)
    assertTrue(File((readyState as LiveInfoImageState.Ready).filePath).exists())

    // New ViewModel instance with same disk cache should NOT call generateFeatureImageToFile again
    val client2 = FakeDrxGeminiClient()
    val vm2 = DrxAiViewModel(app, client2)
    vm2.ensureUpdateImagesGenerated(listOf(updateItem))
    val deadline2 = System.currentTimeMillis() + 3_000L
    while (vm2.liveInfoImages.value[updateItem.key] !is LiveInfoImageState.Ready &&
      System.currentTimeMillis() < deadline2
    ) {
      org.robolectric.shadows.ShadowLooper.shadowMainLooper().idleFor(java.time.Duration.ofMillis(25))
      delay(20)
    }
    assertEquals(0, client2.imageCalls.size)
    assertTrue(vm2.liveInfoImages.value[updateItem.key] is LiveInfoImageState.Ready)

    // Uncached item failure surfaces LiveInfoImageState.Error transparently
    val failingItem = updateItem.copy(key = "changelog_1.51.3", title = "v1.51.3 — Update System Fix")
    client2.imageHandler = { _, _ -> throw IllegalStateException("Blaze billing required") }
    vm2.ensureUpdateImagesGenerated(listOf(failingItem))
    val deadline3 = System.currentTimeMillis() + 3_000L
    while (vm2.liveInfoImages.value[failingItem.key] !is LiveInfoImageState.Error &&
      System.currentTimeMillis() < deadline3
    ) {
      org.robolectric.shadows.ShadowLooper.shadowMainLooper().idleFor(java.time.Duration.ofMillis(25))
      delay(20)
    }
    val failState = vm2.liveInfoImages.value[failingItem.key]
    assertTrue(failState is LiveInfoImageState.Error)
    assertEquals("Blaze billing required", (failState as LiveInfoImageState.Error).message)
  }

  @Test
  fun `drxbot screen renders name, accepts prompt, and displays response`() {
    val client = FakeDrxGeminiClient()
    val aiVm = DrxAiViewModel(app, client)

    composeRule.setContent {
      CompositionLocalProvider(LocalStrings provides EnglishStrings) {
        DrxGameTurboTheme {
          DrxAetherBackground {
            DrxBotScreen(
              aiViewModel = aiVm,
              language = LanguageMode.ENGLISH,
              onBack = {},
            )
          }
        }
      }
    }

    composeRule.onNodeWithTag("drxbot_screen").assertIsDisplayed()
    composeRule.onAllNodesWithText("DRXBOT")[0].assertIsDisplayed()
    composeRule.onNodeWithTag("drxbot_input_field").performTextInput("Hello DRXBOT")
    composeRule.onNodeWithTag("drxbot_send_btn").performClick()

    composeRule.waitUntil(timeoutMillis = 3_000L) {
      aiVm.drxBotState.value.messages.any { it.role == DrxBotRole.MODEL }
    }
    composeRule.onNodeWithText("DRXBOT analyzing: Hello DRXBOT").assertIsDisplayed()
  }

  @Test
  fun `update news live info screen automatically generates AI feature images for updates`() {
    val client = FakeDrxGeminiClient()
    val aiVm = DrxAiViewModel(app, client)
    val updateVm = DrxUpdateViewModel(app)

    composeRule.setContent {
      CompositionLocalProvider(LocalStrings provides EnglishStrings) {
        DrxGameTurboTheme {
          DrxAetherBackground {
            UpdateNewsScreen(
              updateViewModel = updateVm,
              aiViewModel = aiVm,
              initialFilter = InfoLiveFilter.UPDATE_LOG,
              onBack = {},
            )
          }
        }
      }
    }

    composeRule.waitUntil(timeoutMillis = 5_000L) {
      aiVm.liveInfoImages.value["changelog_1.52.5"] is LiveInfoImageState.Ready
    }

    composeRule.onNodeWithTag("update_news_list")
      .performScrollToNode(hasTestTag("info_live_item_changelog_1.52.5"))
    composeRule.onNodeWithTag("info_live_ai_image_changelog_1.52.5", useUnmergedTree = true)
      .assertIsDisplayed()
  }
}
