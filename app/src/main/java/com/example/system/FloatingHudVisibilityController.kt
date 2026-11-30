package com.example.system

enum class HudVisibilityDecision {
  SHOW_HUD,
  KEEP_HOLD,
  HIDE_HUD,
  STOP_PERMISSION_REVOKED,
}

data class HudVisibilityInput(
  val hasOverlayPermission: Boolean,
  val floatingSidebarEnabled: Boolean,
  val floatingAutoGameControlEnabled: Boolean,
  val floatingAutoCloseOnExit: Boolean,
  val foregroundPackage: String?,
  val ownPackage: String,
  val knownGamePackages: Set<String>,
  val activeLaunchedGamePackage: String? = null,
  val launchedAtMs: Long = 0L,
  val nowMs: Long = System.currentTimeMillis(),
  val hasUsageAccess: Boolean = true,
)

object FloatingHudVisibilityController {

  private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
  private const val LAUNCH_GRACE_MS = 4_500L

  fun evaluate(input: HudVisibilityInput): HudVisibilityDecision {
    if (!input.hasOverlayPermission) {
      return HudVisibilityDecision.STOP_PERMISSION_REVOKED
    }
    if (!input.floatingSidebarEnabled) {
      return HudVisibilityDecision.HIDE_HUD
    }

    val fg = input.foregroundPackage?.trim()?.takeIf { it.isNotEmpty() }
    if (fg == SYSTEM_UI_PACKAGE) {
      return HudVisibilityDecision.KEEP_HOLD
    }

    val inLaunchGrace =
      !input.activeLaunchedGamePackage.isNullOrBlank() &&
        input.launchedAtMs > 0L &&
        (input.nowMs - input.launchedAtMs) in 0L..LAUNCH_GRACE_MS

    if (fg == null) {
      return when {
        inLaunchGrace -> HudVisibilityDecision.KEEP_HOLD
        !input.floatingAutoGameControlEnabled || !input.hasUsageAccess -> HudVisibilityDecision.SHOW_HUD
        else -> HudVisibilityDecision.KEEP_HOLD
      }
    }

    if (fg == input.ownPackage) {
      return if (input.floatingAutoGameControlEnabled) {
        HudVisibilityDecision.HIDE_HUD
      } else {
        HudVisibilityDecision.SHOW_HUD
      }
    }

    if (!input.floatingAutoGameControlEnabled || !input.hasUsageAccess) {
      return HudVisibilityDecision.SHOW_HUD
    }

    val isActiveGame =
      fg == input.activeLaunchedGamePackage ||
        input.knownGamePackages.contains(fg)
    if (isActiveGame) {
      return HudVisibilityDecision.SHOW_HUD
    }

    if (inLaunchGrace) {
      return HudVisibilityDecision.KEEP_HOLD
    }

    return HudVisibilityDecision.HIDE_HUD
  }
}
