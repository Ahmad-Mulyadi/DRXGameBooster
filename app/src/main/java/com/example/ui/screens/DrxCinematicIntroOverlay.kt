package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.i18n.IndonesianStrings
import com.example.i18n.LocalStrings
import com.example.system.DrxStartupEngineState
import com.example.system.StartupStageId
import com.example.system.StartupStageProgress
import com.example.system.StartupStepStatus
import com.example.system.StartupSubTaskState
import com.example.system.StartupUpdateComparisonResult
import com.example.ui.theme.CinematicBlack
import com.example.ui.theme.DrxAetherParticleLayer
import com.example.ui.theme.DrxAnimatedGifLogo
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.LocalDrxColors
import com.example.ui.theme.SilverChrome
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMain
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.rememberDrxAnimationsActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * Full-screen DRX SMART STARTUP ENGINE loader overlay (non-skippable).
 * Connects directly to real 4-stage initialization, hardware adaptive profiling,
 * PackageInfo/OTA verification, isolated diagnostic logging, and smooth transition to Dashboard.
 */
@Composable
fun DrxCinematicIntroOverlay(
  animationsEnabled: Boolean,
  isLowRamDevice: Boolean,
  loadingProgress: Float = 1f,
  loadingStageLabel: String = "",
  isReadyToEnter: Boolean = true,
  startupState: DrxStartupEngineState? = null,
  onFinished: () -> Unit,
  onRetry: () -> Unit = {},
  onContinueFallback: () -> Unit = {},
) {
  val strings = LocalStrings.current
  val isIndo = strings === IndonesianStrings || strings.navSettings == "Pengaturan"
  val drxColors = LocalDrxColors.current
  val effectiveLowRam = isLowRamDevice || (startupState?.deviceProfile?.isLowRamDevice == true)
  val motionActive = rememberDrxAnimationsActive(animationsEnabled) && !effectiveLowRam

  val rawProgress =
    when {
      isReadyToEnter -> 1f
      startupState != null -> startupState.progress.coerceIn(0.02f, 0.98f)
      else -> loadingProgress.coerceIn(0.06f, 0.99f)
    }

  val animatedProgress by
    animateFloatAsState(
      targetValue = rawProgress,
      animationSpec =
        tween(
          durationMillis = if (motionActive) 220 else 0,
          easing = FastOutSlowInEasing,
        ),
      label = "startup_loader_progress",
    )
  var completed by remember { mutableStateOf(false) }

  LaunchedEffect(isReadyToEnter, motionActive) {
    if (!isReadyToEnter || completed) return@LaunchedEffect
    if (motionActive) {
      delay(340L)
    } else {
      delay(40L)
    }
    if (!completed) {
      completed = true
      onFinished()
    }
  }

  val orbitPhase =
    if (motionActive) {
      val infinite = rememberInfiniteTransition(label = "startup_loader_orbit")
      val angle by
        infinite.animateFloat(
          initialValue = 0f,
          targetValue = 360f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = 2600, easing = LinearEasing),
              repeatMode = RepeatMode.Restart,
            ),
          label = "startup_orbit_angle",
        )
      angle
    } else {
      0f
    }

  val logoScale =
    if (!motionActive) 1f
    else 0.93f + 0.07f * animatedProgress

  val glowPrimary = drxColors.electricBlue
  val glowSecondary = drxColors.neonCyan
  val readyColor = drxColors.optimalGreen
  val warnColor = drxColors.warningAmber
  val errColor = drxColors.alertCrimson

  val resolvedStageText =
    when {
      isReadyToEnter -> "DRX SYSTEM READY"
      loadingStageLabel.isNotBlank() -> loadingStageLabel
      startupState != null ->
        if (isIndo) {
          "${startupState.currentStageTitleId} • ${startupState.currentItemLabelId}"
        } else {
          "${startupState.currentStageTitleEn} • ${startupState.currentItemLabelEn}"
        }
      else -> if (isIndo) "Menginisialisasi DRX Engine..." else "Initializing DRX Engine..."
    }

  val percentInt =
    if (isReadyToEnter) 100
    else (animatedProgress * 100f).roundToInt().coerceIn(0, 99)

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .pointerInput(Unit) {
          // Consume touches so Dashboard behind startup loader cannot be interacted with prematurely
          awaitPointerEventScope {
            while (true) {
              awaitPointerEvent()
            }
          }
        }
        .background(
          Brush.verticalGradient(
            colors =
              listOf(
                CinematicBlack,
                drxColors.secondaryBg,
                CinematicBlack,
              )
          )
        )
        .systemBarsPadding()
        .testTag("drx_cinematic_intro_overlay"),
  ) {
    if (motionActive) {
      DrxAetherParticleLayer(
        animationsEnabled = true,
        isHighLoad = false,
        maxParticles = 10,
        modifier = Modifier.fillMaxSize(),
      )
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
      val cx = size.width / 2f
      val cy = (size.height * 0.24f).coerceAtLeast(110.dp.toPx())

      val glowRadius = 155.dp.toPx() * (0.82f + 0.18f * animatedProgress)
      drawCircle(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                (if (isReadyToEnter) readyColor else glowPrimary).copy(alpha = 0.22f),
                glowSecondary.copy(alpha = 0.09f),
                Color.Transparent,
              ),
            center = Offset(cx, cy),
            radius = glowRadius,
          ),
        center = Offset(cx, cy),
        radius = glowRadius,
      )

      if (motionActive) {
        val orbitRadius = 74.dp.toPx()
        drawCircle(
          color = glowPrimary.copy(alpha = 0.16f),
          radius = orbitRadius,
          center = Offset(cx, cy),
          style = Stroke(width = 1.2.dp.toPx()),
        )

        drawArc(
          brush =
            Brush.sweepGradient(
              colors =
                listOf(
                  Color.Transparent,
                  if (isReadyToEnter) readyColor else glowPrimary,
                  glowSecondary,
                  SilverChrome,
                ),
              center = Offset(cx, cy),
            ),
          startAngle = orbitPhase - 90f,
          sweepAngle = 125f,
          useCenter = false,
          topLeft = Offset(cx - orbitRadius, cy - orbitRadius),
          size = Size(orbitRadius * 2f, orbitRadius * 2f),
          style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
          alpha = 0.88f,
        )

        val outerRadius = orbitRadius + 10.dp.toPx()
        val particleCount = 6
        for (i in 0 until particleCount) {
          val rad = ((i * (360f / particleCount)) + orbitPhase) * (PI / 180.0)
          val dist = outerRadius + 5.dp.toPx() + sin(orbitPhase * 0.05 + i) * 2.5.dp.toPx()
          val px = cx + (cos(rad) * dist).toFloat()
          val py = cy + (sin(rad) * dist).toFloat()
          drawCircle(
            color = if (i % 2 == 0) glowSecondary else SilverChrome,
            radius = 1.4.dp.toPx(),
            center = Offset(px, py),
            alpha = 0.60f,
          )
        }
      }
    }

    Column(
      modifier =
        Modifier
          .align(Alignment.Center)
          .widthIn(max = 460.dp)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Box(
        modifier =
          Modifier
            .size(if (startupState != null) 132.dp else 180.dp)
            .scale(logoScale),
        contentAlignment = Alignment.Center,
      ) {
        DrxAnimatedGifLogo(
          animationsEnabled = motionActive,
          contentDescription = "DRXGameBooster Logo",
          modifier = Modifier.fillMaxSize(),
        )
      }

      Spacer(Modifier.height(16.dp))

      Text(
        text = strings.appName,
        style =
          MaterialTheme.typography.headlineSmall.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp,
          ),
        color = TextMain,
        textAlign = TextAlign.Center,
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = strings.introTagline,
        style =
          MaterialTheme.typography.labelMedium.copy(
            letterSpacing = 1.0.sp,
            fontWeight = FontWeight.SemiBold,
          ),
        color = glowSecondary,
        textAlign = TextAlign.Center,
      )
      Spacer(Modifier.height(2.dp))
      Text(
        text = "DRX SMART STARTUP ENGINE • ${strings.developerBy}",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
        textAlign = TextAlign.Center,
      )

      Spacer(Modifier.height(14.dp))

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        DrxStatusPill(
          text = "v${BuildConfig.VERSION_NAME}",
          color = glowPrimary,
          modifier = Modifier.testTag("intro_version_pill"),
        )
        if (startupState != null) {
          val prof = startupState.deviceProfile
          val tierLabel = if (isIndo) prof.tier.labelId else prof.tier.labelEn
          DrxStatusPill(
            text = "${prof.cpuCoreCount}C • ${prof.availRamMb}MB • $tierLabel",
            color = glowSecondary,
            modifier = Modifier.testTag("startup_device_profile_pill"),
          )
        }
      }

      if (startupState != null) {
        Spacer(Modifier.height(8.dp))
        val upd = startupState.updateOutcome
        val updColor =
          when (upd.comparison) {
            StartupUpdateComparisonResult.UP_TO_DATE,
            StartupUpdateComparisonResult.INSTALLED_NEWER_NO_DOWNGRADE -> readyColor
            StartupUpdateComparisonResult.UPDATE_AVAILABLE -> glowSecondary
            StartupUpdateComparisonResult.OFFLINE_LOCAL_FALLBACK,
            StartupUpdateComparisonResult.REMOTE_ERROR_CONTINUING -> warnColor
            StartupUpdateComparisonResult.CHECKING -> glowPrimary
          }
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = updColor.copy(alpha = 0.12f),
          border = BorderStroke(1.dp, updColor.copy(alpha = 0.35f)),
          modifier = Modifier.testTag("startup_update_status_badge"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Default.SystemUpdate,
              contentDescription = null,
              tint = updColor,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = if (isIndo) upd.statusMessageId else upd.statusMessageEn,
              style = MaterialTheme.typography.labelSmall,
              color = updColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      Spacer(Modifier.height(16.dp))

      Row(
        modifier = Modifier.fillMaxWidth().widthIn(max = 360.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = resolvedStageText,
          style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
          color = if (isReadyToEnter) readyColor else SilverChrome,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier =
            Modifier
              .weight(1f)
              .padding(end = 8.dp)
              .testTag("intro_loading_stage_text"),
        )
        Text(
          text = "$percentInt%",
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
          color = if (isReadyToEnter) readyColor else glowSecondary,
          modifier = Modifier.testTag("intro_progress_percent"),
        )
      }

      Spacer(Modifier.height(8.dp))

      LinearProgressIndicator(
        progress = { animatedProgress },
        modifier =
          Modifier
            .fillMaxWidth()
            .widthIn(max = 360.dp)
            .height(6.dp)
            .clip(RoundedCornerShape(50))
            .testTag("intro_progress_indicator"),
        color = if (isReadyToEnter) readyColor else glowSecondary,
        trackColor = SurfaceElevated,
      )

      if (startupState != null) {
        Spacer(Modifier.height(12.dp))
        val tipList =
          if (isIndo) {
            listOf(
              "Tips AAA: Aktifkan Mode Perangkat Adaptif untuk menjaga stabilitas memori di HP RAM kecil.",
              "Tips AAA: Profil per-game menyesuaikan kecerahan, volume, & DND otomatis saat game dibuka.",
              "Tips AAA: Floating Orb tetap hadir agar Anda bisa membuka aplikasi mengambang tanpa menutup game.",
            )
          } else {
            listOf(
              "AAA Tip: Enable Adaptive Device Mode to preserve RAM headroom on low-memory devices.",
              "AAA Tip: Per-game automation adjusts brightness, audio & DND cleanly when entering a match.",
              "AAA Tip: Floating Gaming Orb stays docked so quick utilities remain accessible mid-game.",
            )
          }
        var tipIndex by remember { mutableStateOf(0) }
        if (motionActive && !isReadyToEnter) {
          LaunchedEffect(isReadyToEnter) {
            while (true) {
              delay(2400L)
              tipIndex = (tipIndex + 1) % tipList.size
            }
          }
        }
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = glowPrimary.copy(alpha = 0.10f),
          border = BorderStroke(1.dp, glowPrimary.copy(alpha = 0.28f)),
          modifier = Modifier.fillMaxWidth().widthIn(max = 380.dp).testTag("startup_aaa_tip_card"),
        ) {
          Text(
            text = tipList[tipIndex % tipList.size],
            style = MaterialTheme.typography.bodySmall,
            color = SilverChrome,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
        Spacer(Modifier.height(12.dp))
        StartupStagesPanel(
          state = startupState,
          isIndo = isIndo,
          primaryColor = glowPrimary,
          cyanColor = glowSecondary,
          readyColor = readyColor,
          warnColor = warnColor,
          errColor = errColor,
        )

        if (!isReadyToEnter && (startupState.hasTimedOut || !startupState.startupErrorMessage.isNullOrBlank())) {
          Spacer(Modifier.height(12.dp))
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = warnColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, warnColor.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth().widthIn(max = 380.dp).testTag("startup_timeout_recovery_card"),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text =
                  if (startupState.hasTimedOut) {
                    if (isIndo) "Inisialisasi melebihi batas waktu. Anda dapat mencoba ulang atau masuk dengan mode aman."
                    else "Startup timed out. You can retry initialization or continue in safe fallback mode."
                  } else {
                    startupState.startupErrorMessage.orEmpty()
                  },
                style = MaterialTheme.typography.bodySmall,
                color = TextMain,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                DrxSecondaryButton(
                  label = if (isIndo) "Coba Lagi" else "Retry",
                  icon = Icons.Default.Refresh,
                  onClick = onRetry,
                  modifier = Modifier.weight(1f).testTag("startup_retry_button"),
                )
                DrxPrimaryButton(
                  label = if (isIndo) "Masuk Aman" else "Continue Safely",
                  icon = Icons.Default.PlayArrow,
                  onClick = onContinueFallback,
                  modifier = Modifier.weight(1f).testTag("startup_continue_fallback_button"),
                )
              }
            }
          }
        }
      }

      AnimatedVisibility(
        visible = isReadyToEnter,
        enter = fadeIn(tween(180)),
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = readyColor.copy(alpha = 0.16f),
          border = BorderStroke(1.dp, readyColor.copy(alpha = 0.50f)),
          modifier =
            Modifier
              .padding(top = 12.dp)
              .testTag("startup_system_ready_banner"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Default.Memory,
              contentDescription = null,
              tint = readyColor,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = "DRX SYSTEM READY",
              style =
                MaterialTheme.typography.labelLarge.copy(
                  fontWeight = FontWeight.Bold,
                  letterSpacing = 1.2.sp,
                ),
              color = readyColor,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StartupStagesPanel(
  state: DrxStartupEngineState,
  isIndo: Boolean,
  primaryColor: Color,
  cyanColor: Color,
  readyColor: Color,
  warnColor: Color,
  errColor: Color,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = SurfaceElevated.copy(alpha = 0.72f),
    border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.25f)),
    modifier =
      Modifier
        .fillMaxWidth()
        .widthIn(max = 380.dp)
        .testTag("startup_stages_panel"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      state.stages.forEach { stage ->
        StartupStageRow(
          stage = stage,
          isActiveStage = state.currentStage == stage.stageId,
          isIndo = isIndo,
          cyanColor = cyanColor,
          readyColor = readyColor,
          warnColor = warnColor,
          errColor = errColor,
        )
      }

      if (state.diagnosticLogs.isNotEmpty()) {
        val warnCount = state.diagnosticLogs.size
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(warnColor.copy(alpha = 0.10f))
              .padding(horizontal = 10.dp, vertical = 6.dp)
              .testTag("startup_diagnostic_summary"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = warnColor,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text =
              if (isIndo) {
                "$warnCount catatan fallback/diagnostik tercatat ke log startup"
              } else {
                "$warnCount fallback/diagnostic entries recorded to startup log"
              },
            style = MaterialTheme.typography.labelSmall,
            color = warnColor,
            maxLines = 2,
          )
        }
      }
    }
  }
}

@Composable
private fun StartupStageRow(
  stage: StartupStageProgress,
  isActiveStage: Boolean,
  isIndo: Boolean,
  cyanColor: Color,
  readyColor: Color,
  warnColor: Color,
  errColor: Color,
) {
  val title = if (isIndo) stage.titleId else stage.titleEn
  val stageColor =
    when (stage.status) {
      StartupStepStatus.SUCCESS -> readyColor
      StartupStepStatus.RUNNING -> cyanColor
      StartupStepStatus.WARNING_FALLBACK -> warnColor
      StartupStepStatus.FAILED_OPTIONAL -> errColor
      StartupStepStatus.DEFERRED_ON_DEMAND -> readyColor
      StartupStepStatus.PENDING -> TextSecondary
    }

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .testTag("startup_stage_row_${stage.stageId.name}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        StatusBadgeDot(
          status = stage.status,
          cyanColor = cyanColor,
          readyColor = readyColor,
          warnColor = warnColor,
          errColor = errColor,
        )
        Text(
          text = "${stage.stageId.orderIndex}. $title",
          style =
            MaterialTheme.typography.labelLarge.copy(
              fontWeight = if (isActiveStage) FontWeight.Bold else FontWeight.SemiBold,
            ),
          color = if (stage.status == StartupStepStatus.PENDING) TextSecondary else TextMain,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      val doneCount =
        stage.subTasks.count {
          it.status != StartupStepStatus.PENDING && it.status != StartupStepStatus.RUNNING
        }
      if (stage.subTasks.isNotEmpty()) {
        Text(
          text = "$doneCount/${stage.subTasks.size}",
          style = MaterialTheme.typography.labelSmall,
          color = stageColor,
        )
      }
    }

    val visibleSubTasks: List<StartupSubTaskState> =
      when {
        isActiveStage -> stage.subTasks
        stage.status != StartupStepStatus.PENDING ->
          stage.subTasks.filter {
            it.status == StartupStepStatus.FAILED_OPTIONAL ||
              it.status == StartupStepStatus.WARNING_FALLBACK
          }
        else -> emptyList()
      }

    if (visibleSubTasks.isNotEmpty()) {
      Column(
        modifier = Modifier.padding(start = 24.dp, top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        visibleSubTasks.forEach { sub ->
          val subLabel = if (isIndo) sub.labelId else sub.labelEn
          val glyph =
            when (sub.status) {
              StartupStepStatus.SUCCESS -> "✓"
              StartupStepStatus.WARNING_FALLBACK -> "⚠"
              StartupStepStatus.FAILED_OPTIONAL -> "✕"
              StartupStepStatus.DEFERRED_ON_DEMAND -> "✓"
              StartupStepStatus.RUNNING -> "..."
              StartupStepStatus.PENDING -> "•"
            }
          val subColor =
            when (sub.status) {
              StartupStepStatus.SUCCESS,
              StartupStepStatus.DEFERRED_ON_DEMAND -> readyColor
              StartupStepStatus.RUNNING -> cyanColor
              StartupStepStatus.WARNING_FALLBACK -> warnColor
              StartupStepStatus.FAILED_OPTIONAL -> errColor
              StartupStepStatus.PENDING -> TextSecondary.copy(alpha = 0.72f)
            }
          Text(
            text = "$subLabel $glyph",
            style = MaterialTheme.typography.bodySmall,
            color = subColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("startup_subtask_${sub.key}"),
          )
        }
      }
    }
  }
}

@Composable
private fun StatusBadgeDot(
  status: StartupStepStatus,
  cyanColor: Color,
  readyColor: Color,
  warnColor: Color,
  errColor: Color,
) {
  val bg =
    when (status) {
      StartupStepStatus.SUCCESS,
      StartupStepStatus.DEFERRED_ON_DEMAND -> readyColor
      StartupStepStatus.RUNNING -> cyanColor
      StartupStepStatus.WARNING_FALLBACK -> warnColor
      StartupStepStatus.FAILED_OPTIONAL -> errColor
      StartupStepStatus.PENDING -> TextSecondary.copy(alpha = 0.35f)
    }
  Box(
    modifier =
      Modifier
        .size(16.dp)
        .clip(CircleShape)
        .background(bg.copy(alpha = 0.22f)),
    contentAlignment = Alignment.Center,
  ) {
    when (status) {
      StartupStepStatus.SUCCESS,
      StartupStepStatus.DEFERRED_ON_DEMAND ->
        Icon(Icons.Default.Check, contentDescription = null, tint = bg, modifier = Modifier.size(11.dp))
      StartupStepStatus.WARNING_FALLBACK ->
        Icon(Icons.Default.Warning, contentDescription = null, tint = bg, modifier = Modifier.size(10.dp))
      StartupStepStatus.FAILED_OPTIONAL ->
        Icon(Icons.Default.Close, contentDescription = null, tint = bg, modifier = Modifier.size(11.dp))
      StartupStepStatus.RUNNING ->
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(bg))
      StartupStepStatus.PENDING ->
        Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(bg))
    }
  }
}
