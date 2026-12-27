package com.example.system

import android.os.SystemClock
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SmartFloatingSessionState {
  INACTIVE,
  GAME_ACTIVE,
  TEMPORARILY_BACKGROUND,
  SESSION_ENDED,
}

enum class SessionDisplayPhase {
  INACTIVE,
  GAME_ACTIVE,
  GAME_TEMPORARILY_BACKGROUND,
  GAME_SESSION_ENDING,
  GAME_SESSION_FINISHED,
  UNKNOWN,
}

enum class ForegroundCategory {
  GAME,
  LAUNCHER,
  TRANSIENT_SYSTEM_UI,
  OWN_APP,
  OTHER_APP,
  UNKNOWN,
}

data class SmartFloatingSessionSnapshot(
  val state: SmartFloatingSessionState = SmartFloatingSessionState.INACTIVE,
  val gamePackage: String? = null,
  val gameName: String? = null,
  val sessionId: String? = null,
  val sessionStartElapsedMs: Long = 0L,
  val sessionStartWallMs: Long = 0L,
  val activeAccumulatedMs: Long = 0L,
  val activeSegmentStartElapsedMs: Long = 0L,
  val pauseStartedElapsedMs: Long = 0L,
  val graceDurationMs: Long = SmartFloatingSessionEngine.DEFAULT_GRACE_DURATION_MS,
  val graceRemainingMs: Long = SmartFloatingSessionEngine.DEFAULT_GRACE_DURATION_MS,
  val pauseReason: String = "",
  val endReason: String = "",
  val isScreenOff: Boolean = false,
  val isTransientSystemUi: Boolean = false,
  val manualOverlayPeekInSession: Boolean = false,
  val lastForegroundPackage: String? = null,
  val lastForegroundCategory: ForegroundCategory = ForegroundCategory.UNKNOWN,
  val lastUpdatedElapsedMs: Long = 0L,
  val activeFloatingAppPackage: String? = null,
  val floatingAppGraceDeadlineElapsedMs: Long = 0L,
) {
  val hasLiveSession: Boolean
    get() = state == SmartFloatingSessionState.GAME_ACTIVE ||
      state == SmartFloatingSessionState.TEMPORARILY_BACKGROUND

  val shouldShowOverlay: Boolean
    get() =
      when {
        isScreenOff -> false
        state == SmartFloatingSessionState.GAME_ACTIVE -> !isTransientSystemUi
        state == SmartFloatingSessionState.TEMPORARILY_BACKGROUND -> manualOverlayPeekInSession
        else -> false
      }

  fun computeActiveElapsedSeconds(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long {
    val runningDelta =
      if (state == SmartFloatingSessionState.GAME_ACTIVE && !isScreenOff && activeSegmentStartElapsedMs > 0L) {
        (nowElapsedMs - activeSegmentStartElapsedMs).coerceAtLeast(0L)
      } else {
        0L
      }
    return ((activeAccumulatedMs + runningDelta) / 1000L).coerceAtLeast(0L)
  }

  fun computeGraceRemainingMs(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long {
    if (state != SmartFloatingSessionState.TEMPORARILY_BACKGROUND || pauseStartedElapsedMs <= 0L) {
      return graceRemainingMs.coerceIn(0L, graceDurationMs)
    }
    return (graceDurationMs - (nowElapsedMs - pauseStartedElapsedMs)).coerceIn(0L, graceDurationMs)
  }

  fun resolveDisplayPhase(nowElapsedMs: Long = SystemClock.elapsedRealtime()): SessionDisplayPhase {
    return when (state) {
      SmartFloatingSessionState.INACTIVE -> SessionDisplayPhase.INACTIVE
      SmartFloatingSessionState.SESSION_ENDED -> SessionDisplayPhase.GAME_SESSION_FINISHED
      SmartFloatingSessionState.GAME_ACTIVE ->
        if (lastForegroundCategory == ForegroundCategory.UNKNOWN) SessionDisplayPhase.UNKNOWN
        else SessionDisplayPhase.GAME_ACTIVE
      SmartFloatingSessionState.TEMPORARILY_BACKGROUND -> {
        if (lastForegroundCategory == ForegroundCategory.UNKNOWN) {
          SessionDisplayPhase.UNKNOWN
        } else {
          val remMs = computeGraceRemainingMs(nowElapsedMs)
          if (remMs <= SmartFloatingSessionEngine.SESSION_ENDING_THRESHOLD_MS) {
            SessionDisplayPhase.GAME_SESSION_ENDING
          } else {
            SessionDisplayPhase.GAME_TEMPORARILY_BACKGROUND
          }
        }
      }
    }
  }

  fun formatDisplayPhaseBanner(
    nowElapsedMs: Long = SystemClock.elapsedRealtime(),
    isIndo: Boolean = false,
  ): String {
    return when (resolveDisplayPhase(nowElapsedMs)) {
      SessionDisplayPhase.GAME_ACTIVE -> formatStatusBanner(nowElapsedMs, isIndo)
      SessionDisplayPhase.GAME_TEMPORARILY_BACKGROUND -> {
        val remSec = ((computeGraceRemainingMs(nowElapsedMs) + 999L) / 1000L).coerceAtLeast(0L)
        val mm = remSec / 60L
        val ss = remSec % 60L
        if (isIndo) {
          String.format(Locale.US, "GAME DI LATAR BELAKANG — %02d:%02d", mm, ss)
        } else {
          String.format(Locale.US, "GAME TEMPORARILY BACKGROUND — %02d:%02d", mm, ss)
        }
      }
      SessionDisplayPhase.GAME_SESSION_ENDING -> {
        val remSec = ((computeGraceRemainingMs(nowElapsedMs) + 999L) / 1000L).coerceAtLeast(0L)
        if (isIndo) {
          String.format(Locale.US, "SESI SEGERA BERAKHIR — %02ddtk", remSec)
        } else {
          String.format(Locale.US, "GAME SESSION ENDING — %02ds", remSec)
        }
      }
      SessionDisplayPhase.GAME_SESSION_FINISHED ->
        if (isIndo) "SESI GAME SELESAI" else "GAME SESSION FINISHED"
      SessionDisplayPhase.UNKNOWN ->
        if (isIndo) "TIDAK DIKETAHUI — MENAHAN SESI" else "UNKNOWN — HOLDING SESSION"
      SessionDisplayPhase.INACTIVE ->
        if (isIndo) "TIDAK AKTIF" else "INACTIVE"
    }
  }

  fun formatStatusBanner(nowElapsedMs: Long = SystemClock.elapsedRealtime(), isIndo: Boolean = false): String {
    return when (state) {
      SmartFloatingSessionState.GAME_ACTIVE -> {
        val secs = computeActiveElapsedSeconds(nowElapsedMs)
        val mm = secs / 60L
        val ss = secs % 60L
        val prefix = if (isIndo) "GAME AKTIF" else "GAME ACTIVE"
        String.format(Locale.US, "%s — %02d:%02d", prefix, mm, ss)
      }
      SmartFloatingSessionState.TEMPORARILY_BACKGROUND -> {
        val remSec = ((computeGraceRemainingMs(nowElapsedMs) + 999L) / 1000L).coerceAtLeast(0L)
        val mm = remSec / 60L
        val ss = remSec % 60L
        if (isIndo) {
          String.format(Locale.US, "SESI JEDA — %02d:%02d TERSISA", mm, ss)
        } else {
          String.format(Locale.US, "SESSION PAUSED — %02d:%02d LEFT", mm, ss)
        }
      }
      SmartFloatingSessionState.SESSION_ENDED -> if (isIndo) "SESI SELESAI" else "SESSION ENDED"
      SmartFloatingSessionState.INACTIVE -> if (isIndo) "TIDAK AKTIF" else "INACTIVE"
    }
  }
}

object SmartFloatingSessionEngine {
  const val DEFAULT_GRACE_DURATION_MS: Long = 90_000L
  const val SESSION_ENDING_THRESHOLD_MS: Long = 15_000L
  private const val LAUNCH_INITIAL_GRACE_MS: Long = 6_000L

  fun startSession(
    current: SmartFloatingSessionSnapshot,
    gamePackage: String,
    gameName: String,
    elapsedMs: Long,
    wallMs: Long,
    graceDurationMs: Long = DEFAULT_GRACE_DURATION_MS,
  ): SmartFloatingSessionSnapshot {
    val normalizedPkg = gamePackage.trim()
    require(normalizedPkg.isNotEmpty()) { "gamePackage cannot be empty" }
    val resolvedName = gameName.trim().ifEmpty { normalizedPkg.substringAfterLast('.') }

    if (current.hasLiveSession && current.gamePackage == normalizedPkg) {
      // Returning to same active session seamlessly preserves accumulated timer & identity
      val banked =
        if (current.state == SmartFloatingSessionState.GAME_ACTIVE && current.activeSegmentStartElapsedMs > 0L) {
          current.activeAccumulatedMs + (elapsedMs - current.activeSegmentStartElapsedMs).coerceAtLeast(0L)
        } else {
          current.activeAccumulatedMs
        }
      return current.copy(
        state = SmartFloatingSessionState.GAME_ACTIVE,
        gameName = resolvedName,
        activeAccumulatedMs = banked,
        activeSegmentStartElapsedMs = elapsedMs,
        pauseStartedElapsedMs = 0L,
        graceRemainingMs = graceDurationMs,
        pauseReason = "",
        endReason = "",
        isScreenOff = false,
        isTransientSystemUi = false,
        manualOverlayPeekInSession = false,
        lastForegroundPackage = normalizedPkg,
        lastForegroundCategory = ForegroundCategory.GAME,
        lastUpdatedElapsedMs = elapsedMs,
        activeFloatingAppPackage = null,
        floatingAppGraceDeadlineElapsedMs = 0L,
      )
    }

    return SmartFloatingSessionSnapshot(
      state = SmartFloatingSessionState.GAME_ACTIVE,
      gamePackage = normalizedPkg,
      gameName = resolvedName,
      sessionId = "${normalizedPkg}_${wallMs}",
      sessionStartElapsedMs = elapsedMs,
      sessionStartWallMs = wallMs,
      activeAccumulatedMs = 0L,
      activeSegmentStartElapsedMs = elapsedMs,
      pauseStartedElapsedMs = 0L,
      graceDurationMs = graceDurationMs,
      graceRemainingMs = graceDurationMs,
      pauseReason = "",
      endReason = "",
      isScreenOff = false,
      isTransientSystemUi = false,
      manualOverlayPeekInSession = false,
      lastForegroundPackage = normalizedPkg,
      lastForegroundCategory = ForegroundCategory.GAME,
      lastUpdatedElapsedMs = elapsedMs,
    )
  }

  fun onScreenStateChanged(
    current: SmartFloatingSessionSnapshot,
    screenOn: Boolean,
    elapsedMs: Long,
  ): SmartFloatingSessionSnapshot {
    if (!current.hasLiveSession) return current
    if (!screenOn) {
      val banked =
        if (current.state == SmartFloatingSessionState.GAME_ACTIVE && current.activeSegmentStartElapsedMs > 0L) {
          current.activeAccumulatedMs + (elapsedMs - current.activeSegmentStartElapsedMs).coerceAtLeast(0L)
        } else {
          current.activeAccumulatedMs
        }
      return current.copy(
        activeAccumulatedMs = banked,
        activeSegmentStartElapsedMs = 0L,
        isScreenOff = true,
        manualOverlayPeekInSession = false,
        lastUpdatedElapsedMs = elapsedMs,
      )
    }
    return current.copy(
      isScreenOff = false,
      activeSegmentStartElapsedMs =
        if (current.state == SmartFloatingSessionState.GAME_ACTIVE) elapsedMs else current.activeSegmentStartElapsedMs,
      lastUpdatedElapsedMs = elapsedMs,
    )
  }

  fun onTransientSystemUiChanged(
    current: SmartFloatingSessionSnapshot,
    inTransientSystemUi: Boolean,
    foregroundPackage: String?,
    elapsedMs: Long,
  ): SmartFloatingSessionSnapshot {
    if (!current.hasLiveSession) return current
    if (current.state == SmartFloatingSessionState.GAME_ACTIVE) {
      return current.copy(
        isTransientSystemUi = inTransientSystemUi,
        lastForegroundPackage = foregroundPackage ?: current.lastForegroundPackage,
        lastForegroundCategory = if (inTransientSystemUi) ForegroundCategory.TRANSIENT_SYSTEM_UI else ForegroundCategory.GAME,
        lastUpdatedElapsedMs = elapsedMs,
      )
    }
    return current.copy(
      isTransientSystemUi = inTransientSystemUi,
      lastUpdatedElapsedMs = elapsedMs,
    )
  }

  fun onForegroundObserved(
    current: SmartFloatingSessionSnapshot,
    foregroundPackage: String?,
    category: ForegroundCategory,
    screenOn: Boolean,
    elapsedMs: Long,
    isTargetGamePackage: (String) -> Boolean = { pkg ->
      current.gamePackage != null && pkg == current.gamePackage
    },
  ): SmartFloatingSessionSnapshot {
    if (!current.hasLiveSession) return current
    if (!screenOn) {
      return onScreenStateChanged(current, screenOn = false, elapsedMs = elapsedMs)
    }

    val fg = foregroundPackage?.trim()?.takeIf { it.isNotEmpty() }

    // 1. Transient SystemUI (notification shade, quick settings, volume, permission/IME/consent):
    // NEVER drop session or start 90s exit timer; simply hold state and hide cleanly while shade covers screen.
    if (category == ForegroundCategory.TRANSIENT_SYSTEM_UI) {
      return current.copy(
        isScreenOff = false,
        isTransientSystemUi = true,
        lastForegroundPackage = fg,
        lastForegroundCategory = category,
        lastUpdatedElapsedMs = elapsedMs,
      )
    }

    // 2. Unknown / null reading while UsageEvents has no fresh delta yet: hold current state safely.
    if (fg == null || category == ForegroundCategory.UNKNOWN) {
      return tick(current, elapsedMs)
    }

    // 3. Target game (or recognized tracked game) in foreground -> seamlessly ACTIVE!
    if (category == ForegroundCategory.GAME || isTargetGamePackage(fg)) {
      val resumedPkg = fg
      val banked =
        if (current.state == SmartFloatingSessionState.GAME_ACTIVE && current.activeSegmentStartElapsedMs > 0L) {
          current.activeAccumulatedMs + (elapsedMs - current.activeSegmentStartElapsedMs).coerceAtLeast(0L)
        } else {
          current.activeAccumulatedMs
        }
      return current.copy(
        state = SmartFloatingSessionState.GAME_ACTIVE,
        gamePackage = current.gamePackage ?: resumedPkg,
        activeAccumulatedMs = banked,
        activeSegmentStartElapsedMs = elapsedMs,
        pauseStartedElapsedMs = 0L,
        graceRemainingMs = current.graceDurationMs,
        pauseReason = "",
        isScreenOff = false,
        isTransientSystemUi = false,
        manualOverlayPeekInSession = false,
        lastForegroundPackage = resumedPkg,
        lastForegroundCategory = ForegroundCategory.GAME,
        lastUpdatedElapsedMs = elapsedMs,
        activeFloatingAppPackage = null,
        floatingAppGraceDeadlineElapsedMs = 0L,
      )
    }

    // 3b. Floating app explicitly launched from DRX Floating HUD (e.g., WhatsApp / Browser):
    // Keep HUD visible & pause 90s exit countdown while user stays in that floating app.
    val exemptFloatingPkg = current.activeFloatingAppPackage
    if (exemptFloatingPkg != null) {
      if (fg == exemptFloatingPkg) {
        return current.copy(
          state = SmartFloatingSessionState.GAME_ACTIVE,
          pauseStartedElapsedMs = 0L,
          graceRemainingMs = current.graceDurationMs,
          pauseReason = "",
          isScreenOff = false,
          isTransientSystemUi = false,
          lastForegroundPackage = fg,
          lastForegroundCategory = category,
          lastUpdatedElapsedMs = elapsedMs,
        )
      }
      if (elapsedMs <= current.floatingAppGraceDeadlineElapsedMs &&
        (category == ForegroundCategory.OWN_APP || category == ForegroundCategory.LAUNCHER)
      ) {
        return current.copy(
          state = SmartFloatingSessionState.GAME_ACTIVE,
          isScreenOff = false,
          isTransientSystemUi = false,
          lastUpdatedElapsedMs = elapsedMs,
        )
      }
    }

    // 4. Right after launching a game (first 6s), launcher transition events may lag slightly.
    // Don't prematurely bounce to background during initial Activity launch handoff.
    if (
      current.state == SmartFloatingSessionState.GAME_ACTIVE &&
      current.sessionStartElapsedMs > 0L &&
      (elapsedMs - current.sessionStartElapsedMs) in 0L..LAUNCH_INITIAL_GRACE_MS &&
      (category == ForegroundCategory.OWN_APP || category == ForegroundCategory.LAUNCHER)
    ) {
      return current.copy(
        isScreenOff = false,
        isTransientSystemUi = false,
        lastUpdatedElapsedMs = elapsedMs,
      )
    }

    // 5. Switched to external non-game app, Home Launcher, or DRX MainActivity:
    // Transition to TEMPORARILY_BACKGROUND, hide HUD immediately, and advance monotonic 90s countdown.
    val clearedFloating =
      if (current.activeFloatingAppPackage != null) {
        current.copy(activeFloatingAppPackage = null, floatingAppGraceDeadlineElapsedMs = 0L)
      } else {
        current
      }
    val reasonLabel =
      when (category) {
        ForegroundCategory.LAUNCHER -> "home_launcher"
        ForegroundCategory.OWN_APP -> "drx_app_foreground"
        else -> fg
      }
    return moveOrAdvanceBackground(
      current = clearedFloating,
      reason = reasonLabel,
      foregroundPackage = fg,
      category = category,
      elapsedMs = elapsedMs,
    )
  }

  private fun moveOrAdvanceBackground(
    current: SmartFloatingSessionSnapshot,
    reason: String,
    foregroundPackage: String?,
    category: ForegroundCategory,
    elapsedMs: Long,
  ): SmartFloatingSessionSnapshot {
    if (current.state == SmartFloatingSessionState.GAME_ACTIVE) {
      val banked =
        if (current.activeSegmentStartElapsedMs > 0L) {
          current.activeAccumulatedMs + (elapsedMs - current.activeSegmentStartElapsedMs).coerceAtLeast(0L)
        } else {
          current.activeAccumulatedMs
        }
      return current.copy(
        state = SmartFloatingSessionState.TEMPORARILY_BACKGROUND,
        activeAccumulatedMs = banked,
        activeSegmentStartElapsedMs = 0L,
        pauseStartedElapsedMs = elapsedMs,
        graceRemainingMs = current.graceDurationMs,
        pauseReason = reason,
        isScreenOff = false,
        isTransientSystemUi = false,
        manualOverlayPeekInSession = false,
        lastForegroundPackage = foregroundPackage,
        lastForegroundCategory = category,
        lastUpdatedElapsedMs = elapsedMs,
      )
    }

    val pauseStart = if (current.pauseStartedElapsedMs > 0L) current.pauseStartedElapsedMs else elapsedMs
    val elapsedPause = (elapsedMs - pauseStart).coerceAtLeast(0L)
    val remaining = (current.graceDurationMs - elapsedPause).coerceAtLeast(0L)
    if (remaining <= 0L) {
      return current.copy(
        state = SmartFloatingSessionState.SESSION_ENDED,
        pauseStartedElapsedMs = pauseStart,
        graceRemainingMs = 0L,
        endReason = "grace_timeout_90s ($reason)",
        isScreenOff = false,
        isTransientSystemUi = false,
        manualOverlayPeekInSession = false,
        lastForegroundPackage = foregroundPackage ?: current.lastForegroundPackage,
        lastForegroundCategory = category,
        lastUpdatedElapsedMs = elapsedMs,
      )
    }
    return current.copy(
      state = SmartFloatingSessionState.TEMPORARILY_BACKGROUND,
      pauseStartedElapsedMs = pauseStart,
      graceRemainingMs = remaining,
      pauseReason = if (reason.isNotBlank()) reason else current.pauseReason,
      isScreenOff = false,
      isTransientSystemUi = false,
      lastForegroundPackage = foregroundPackage ?: current.lastForegroundPackage,
      lastForegroundCategory = category,
      lastUpdatedElapsedMs = elapsedMs,
    )
  }

  fun tick(
    current: SmartFloatingSessionSnapshot,
    elapsedMs: Long,
  ): SmartFloatingSessionSnapshot {
    if (!current.hasLiveSession) return current
    if (current.isScreenOff) return current

    if (current.state == SmartFloatingSessionState.TEMPORARILY_BACKGROUND) {
      val pauseStart = if (current.pauseStartedElapsedMs > 0L) current.pauseStartedElapsedMs else elapsedMs
      val remaining = (current.graceDurationMs - (elapsedMs - pauseStart).coerceAtLeast(0L)).coerceAtLeast(0L)
      if (remaining <= 0L) {
        return current.copy(
          state = SmartFloatingSessionState.SESSION_ENDED,
          pauseStartedElapsedMs = pauseStart,
          graceRemainingMs = 0L,
          endReason = "grace_timeout_90s (${current.pauseReason.ifBlank { "background" }})",
          manualOverlayPeekInSession = false,
          lastUpdatedElapsedMs = elapsedMs,
        )
      }
      return current.copy(
        pauseStartedElapsedMs = pauseStart,
        graceRemainingMs = remaining,
        lastUpdatedElapsedMs = elapsedMs,
      )
    }
    return current.copy(lastUpdatedElapsedMs = elapsedMs)
  }

  fun setManualPeek(
    current: SmartFloatingSessionSnapshot,
    peek: Boolean,
    elapsedMs: Long,
  ): SmartFloatingSessionSnapshot {
    if (!current.hasLiveSession) return current
    return current.copy(
      manualOverlayPeekInSession = peek,
      lastUpdatedElapsedMs = elapsedMs,
    )
  }

  fun endSession(
    current: SmartFloatingSessionSnapshot,
    reason: String,
    elapsedMs: Long,
  ): SmartFloatingSessionSnapshot {
    if (current.state == SmartFloatingSessionState.INACTIVE) return current
    val banked =
      if (current.state == SmartFloatingSessionState.GAME_ACTIVE && current.activeSegmentStartElapsedMs > 0L) {
        current.activeAccumulatedMs + (elapsedMs - current.activeSegmentStartElapsedMs).coerceAtLeast(0L)
      } else {
        current.activeAccumulatedMs
      }
    return current.copy(
      state = SmartFloatingSessionState.SESSION_ENDED,
      activeAccumulatedMs = banked,
      activeSegmentStartElapsedMs = 0L,
      graceRemainingMs = 0L,
      endReason = reason,
      isTransientSystemUi = false,
      manualOverlayPeekInSession = false,
      lastUpdatedElapsedMs = elapsedMs,
    )
  }

  fun markFloatingAppLaunched(
    current: SmartFloatingSessionSnapshot,
    floatingPackage: String,
    elapsedMs: Long,
    handoffGraceMs: Long = 8_000L,
  ): SmartFloatingSessionSnapshot {
    val normalized = floatingPackage.trim()
    if (!current.hasLiveSession || normalized.isEmpty()) return current
    return current.copy(
      state = SmartFloatingSessionState.GAME_ACTIVE,
      pauseStartedElapsedMs = 0L,
      graceRemainingMs = current.graceDurationMs,
      pauseReason = "",
      isScreenOff = false,
      isTransientSystemUi = false,
      activeFloatingAppPackage = normalized,
      floatingAppGraceDeadlineElapsedMs = elapsedMs + handoffGraceMs.coerceAtLeast(1_000L),
      lastUpdatedElapsedMs = elapsedMs,
    )
  }

  fun clearFloatingAppContext(
    current: SmartFloatingSessionSnapshot,
    elapsedMs: Long,
  ): SmartFloatingSessionSnapshot {
    if (current.activeFloatingAppPackage == null) return current
    return current.copy(
      activeFloatingAppPackage = null,
      floatingAppGraceDeadlineElapsedMs = 0L,
      lastUpdatedElapsedMs = elapsedMs,
    )
  }

  fun resetToInactive(): SmartFloatingSessionSnapshot = SmartFloatingSessionSnapshot()
}

object SmartFloatingSessionManager {
  private val lock = Any()
  private val _state = MutableStateFlow(SmartFloatingSessionSnapshot())
  val state: StateFlow<SmartFloatingSessionSnapshot> = _state.asStateFlow()

  fun current(): SmartFloatingSessionSnapshot = _state.value

  fun startSession(
    gamePackage: String,
    gameName: String,
    elapsedMs: Long = SystemClock.elapsedRealtime(),
    wallMs: Long = System.currentTimeMillis(),
    graceDurationMs: Long = SmartFloatingSessionEngine.DEFAULT_GRACE_DURATION_MS,
  ): SmartFloatingSessionSnapshot {
    val updated: SmartFloatingSessionSnapshot
    val prev: SmartFloatingSessionSnapshot
    synchronized(lock) {
      prev = _state.value
      updated =
        SmartFloatingSessionEngine.startSession(
          current = prev,
          gamePackage = gamePackage,
          gameName = gameName,
          elapsedMs = elapsedMs,
          wallMs = wallMs,
          graceDurationMs = graceDurationMs,
        )
      _state.value = updated
    }
    logTransitionIfNeeded(prev, updated, "startSession($gamePackage)")
    return updated
  }

  fun onForegroundObserved(
    foregroundPackage: String?,
    category: ForegroundCategory,
    screenOn: Boolean,
    elapsedMs: Long = SystemClock.elapsedRealtime(),
    isTargetGamePackage: (String) -> Boolean = { pkg ->
      _state.value.gamePackage != null && pkg == _state.value.gamePackage
    },
  ): SmartFloatingSessionSnapshot {
    val prev: SmartFloatingSessionSnapshot
    val updated: SmartFloatingSessionSnapshot
    synchronized(lock) {
      prev = _state.value
      updated =
        SmartFloatingSessionEngine.onForegroundObserved(
          current = prev,
          foregroundPackage = foregroundPackage,
          category = category,
          screenOn = screenOn,
          elapsedMs = elapsedMs,
          isTargetGamePackage = isTargetGamePackage,
        )
      _state.value = updated
    }
    logTransitionIfNeeded(prev, updated, "foreground=${foregroundPackage ?: "null"} ($category)")
    return updated
  }

  fun onScreenStateChanged(
    screenOn: Boolean,
    elapsedMs: Long = SystemClock.elapsedRealtime(),
  ): SmartFloatingSessionSnapshot {
    val prev: SmartFloatingSessionSnapshot
    val updated: SmartFloatingSessionSnapshot
    synchronized(lock) {
      prev = _state.value
      updated = SmartFloatingSessionEngine.onScreenStateChanged(prev, screenOn, elapsedMs)
      _state.value = updated
    }
    if (prev.isScreenOff != updated.isScreenOff) {
      FloatingOverlayStatusTracker.logDiagnostic(
        category = FloatingDiagnosticCategory.SCREEN_LIFECYCLE,
        summary = if (screenOn) "Screen ON / Unlocked" else "Screen OFF / Locked",
        detail = updated.formatStatusBanner(elapsedMs),
        gamePackage = updated.gamePackage,
        sessionState = updated.state.name,
      )
    }
    return updated
  }

  fun tick(elapsedMs: Long = SystemClock.elapsedRealtime()): SmartFloatingSessionSnapshot {
    val prev: SmartFloatingSessionSnapshot
    val updated: SmartFloatingSessionSnapshot
    synchronized(lock) {
      prev = _state.value
      updated = SmartFloatingSessionEngine.tick(prev, elapsedMs)
      _state.value = updated
    }
    logTransitionIfNeeded(prev, updated, "grace_timer_tick")
    return updated
  }

  fun setManualPeek(
    peek: Boolean,
    elapsedMs: Long = SystemClock.elapsedRealtime(),
  ): SmartFloatingSessionSnapshot {
    synchronized(lock) {
      val updated = SmartFloatingSessionEngine.setManualPeek(_state.value, peek, elapsedMs)
      _state.value = updated
      return updated
    }
  }

  fun endSession(
    reason: String,
    elapsedMs: Long = SystemClock.elapsedRealtime(),
  ): SmartFloatingSessionSnapshot {
    val prev: SmartFloatingSessionSnapshot
    val updated: SmartFloatingSessionSnapshot
    synchronized(lock) {
      prev = _state.value
      updated = SmartFloatingSessionEngine.endSession(prev, reason, elapsedMs)
      _state.value = updated
    }
    logTransitionIfNeeded(prev, updated, reason)
    return updated
  }

  fun markFloatingAppLaunched(
    floatingPackage: String,
    elapsedMs: Long = SystemClock.elapsedRealtime(),
  ): SmartFloatingSessionSnapshot {
    val prev: SmartFloatingSessionSnapshot
    val updated: SmartFloatingSessionSnapshot
    synchronized(lock) {
      prev = _state.value
      updated = SmartFloatingSessionEngine.markFloatingAppLaunched(prev, floatingPackage, elapsedMs)
      _state.value = updated
    }
    if (updated.activeFloatingAppPackage != null) {
      FloatingOverlayStatusTracker.logDiagnostic(
        category = FloatingDiagnosticCategory.OVERLAY_VISIBILITY,
        summary = "Floating app launched from HUD ($floatingPackage) — keeping HUD active",
        gamePackage = updated.gamePackage,
        sessionState = updated.state.name,
      )
    }
    return updated
  }

  fun clearFloatingAppContext(
    elapsedMs: Long = SystemClock.elapsedRealtime(),
  ): SmartFloatingSessionSnapshot {
    synchronized(lock) {
      val updated = SmartFloatingSessionEngine.clearFloatingAppContext(_state.value, elapsedMs)
      _state.value = updated
      return updated
    }
  }

  fun resetToInactive(): SmartFloatingSessionSnapshot {
    synchronized(lock) {
      val reset = SmartFloatingSessionEngine.resetToInactive()
      _state.value = reset
      return reset
    }
  }

  fun resetForTests() {
    resetToInactive()
  }

  private fun logTransitionIfNeeded(
    prev: SmartFloatingSessionSnapshot,
    next: SmartFloatingSessionSnapshot,
    trigger: String,
  ) {
    if (prev.state != next.state || prev.gamePackage != next.gamePackage) {
      val cat =
        when (next.state) {
          SmartFloatingSessionState.GAME_ACTIVE,
          SmartFloatingSessionState.SESSION_ENDED -> FloatingDiagnosticCategory.SESSION
          else -> FloatingDiagnosticCategory.STATE_TRANSITION
        }
      FloatingOverlayStatusTracker.logDiagnostic(
        category = cat,
        summary = "Session ${prev.state.name} -> ${next.state.name}",
        detail = "$trigger | game=${next.gamePackage ?: "-"}",
        gamePackage = next.gamePackage,
        sessionState = next.state.name,
      )
    }
  }
}
