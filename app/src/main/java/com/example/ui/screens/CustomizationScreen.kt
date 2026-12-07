package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AnimationIntensity
import com.example.data.model.DrxEdition
import com.example.data.model.DrxThemePreset
import com.example.data.model.FloatingPanelStyle
import com.example.data.model.HudIconStyle
import com.example.data.model.LanguageMode
import com.example.data.model.StatDisplayDensity
import com.example.data.model.TextScalePreset
import com.example.data.prefs.DrxUserPrefs
import com.example.i18n.LocalStrings
import com.example.system.safeRoundToInt
import com.example.ui.theme.DrxCustomSlider
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxHairlineDivider
import com.example.ui.theme.DrxHandDrawnLoadingIndicator
import com.example.ui.theme.DrxNotificationBanner
import com.example.ui.theme.DrxOriginalThemeCrestIllustration
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxScreenHeader
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxSectionHeader
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.DrxThemeArtEngine
import com.example.ui.theme.DrxTypographyTokens
import com.example.ui.theme.LocalDrxColors
import com.example.ui.viewmodel.DrxMainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomizationScreen(
  prefs: DrxUserPrefs,
  viewModel: DrxMainViewModel,
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val isIndo = prefs.language == LanguageMode.INDONESIAN

  var customizationBanner by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
  var previewPreset by remember(prefs.themePreset) { mutableStateOf(prefs.themePreset) }

  val wallpaperPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        viewModel.updateCustomWallpaperFromUri(uri) { ok ->
          customizationBanner =
            if (ok) {
              (if (isIndo) "Wallpaper kustom diterapkan." else "Custom wallpaper applied.") to false
            } else {
              (if (isIndo) "Gagal memuat gambar wallpaper yang dipilih." else "Unable to read the selected wallpaper image.") to true
            }
        }
      }
    }

  val accentOptions: List<Pair<String, Long>> =
    listOf(
      "Preset Default" to 0L,
      "Electric Blue" to 0xFF087BFFL,
      "Neon Cyan" to 0xFF13D9FFL,
      "Emerald" to 0xFF55D69AL,
      "Indigo" to 0xFF7B8BFFL,
      "Coral Red" to 0xFFF07878L,
      "Amber Gold" to 0xFFF5BB65L,
      "Rose" to 0xFFF4607AL,
    )

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color.Transparent)
        .testTag("customization_screen_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      DrxScreenHeader(
        title = strings.themeStudioTitle,
        subtitle = strings.themeStudioSub,
        onBack = onBack,
      )
    }

    customizationBanner?.let { (message, isError) ->
      item {
        DrxNotificationBanner(
          title = strings.wallpaperTitle,
          body = message,
          accentColor = if (isError) drxColors.alertCrimson else drxColors.optimalGreen,
          icon = if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
          onDismiss = { customizationBanner = null },
        )
      }
    }

    // Hero Art Banner + Active Theme Identity
    item {
      val activeSpec = DrxThemeArtEngine.specFor(prefs.themePreset)
      DrxGlassCard(
        accentColor = drxColors.electricBlue,
        highlighted = true,
        modifier = Modifier.testTag("theme_studio_hero_card"),
      ) {
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .height(124.dp)
              .clip(RoundedCornerShape(16.dp)),
        ) {
          Image(
            painter = painterResource(id = R.drawable.img_drx_anime_mascot),
            contentDescription = "DRX Theme Studio Artwork",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
          Box(
            modifier =
              Modifier
                .fillMaxSize()
                .background(
                  Brush.horizontalGradient(
                    listOf(
                      Color.Black.copy(alpha = 0.78f),
                      Color.Black.copy(alpha = 0.35f),
                    )
                  )
                )
          )
          Row(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            DrxOriginalThemeCrestIllustration(
              themePreset = prefs.themePreset,
              size = 56.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              DrxStatusPill(
                text = if (isIndo) activeSpec.stickerLabelId else activeSpec.stickerLabelEn,
                color = drxColors.neonCyan,
              )
              Spacer(Modifier.height(6.dp))
              Text(
                text = prefs.themePreset.displayName,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
              )
              Text(
                text = if (isIndo) prefs.themePreset.subtitleId else prefs.themePreset.subtitleEn,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 2,
              )
            }
          }
        }
      }
    }

    // Live Theme Preview Studio
    item {
      val prevSpec = DrxThemeArtEngine.specFor(previewPreset)
      val prevPrimary = Color(previewPreset.primaryHex.toInt())
      val prevSecondary = Color(previewPreset.secondaryHex.toInt())
      val prevBg = Color(previewPreset.bgHex.toInt())
      val prevCard = Color(previewPreset.cardHex.toInt())
      val prevInk = if (previewPreset.isLightPaperStyle) Color(0xFF1B1F2B) else Color(0xFFF5F8FF)

      DrxGlassCard(
        accentColor = prevPrimary,
        highlighted = true,
        modifier = Modifier.testTag("theme_live_preview_card"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Visibility, contentDescription = null, tint = drxColors.neonCyan, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            DrxSectionHeader(title = strings.livePreviewLabel)
          }
          DrxHandDrawnLoadingIndicator(
            animationsEnabled = prefs.animationsEnabled,
            color = prevPrimary,
            size = 20.dp,
          )
        }
        Spacer(Modifier.height(10.dp))

        // Interactive simulated theme frame
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(prevSpec.cardCornerRadiusDp.dp))
              .background(prevBg)
              .border(
                width = prevSpec.borderWidthDp.dp,
                color = if (prevSpec.useInkShadowOffset) prevInk.copy(alpha = 0.75f) else prevPrimary.copy(alpha = 0.65f),
                shape = RoundedCornerShape(prevSpec.cardCornerRadiusDp.dp),
              )
              .drawBehind {
                with(DrxThemeArtEngine) {
                  drawThemeBackgroundPattern(
                    spec = prevSpec,
                    inkColor = prevInk,
                    accentColor = prevPrimary,
                    isDark = !previewPreset.isLightPaperStyle,
                  )
                }
              }
              .padding(12.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = previewPreset.displayName,
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = prevInk,
                )
                Text(
                  text = if (isIndo) prevSpec.stickerLabelId else prevSpec.stickerLabelEn,
                  style = DrxTypographyTokens.caption,
                  color = prevPrimary,
                )
              }
              DrxOriginalThemeCrestIllustration(
                themePreset = previewPreset,
                size = 42.dp,
              )
            }

            Surface(
              shape = RoundedCornerShape((prevSpec.cardCornerRadiusDp - 4f).coerceAtLeast(8f).dp),
              color = prevCard,
              border = BorderStroke(
                width = prevSpec.borderWidthDp.dp,
                color = if (prevSpec.useInkShadowOffset) prevInk.copy(alpha = 0.72f) else prevSecondary.copy(alpha = 0.45f),
              ),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column {
                  Text(
                    text = "DRX SAFE MODE ACTIVE",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = prevPrimary,
                  )
                  Text(
                    text = "UI 60 FPS • Display 120 Hz • 36.2°C",
                    style = DrxTypographyTokens.caption,
                    color = prevInk.copy(alpha = 0.85f),
                  )
                }
                Box(
                  modifier =
                    Modifier
                      .clip(RoundedCornerShape(50))
                      .background(prevPrimary)
                      .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                  Text(
                    text = "HUD",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                  )
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              DrxPrimaryButton(
                label =
                  if (previewPreset == prefs.themePreset) {
                    if (isIndo) "Tema Aktif" else "Active Theme"
                  } else {
                    if (isIndo) "Terapkan Tema" else "Apply Theme"
                  },
                enabled = previewPreset != prefs.themePreset,
                accentColor = prevPrimary,
                onClick = {
                  viewModel.setThemePreset(previewPreset)
                  customizationBanner =
                    (if (isIndo) "Tema ${previewPreset.displayName} diterapkan." else "${previewPreset.displayName} applied.") to false
                },
                modifier = Modifier.weight(1f).testTag("apply_preview_theme_btn"),
              )
            }
          }
        }
      }
    }

    // All DRX Theme Presets (Art Styles + Pro Cockpits)
    item {
      DrxGlassCard(accentColor = drxColors.electricBlue, highlighted = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Palette, contentDescription = null, tint = drxColors.neonCyan, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          DrxSectionHeader(title = if (isIndo) "Koleksi Tema DRX (${DrxThemePreset.entries.size})" else "DRX Theme Collection (${DrxThemePreset.entries.size})")
        }
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          DrxThemePreset.entries.forEach { preset ->
            val selected = prefs.themePreset == preset
            val isPreviewing = previewPreset == preset
            val primaryColor = Color(preset.primaryHex.toInt())
            val secondaryColor = Color(preset.secondaryHex.toInt())
            val bgColor = Color(preset.bgHex.toInt())
            val artSpec = DrxThemeArtEngine.specFor(preset)
            Surface(
              onClick = {
                previewPreset = preset
                viewModel.setThemePreset(preset)
              },
              shape = RoundedCornerShape(16.dp),
              color = if (selected) primaryColor.copy(alpha = 0.14f) else drxColors.secondaryBg,
              contentColor = MaterialTheme.colorScheme.onSurface,
              border =
                BorderStroke(
                  if (selected || isPreviewing) 1.5.dp else 1.dp,
                  if (selected) secondaryColor.copy(alpha = 0.72f)
                  else if (isPreviewing) primaryColor.copy(alpha = 0.55f)
                  else drxColors.glassBorder,
                ),
              modifier = Modifier.fillMaxWidth().testTag("theme_preset_${preset.id}"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Box(
                  modifier =
                    Modifier
                      .size(28.dp)
                      .clip(CircleShape)
                      .background(bgColor)
                      .border(2.5.dp, primaryColor, CircleShape)
                )
                Spacer(Modifier.width(6.dp))
                Box(
                  modifier = Modifier.size(14.dp).clip(CircleShape).background(secondaryColor)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                      text = preset.displayName,
                      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (preset.isSketchOutline || preset == DrxThemePreset.DRX_DEFAULT) {
                      DrxStatusPill(
                        text = if (isIndo) artSpec.stickerLabelId else artSpec.stickerLabelEn,
                        color = primaryColor,
                      )
                    }
                  }
                  Text(
                    text = if (isIndo) preset.subtitleId else preset.subtitleEn,
                    style = DrxTypographyTokens.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                  )
                }
                if (selected) {
                  Icon(Icons.Default.Check, contentDescription = "Active", tint = secondaryColor, modifier = Modifier.size(20.dp))
                } else {
                  Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = "Preview",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp).clickable { previewPreset = preset },
                  )
                }
              }
            }
          }
        }
      }
    }

    // Custom Accent Color Picker
    item {
      DrxGlassCard {
        DrxSectionHeader(title = strings.customAccentTitle)
        Spacer(Modifier.height(10.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          accentOptions.forEach { (label, argb) ->
            val selected = prefs.customAccentArgb == argb
            val swatch = if (argb == 0L) Color(prefs.themePreset.primaryHex.toInt()) else Color(argb.toInt())
            Surface(
              onClick = { viewModel.setCustomAccentArgb(argb) },
              shape = RoundedCornerShape(50),
              color = if (selected) swatch.copy(alpha = 0.22f) else drxColors.elevatedSurface,
              contentColor = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
              border = BorderStroke(1.dp, if (selected) swatch else drxColors.glassBorder),
              modifier = Modifier.heightIn(min = 48.dp).testTag("accent_option_${label.lowercase().replace(' ', '_')}"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(swatch))
                Spacer(Modifier.width(6.dp))
                Text(
                  text = label,
                  style = MaterialTheme.typography.labelMedium,
                  color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }

    // Custom Background Wallpaper (Zero-permission Photo Picker)
    item {
      DrxGlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Wallpaper, contentDescription = null, tint = drxColors.neonCyan, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          DrxSectionHeader(title = strings.wallpaperTitle)
        }
        Spacer(Modifier.height(8.dp))
        Text(
          text =
            if (prefs.customWallpaperPath.isNotBlank()) {
              if (isIndo) "Wallpaper kustom aktif dengan lapisan adaptif agar teks tetap tajam."
              else "Custom background active with adaptive scrim for optimal legibility."
            } else {
              if (isIndo) "Gunakan latar tema atau pilih gambar pribadi via Android Photo Picker."
              else "Using cockpit preset background, or select custom wallpaper via Android Photo Picker."
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          DrxPrimaryButton(
            label = strings.chooseWallpaperBtn,
            icon = Icons.Default.Wallpaper,
            onClick = {
              runCatching {
                wallpaperPicker.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              }.onFailure {
                customizationBanner =
                  (if (isIndo) "Pemilih gambar tidak tersedia di perangkat ini." else "Image picker is unavailable on this device.") to true
              }
            },
            modifier = Modifier.weight(1f).testTag("choose_wallpaper_btn"),
          )
          DrxSecondaryButton(
            label = strings.resetWallpaperBtn,
            enabled = prefs.customWallpaperPath.isNotBlank(),
            onClick = {
              viewModel.clearCustomWallpaper()
              customizationBanner =
                (if (isIndo) "Wallpaper dikembalikan ke latar tema DRX." else "Wallpaper reset to DRX theme background.") to false
            },
            modifier = Modifier.weight(1f).testTag("reset_wallpaper_btn"),
          )
        }
      }
    }

    // Customization Studio (Live Preview + Floating HUD Theme Sync + Style Selectors)
    item {
      DrxGlassCard(
        accentColor = drxColors.neonCyan,
        highlighted = true,
        cornerRadius = 22.dp,
        modifier = Modifier.testTag("customization_studio_card"),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Tune, contentDescription = null, tint = drxColors.neonCyan, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          DrxSectionHeader(title = strings.customizationStudioTitle)
        }
        Spacer(Modifier.height(10.dp))

        SettingToggleRow(
          label = strings.hudFollowAppThemeLabel,
          description = strings.hudFollowAppThemeDesc,
          checked = prefs.hudFollowAppTheme,
          onCheckedChange = { viewModel.setHudFollowAppTheme(it) },
          modifier = Modifier.testTag("hud_follow_theme_switch"),
        )
        DrxHairlineDivider(modifier = Modifier.padding(vertical = 8.dp))

        val previewBorder =
          when (prefs.floatingPanelStyle) {
            FloatingPanelStyle.CYBER_GRID -> drxColors.neonCyan
            FloatingPanelStyle.MINIMAL_HUD -> drxColors.glassBorder
            FloatingPanelStyle.DRX_GLASS -> drxColors.electricBlue
          }
        Surface(
          shape = RoundedCornerShape(if (prefs.floatingPanelStyle == FloatingPanelStyle.MINIMAL_HUD) 14.dp else 18.dp),
          color = drxColors.secondaryBg.copy(alpha = prefs.floatingAlpha.coerceIn(0.55f, 1.0f)),
          border = BorderStroke(1.2.dp, previewBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text =
                  if (prefs.hudFollowAppTheme) "HUD • ${prefs.themePreset.displayName}"
                  else "HUD • ${if (isIndo) prefs.floatingPanelStyle.labelId else prefs.floatingPanelStyle.labelEn}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = drxColors.neonCyan,
              )
              DrxStatusPill(
                text = if (isIndo) prefs.hudIconStyle.labelId else prefs.hudIconStyle.labelEn,
                color = drxColors.electricBlue,
              )
            }
            Text(
              text =
                if (prefs.statDisplayDensity == StatDisplayDensity.COMPACT) "UI FPS 60 • 120Hz • 36.2°C"
                else "UI FPS 60 • Display 120 Hz • Game FPS N/A • Temp 36.2°C",
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "${if (isIndo) "Animasi" else "Motion"}: ${if (isIndo) prefs.animationIntensity.labelId else prefs.animationIntensity.labelEn} • ${if (isIndo) "Teks" else "Text"}: ${if (isIndo) prefs.textScalePreset.labelId else prefs.textScalePreset.labelEn}",
              style = DrxTypographyTokens.caption,
              color = drxColors.silver,
            )
          }
        }

        Spacer(Modifier.height(12.dp))
        Text(
          text = if (isIndo) "Gaya Panel Floating" else "Floating Panel Style",
          style = MaterialTheme.typography.labelLarge,
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          FloatingPanelStyle.entries.forEach { style ->
            DrxFilterPill(
              label = if (isIndo) style.labelId else style.labelEn,
              selected = prefs.floatingPanelStyle == style,
              onClick = { viewModel.setCustomizationStudioConfig(floatingPanelStyle = style) },
              modifier = Modifier.testTag("studio_panel_${style.id}"),
            )
          }
        }

        Spacer(Modifier.height(10.dp))
        Text(
          text = if (isIndo) "Intensitas Animasi" else "Animation Intensity",
          style = MaterialTheme.typography.labelLarge,
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          AnimationIntensity.entries.forEach { intensity ->
            DrxFilterPill(
              label = if (isIndo) intensity.labelId else intensity.labelEn,
              selected = prefs.animationIntensity == intensity,
              onClick = { viewModel.setCustomizationStudioConfig(animationIntensity = intensity) },
              modifier = Modifier.testTag("studio_anim_${intensity.id}"),
            )
          }
        }

        Spacer(Modifier.height(10.dp))
        Text(
          text = if (isIndo) "Kepadatan Data Telemetri" else "Telemetry Stat Density",
          style = MaterialTheme.typography.labelLarge,
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          StatDisplayDensity.entries.forEach { density ->
            DrxFilterPill(
              label = if (isIndo) density.labelId else density.labelEn,
              selected = prefs.statDisplayDensity == density,
              onClick = { viewModel.setCustomizationStudioConfig(statDisplayDensity = density) },
              modifier = Modifier.testTag("studio_density_${density.id}"),
            )
          }
        }

        Spacer(Modifier.height(10.dp))
        Text(
          text = if (isIndo) "Skala Ukuran Teks" else "UI Text Scale Preset",
          style = MaterialTheme.typography.labelLarge,
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          TextScalePreset.entries.forEach { scale ->
            DrxFilterPill(
              label = if (isIndo) scale.labelId else scale.labelEn,
              selected = prefs.textScalePreset == scale,
              onClick = { viewModel.setCustomizationStudioConfig(textScalePreset = scale) },
              modifier = Modifier.testTag("studio_text_scale_${scale.id}"),
            )
          }
        }

        Spacer(Modifier.height(10.dp))
        Text(
          text = if (isIndo) "Gaya Ikon HUD" else "HUD Icon Style",
          style = MaterialTheme.typography.labelLarge,
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          HudIconStyle.entries.forEach { iconStyle ->
            DrxFilterPill(
              label = if (isIndo) iconStyle.labelId else iconStyle.labelEn,
              selected = prefs.hudIconStyle == iconStyle,
              onClick = { viewModel.setCustomizationStudioConfig(hudIconStyle = iconStyle) },
              modifier = Modifier.testTag("studio_icon_${iconStyle.id}"),
            )
          }
        }

        DrxHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text(
            text = if (isIndo) "Transparansi Floating HUD" else "Floating HUD Opacity",
            style = MaterialTheme.typography.labelLarge,
          )
          Text(
            text = "${(prefs.floatingAlpha * 100f).safeRoundToInt(90)}%",
            style = DrxTypographyTokens.numericReadout,
            color = drxColors.neonCyan,
          )
        }
        DrxCustomSlider(
          value = prefs.floatingAlpha.coerceIn(0.55f, 1.0f),
          onValueChange = { next -> viewModel.updateFloatingAppearance(next, prefs.floatingScale) },
          valueRange = 0.55f..1.0f,
        )
      }
    }

    // Interaction Sound & Haptics
    item {
      DrxGlassCard {
        SettingToggleRow(
          label = strings.uiSoundsLabel,
          checked = prefs.uiSoundsEnabled,
          onCheckedChange = { viewModel.setUiSoundsEnabled(it) },
          modifier = Modifier.testTag("ui_sounds_switch"),
        )
        Spacer(Modifier.height(4.dp))
        DrxHairlineDivider()
        Spacer(Modifier.height(4.dp))
        SettingToggleRow(
          label = strings.hapticFeedbackLabel,
          checked = prefs.hapticFeedbackEnabled,
          onCheckedChange = { viewModel.setHapticFeedbackEnabled(it) },
          modifier = Modifier.testTag("haptic_feedback_switch"),
        )
      }
    }

    // DRX Editions Roadmap
    item {
      DrxGlassCard(accentColor = drxColors.electricBlue) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = drxColors.electricBlue, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          DrxSectionHeader(title = strings.drxEditionsTitle)
        }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          DrxEdition.entries.forEach { edition ->
            val isFree = edition == DrxEdition.FREE
            val desc =
              when (edition) {
                DrxEdition.FREE ->
                  if (isIndo) "Semua tema Art Studio (${DrxThemePreset.entries.size} preset), FPS Performance Engine, Floating Control Center & Voice Studio gratis."
                  else "All ${DrxThemePreset.entries.size} Art Studio themes, FPS Performance Engine, Floating Control Center & Voice Studio unlocked."
                DrxEdition.PRO ->
                  if (isIndo) "Preset automasi per-game lanjutan & sinkronisasi profil cloud."
                  else "Advanced per-game automation profiles & encrypted cloud backup."
                DrxEdition.CREATOR ->
                  if (isIndo) "Overlay streaming statistik FPS & toolkit kreator DerreX."
                  else "Live creator stream telemetry overlay & DerreX creator studio pack."
              }
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(16.dp))
                  .background(drxColors.secondaryBg)
                  .border(
                    1.dp,
                    if (isFree) drxColors.optimalGreen.copy(alpha = 0.45f) else drxColors.glassBorder,
                    RoundedCornerShape(16.dp),
                  )
                  .padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = edition.badge,
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                  color = if (isFree) drxColors.neonCyan else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                  text = desc,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Spacer(Modifier.width(8.dp))
              DrxStatusPill(
                text = if (isFree) "ACTIVE" else strings.comingSoonBadge,
                color = if (isFree) drxColors.optimalGreen else drxColors.electricBlue,
              )
            }
          }
        }
      }
    }
  }
}
