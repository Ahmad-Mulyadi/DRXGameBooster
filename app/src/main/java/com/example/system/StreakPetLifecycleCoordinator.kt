package com.example.system

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.example.data.model.StreakPetCharacterId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class StreakPetOverlayVisibilityState {
  STOPPED,
  VISIBLE,
  HIDDEN_IN_GAME,
  HIDDEN_OTHER_APP,
  HIDDEN_SCREEN_OFF,
  HIDDEN_USER_MANUAL,
}

data class StreakPetOverlayState(
  val visibilityState: StreakPetOverlayVisibilityState = StreakPetOverlayVisibilityState.STOPPED,
  val isServiceRunning: Boolean = false,
  val isHostAppForeground: Boolean = false,
  val isHostAppDestroyed: Boolean = false,
  val isDrxGameActive: Boolean = false,
  val activeGamePackage: String? = null,
  val isOtherAppForeground: Boolean = false,
  val isScreenOff: Boolean = false,
  val isUserTemporarilyHidden: Boolean = false,
  val isPetEnabled: Boolean = true,
  val hasOverlayPermission: Boolean = false,
  val activeCharacter: StreakPetCharacterId = StreakPetCharacterId.KAELEN,
) {
  val shouldShowOverlayView: Boolean
    get() = visibilityState == StreakPetOverlayVisibilityState.VISIBLE
}

object StreakPetOverlayLifecycleEngine {
  fun evaluate(state: StreakPetOverlayState): StreakPetOverlayVisibilityState {
    if (!state.isPetEnabled || !state.hasOverlayPermission || state.isHostAppDestroyed) {
      return StreakPetOverlayVisibilityState.STOPPED
    }
    if (state.isScreenOff) {
      return StreakPetOverlayVisibilityState.HIDDEN_SCREEN_OFF
    }
    if (state.isDrxGameActive) {
      return StreakPetOverlayVisibilityState.HIDDEN_IN_GAME
    }
    if (state.isUserTemporarilyHidden) {
      return StreakPetOverlayVisibilityState.HIDDEN_USER_MANUAL
    }
    if (!state.isHostAppForeground || state.isOtherAppForeground) {
      return StreakPetOverlayVisibilityState.HIDDEN_OTHER_APP
    }
    return StreakPetOverlayVisibilityState.VISIBLE
  }
}

/**
 * Coordinates the Floating Streak Pet overlay lifecycle independently of FloatingSidebarService.
 * Strictly obeys:
 * - Visible only while DRXGameBooster is in foreground
 * - Auto-hides when launching or playing any game (never overlaps gameplay)
 * - Auto-hides when switching to another app or screen turns off
 * - Reappears when user returns to DRXGameBooster
 * - Stops cleanly when DRXGameBooster is closed
 */
object StreakPetLifecycleCoordinator {
  private val lock = Any()
  private val _state = MutableStateFlow(StreakPetOverlayState())
  val state: StateFlow<StreakPetOverlayState> = _state.asStateFlow()

  private fun updateState(transform: (StreakPetOverlayState) -> StreakPetOverlayState): StreakPetOverlayState {
    return synchronized(lock) {
      val intermediate = transform(_state.value)
      val evaluated = StreakPetOverlayLifecycleEngine.evaluate(intermediate)
      val finalState = intermediate.copy(visibilityState = evaluated)
      _state.value = finalState
      finalState
    }
  }

  fun onHostAppResumed(
    context: Context,
    petEnabled: Boolean,
    hasOverlayPermission: Boolean = canDrawOverlaySafe(context),
    endGameSessionIfAny: Boolean = false,
  ): StreakPetOverlayState {
    val updated =
      updateState { prev ->
        prev.copy(
          isHostAppForeground = true,
          isHostAppDestroyed = false,
          isOtherAppForeground = false,
          isDrxGameActive = if (endGameSessionIfAny) false else prev.isDrxGameActive,
          activeGamePackage = if (endGameSessionIfAny) null else prev.activeGamePackage,
          isPetEnabled = petEnabled,
          hasOverlayPermission = hasOverlayPermission,
        )
      }
    syncServiceWithState(context, updated)
    return updated
  }

  fun onHostAppBackgrounded(
    context: Context,
    detectedForegroundPkg: String? = null,
    isGamePkg: Boolean = false,
  ): StreakPetOverlayState {
    val updated =
      updateState { prev ->
        val isGame = prev.isDrxGameActive || isGamePkg
        val otherApp = !isGame && (detectedForegroundPkg != context.packageName)
        prev.copy(
          isHostAppForeground = false,
          isDrxGameActive = isGame,
          isOtherAppForeground = otherApp,
        )
      }
    syncServiceWithState(context, updated)
    return updated
  }

  fun onDrxGameLaunched(
    context: Context,
    packageName: String,
  ): StreakPetOverlayState {
    val updated =
      updateState { prev ->
        prev.copy(
          isHostAppForeground = false,
          isDrxGameActive = true,
          activeGamePackage = packageName,
          isOtherAppForeground = false,
        )
      }
    syncServiceWithState(context, updated)
    return updated
  }

  fun onDrxGameEnded(
    context: Context,
    isHostInForeground: Boolean,
  ): StreakPetOverlayState {
    val updated =
      updateState { prev ->
        prev.copy(
          isDrxGameActive = false,
          activeGamePackage = null,
          isHostAppForeground = isHostInForeground,
          isOtherAppForeground = !isHostInForeground,
        )
      }
    syncServiceWithState(context, updated)
    return updated
  }

  fun onForegroundAppChanged(
    context: Context,
    foregroundPackage: String?,
    isGame: Boolean,
  ): StreakPetOverlayState {
    val isOwnApp = foregroundPackage == context.packageName
    val updated =
      updateState { prev ->
        when {
          isOwnApp ->
            prev.copy(
              isHostAppForeground = true,
              isHostAppDestroyed = false,
              isDrxGameActive = false,
              activeGamePackage = null,
              isOtherAppForeground = false,
            )
          isGame ->
            prev.copy(
              isHostAppForeground = false,
              isDrxGameActive = true,
              activeGamePackage = foregroundPackage ?: prev.activeGamePackage,
              isOtherAppForeground = false,
            )
          else ->
            prev.copy(
              isHostAppForeground = false,
              isOtherAppForeground = true,
            )
        }
      }
    syncServiceWithState(context, updated)
    return updated
  }

  fun onScreenStateChanged(
    context: Context,
    screenOn: Boolean,
  ): StreakPetOverlayState {
    val updated = updateState { it.copy(isScreenOff = !screenOn) }
    syncServiceWithState(context, updated)
    return updated
  }

  fun setUserTemporarilyHidden(
    context: Context,
    hidden: Boolean,
  ): StreakPetOverlayState {
    val updated = updateState { it.copy(isUserTemporarilyHidden = hidden) }
    syncServiceWithState(context, updated)
    return updated
  }

  fun updatePreferences(
    context: Context,
    petEnabled: Boolean,
    hasOverlayPermission: Boolean = canDrawOverlaySafe(context),
  ): StreakPetOverlayState {
    val updated =
      updateState { prev ->
        prev.copy(
          isPetEnabled = petEnabled,
          hasOverlayPermission = hasOverlayPermission,
          isUserTemporarilyHidden = if (petEnabled) false else prev.isUserTemporarilyHidden,
        )
      }
    syncServiceWithState(context, updated)
    return updated
  }

  fun onHostAppDestroyed(context: Context): StreakPetOverlayState {
    val updated =
      updateState { prev ->
        prev.copy(
          isHostAppForeground = false,
          isHostAppDestroyed = true,
          isDrxGameActive = false,
          activeGamePackage = null,
        )
      }
    syncServiceWithState(context, updated)
    return updated
  }

  fun markServiceRunning(running: Boolean) {
    synchronized(lock) {
      _state.value = _state.value.copy(isServiceRunning = running)
    }
  }

  fun resetForTests() {
    synchronized(lock) {
      _state.value = StreakPetOverlayState()
    }
  }

  private fun canDrawOverlaySafe(context: Context): Boolean =
    runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)

  private fun syncServiceWithState(context: Context, state: StreakPetOverlayState) {
    val appCtx = context.applicationContext ?: return
    if (state.visibilityState == StreakPetOverlayVisibilityState.STOPPED) {
      if (state.isServiceRunning || FloatingStreakPetService.isRunning) {
        val stopIntent =
          Intent(appCtx, FloatingStreakPetService::class.java).apply {
            action = FloatingStreakPetService.ACTION_STOP_PET
          }
        runCatching { appCtx.stopService(stopIntent) }
      }
      return
    }

    val targetAction =
      if (state.visibilityState == StreakPetOverlayVisibilityState.VISIBLE) {
        FloatingStreakPetService.ACTION_SHOW_PET
      } else {
        FloatingStreakPetService.ACTION_HIDE_PET
      }

    if (targetAction == FloatingStreakPetService.ACTION_SHOW_PET || FloatingStreakPetService.isRunning) {
      val intent =
        Intent(appCtx, FloatingStreakPetService::class.java).apply {
          action = targetAction
        }
      runCatching { appCtx.startService(intent) }
    }
  }
}
