package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.content.FileProvider
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.AiGeneratedImageEntity
import com.example.data.model.AiStudioAspectRatio
import com.example.data.model.AiStudioResolution
import com.example.data.model.AiStudioStyle
import com.example.data.model.LanguageMode
import com.example.i18n.LocalStrings
import com.example.system.DrxImageUtils
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxScreenHeader
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxSectionHeader
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.LocalDrxColors
import com.example.ui.viewmodel.AiStudioGenerationState
import com.example.ui.viewmodel.DrxAiViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DrxAiStudioScreen(
  aiViewModel: DrxAiViewModel,
  isPremiumActive: Boolean = false,
  language: LanguageMode = LanguageMode.INDONESIAN,
  onOpenPremium: () -> Unit = {},
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val studioState by aiViewModel.aiStudioState.collectAsStateWithLifecycle()
  val isIndo = language == LanguageMode.INDONESIAN
  val isGenerating = studioState.generationState is AiStudioGenerationState.Loading

  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        scope.launch {
          val decoded =
            withContext(Dispatchers.IO) {
              runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                  val rawBmp = BitmapFactory.decodeStream(stream)
                  rawBmp?.let { bmp ->
                    val maxDim = 1024
                    if (bmp.width > maxDim || bmp.height > maxDim) {
                      val scale = maxDim.toFloat() / maxOf(bmp.width, bmp.height).toFloat()
                      Bitmap.createScaledBitmap(
                        bmp,
                        (bmp.width * scale).toInt().coerceAtLeast(64),
                        (bmp.height * scale).toInt().coerceAtLeast(64),
                        true,
                      )
                    } else {
                      bmp
                    }
                  }
                }
              }.getOrNull()
            }
          if (decoded != null) {
            aiViewModel.setStudioReferenceBitmap(decoded)
          }
        }
      }
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize().background(Color.Transparent).testTag("ai_studio_screen"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      DrxScreenHeader(
        title = strings.aiStudioTitle,
        subtitle = strings.aiStudioSub,
        onBack = onBack,
        trailing = {
          DrxStatusPill(
            text = if (isPremiumActive) "PRO 2K" else "1K STUDIO",
            color = if (isPremiumActive) drxColors.optimalGreen else drxColors.neonCyan,
          )
        },
      )
    }

    item {
      DrxGlassCard(
        accentColor = drxColors.neonCyan,
        highlighted = true,
        cornerRadius = 22.dp,
        modifier = Modifier.testTag("ai_studio_composer_card"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Brush, contentDescription = null, tint = drxColors.neonCyan)
            Spacer(Modifier.width(8.dp))
            Text(
              text = "Nano Banana 2.1 Studio",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          DrxStatusPill(
            text = "${studioState.promptUsageCount} prompts",
            color = drxColors.iceBlue,
          )
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
          value = studioState.prompt,
          onValueChange = { aiViewModel.updateStudioPrompt(it) },
          placeholder = {
            Text(
              text = strings.aiStudioPromptHint,
              style = MaterialTheme.typography.bodySmall,
            )
          },
          minLines = 3,
          maxLines = 5,
          shape = RoundedCornerShape(16.dp),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = drxColors.neonCyan,
              unfocusedBorderColor = drxColors.glassBorder,
              focusedTextColor = MaterialTheme.colorScheme.onSurface,
              unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            ),
          modifier = Modifier.fillMaxWidth().testTag("ai_studio_prompt_input"),
        )

        val recentPrompts =
          studioState.gallery.map { it.prompt.trim() }.filter { it.isNotBlank() }.distinct().take(6)
        if (recentPrompts.isNotEmpty()) {
          Spacer(Modifier.height(8.dp))
          Text(
            text = if (isIndo) "Riwayat Prompt" else "Prompt History",
            style = MaterialTheme.typography.labelMedium,
            color = drxColors.iceBlue,
          )
          Spacer(Modifier.height(4.dp))
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("ai_studio_prompt_history_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            recentPrompts.forEachIndexed { idx, oldPrompt ->
              FilterChip(
                selected = studioState.prompt == oldPrompt,
                onClick = { aiViewModel.updateStudioPrompt(oldPrompt) },
                label = {
                  Text(
                    text = oldPrompt.take(28) + if (oldPrompt.length > 28) "..." else "",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                  )
                },
                modifier = Modifier.testTag("ai_studio_prompt_history_$idx"),
              )
            }
          }
        }

        Spacer(Modifier.height(12.dp))

        Text(
          text = if (isIndo) "Gaya Visual" else "Visual Style",
          style = MaterialTheme.typography.labelMedium,
          color = drxColors.iceBlue,
        )
        Spacer(Modifier.height(6.dp))
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AiStudioStyle.entries.forEach { style ->
            FilterChip(
              selected = studioState.selectedStyle == style,
              onClick = { aiViewModel.selectStudioStyle(style) },
              label = {
                Text(
                  text = if (isIndo) style.labelId else style.labelEn,
                  style = MaterialTheme.typography.labelMedium,
                )
              },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = drxColors.neonCyan.copy(alpha = 0.2f),
                  selectedLabelColor = drxColors.neonCyan,
                ),
              modifier = Modifier.testTag("ai_studio_style_${style.id}"),
            )
          }
        }

        Spacer(Modifier.height(10.dp))

        Text(
          text = strings.aiStudioAspectRatioLabel,
          style = MaterialTheme.typography.labelMedium,
          color = drxColors.iceBlue,
        )
        Spacer(Modifier.height(6.dp))
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AiStudioAspectRatio.entries.forEach { ratio ->
            FilterChip(
              selected = studioState.aspectRatio == ratio,
              onClick = { aiViewModel.selectStudioAspectRatio(ratio) },
              label = { Text(ratio.label, style = MaterialTheme.typography.labelMedium) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = drxColors.electricBlue.copy(alpha = 0.24f),
                  selectedLabelColor = drxColors.neonCyan,
                ),
              modifier = Modifier.testTag("ai_studio_ratio_${ratio.apiValue}"),
            )
          }
        }

        Spacer(Modifier.height(10.dp))

        Text(
          text = strings.aiStudioResolutionLabel,
          style = MaterialTheme.typography.labelMedium,
          color = drxColors.iceBlue,
        )
        Spacer(Modifier.height(6.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AiStudioResolution.entries.forEach { res ->
            val locked = res.requiresPremium && !isPremiumActive
            FilterChip(
              selected = studioState.resolution == res,
              onClick = {
                if (locked) {
                  aiViewModel.selectStudioResolution(res, isPremiumActive = false)
                } else {
                  aiViewModel.selectStudioResolution(res, isPremiumActive = true)
                }
              },
              leadingIcon =
                if (locked) {
                  {
                    Icon(
                      imageVector = Icons.Default.Lock,
                      contentDescription = "Premium",
                      modifier = Modifier.size(14.dp),
                    )
                  }
                } else null,
              label = { Text(res.label, style = MaterialTheme.typography.labelMedium) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = drxColors.optimalGreen.copy(alpha = 0.2f),
                  selectedLabelColor = drxColors.optimalGreen,
                ),
              modifier = Modifier.testTag("ai_studio_res_${res.apiValue}"),
            )
          }
        }

        Spacer(Modifier.height(10.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          DrxSecondaryButton(
            label = strings.aiStudioRefImageBtn,
            icon = Icons.Default.AddPhotoAlternate,
            onClick = {
              photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            modifier = Modifier.weight(1f).testTag("ai_studio_pick_ref_btn"),
          )
          if (studioState.referenceBitmap != null) {
            IconButton(
              onClick = { aiViewModel.setStudioReferenceBitmap(null) },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("ai_studio_clear_ref_btn"),
            ) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = strings.aiStudioClearRefBtn,
                tint = drxColors.alertCrimson,
              )
            }
          }
        }

        studioState.referenceBitmap?.let { refBmp ->
          Spacer(Modifier.height(8.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Image(
              bitmap = refBmp.asImageBitmap(),
              contentDescription = strings.aiStudioRefImageBtn,
              contentScale = ContentScale.Crop,
              modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)),
            )
            Text(
              text =
                if (isIndo) "Gambar referensi aktif (image-to-image)."
                else "Reference image attached (image-to-image).",
              style = MaterialTheme.typography.bodySmall,
              color = drxColors.optimalGreen,
            )
          }
        }

        studioState.statusMessage?.let { msg ->
          Spacer(Modifier.height(8.dp))
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = drxColors.electricBlue.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, drxColors.neonCyan.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth().testTag("ai_studio_status_banner"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = drxColors.iceBlue,
                modifier = Modifier.weight(1f),
              )
              if (!isPremiumActive && msg.contains("Premium", ignoreCase = true)) {
                Surface(
                  onClick = onOpenPremium,
                  shape = RoundedCornerShape(8.dp),
                  color = drxColors.neonCyan.copy(alpha = 0.2f),
                  modifier = Modifier.testTag("ai_studio_upgrade_btn"),
                ) {
                  Text(
                    text = "PRO",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = drxColors.neonCyan,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  )
                }
              }
            }
          }
        }

        Spacer(Modifier.height(12.dp))

        DrxPrimaryButton(
          label =
            if (isGenerating) (if (isIndo) "Sedang Membuat..." else "Generating...")
            else strings.aiStudioGenerateBtn,
          icon = Icons.Default.AutoAwesome,
          enabled = !isGenerating,
          onClick = { aiViewModel.generateStudioImage(isPremiumActive = isPremiumActive) },
          modifier = Modifier.fillMaxWidth().testTag("ai_studio_generate_btn"),
        )
      }
    }

    when (val gen = studioState.generationState) {
      is AiStudioGenerationState.Loading -> {
        item(key = "ai_studio_loading") {
          DrxGlassCard(
            accentColor = drxColors.neonCyan,
            cornerRadius = 20.dp,
            modifier = Modifier.testTag("ai_studio_loading_card"),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.5.dp,
                color = drxColors.neonCyan,
              )
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = strings.aiStudioGeneratingHint,
                  style = MaterialTheme.typography.titleSmall,
                  color = drxColors.iceBlue,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                  text = "${gen.aspectRatio.label} • ${gen.resolution.label}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
      is AiStudioGenerationState.Error -> {
        item(key = "ai_studio_error") {
          DrxGlassCard(
            accentColor = drxColors.alertCrimson,
            highlighted = true,
            cornerRadius = 20.dp,
            modifier = Modifier.testTag("ai_studio_error_card"),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = drxColors.alertCrimson)
              Spacer(Modifier.width(8.dp))
              Text(
                text = if (isIndo) "Gagal Membuat Gambar AI" else "AI Image Generation Error",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = drxColors.alertCrimson,
              )
            }
            Spacer(Modifier.height(6.dp))
            Text(
              text = gen.message,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              DrxPrimaryButton(
                label = strings.aiFeatureImageRetryBtn,
                icon = Icons.Default.Refresh,
                accentColor = drxColors.alertCrimson,
                onClick = { aiViewModel.generateStudioImage(isPremiumActive = isPremiumActive) },
                modifier = Modifier.weight(1f).testTag("ai_studio_retry_btn"),
              )
              DrxSecondaryButton(
                label = strings.closeLabel,
                onClick = { aiViewModel.dismissStudioError() },
                modifier = Modifier.weight(1f).testTag("ai_studio_dismiss_error_btn"),
              )
            }
          }
        }
      }
      else -> Unit
    }

    val activePreview =
      studioState.selectedPreview
        ?: (studioState.generationState as? AiStudioGenerationState.Success)?.image

    if (activePreview != null) {
      item(key = "ai_studio_preview_${activePreview.id}") {
        StudioPreviewCard(
          item = activePreview,
          isIndo = isIndo,
          onSaveToGallery = { aiViewModel.saveStudioImageToGallery(activePreview) },
          onShare = {
            runCatching {
              val file = File(activePreview.localPath)
              if (file.exists()) {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val shareIntent =
                  Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, activePreview.prompt)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                  }
                context.startActivity(
                  Intent.createChooser(
                    shareIntent,
                    if (isIndo) "Bagikan Gambar AI Studio" else "Share AI Studio Image",
                  )
                )
              }
            }
          },
          onRegenerate = { aiViewModel.regenerateStudioImage(activePreview, isPremiumActive) },
          onDelete = { aiViewModel.deleteStudioImage(activePreview) },
        )
      }
    }

    item {
      DrxSectionHeader(title = "${strings.aiStudioGalleryTitle} (${studioState.gallery.size})")
    }

    if (studioState.gallery.isEmpty()) {
      item {
        DrxGlassCard(cornerRadius = 18.dp, modifier = Modifier.testTag("ai_studio_empty_gallery")) {
          Text(
            text = strings.aiStudioEmptyGallery,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      items(studioState.gallery, key = { it.id }) { item ->
        StudioGalleryRow(
          item = item,
          selected = activePreview?.id == item.id,
          onSelect = { aiViewModel.selectStudioPreview(item) },
          onRegenerate = { aiViewModel.regenerateStudioImage(item, isPremiumActive) },
          onDelete = { aiViewModel.deleteStudioImage(item) },
        )
      }
    }
  }
}

@Composable
private fun StudioPreviewCard(
  item: AiGeneratedImageEntity,
  isIndo: Boolean,
  onSaveToGallery: () -> Unit,
  onShare: () -> Unit,
  onRegenerate: () -> Unit,
  onDelete: () -> Unit,
) {
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val ratio = AiStudioAspectRatio.fromApiValue(item.aspectRatio).ratioFloat
  val previewBmp by
    produceState<ImageBitmap?>(initialValue = null, key1 = item.localPath) {
      value =
        withContext(Dispatchers.IO) {
          DrxImageUtils.decodeSampledImageBitmap(item.localPath, maxWidthPx = 1080, maxHeightPx = 1080)
        }
    }

  DrxGlassCard(
    accentColor = drxColors.optimalGreen,
    highlighted = true,
    cornerRadius = 22.dp,
    modifier = Modifier.testTag("ai_studio_preview_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      DrxStatusPill(
        text = "${item.aspectRatio} • ${item.resolution}",
        color = drxColors.optimalGreen,
      )
      Text(
        text = item.modelUsed,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Spacer(Modifier.height(10.dp))

    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .aspectRatio(ratio.coerceIn(0.55f, 1.85f))
          .clip(RoundedCornerShape(16.dp))
          .background(drxColors.elevatedSurface),
      contentAlignment = Alignment.Center,
    ) {
      val bmp = previewBmp
      if (bmp != null) {
        Image(
          bitmap = bmp,
          contentDescription = item.prompt,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize().testTag("ai_studio_preview_image"),
        )
      } else {
        CircularProgressIndicator(color = drxColors.neonCyan)
      }
    }

    Spacer(Modifier.height(10.dp))

    Text(
      text = item.prompt,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 3,
      overflow = TextOverflow.Ellipsis,
    )

    Spacer(Modifier.height(12.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      DrxPrimaryButton(
        label = strings.aiStudioSaveGalleryBtn,
        icon = Icons.Default.Download,
        accentColor = drxColors.optimalGreen,
        onClick = onSaveToGallery,
        modifier = Modifier.weight(1f).testTag("ai_studio_save_btn"),
      )
      DrxSecondaryButton(
        label = strings.aiStudioRegenerateBtn,
        icon = Icons.Default.Refresh,
        onClick = onRegenerate,
        modifier = Modifier.weight(1f).testTag("ai_studio_regen_btn"),
      )
    }
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      DrxSecondaryButton(
        label = if (isIndo) "Bagikan" else "Share",
        icon = Icons.Default.Share,
        onClick = onShare,
        modifier = Modifier.weight(1f).testTag("ai_studio_share_btn"),
      )
      DrxSecondaryButton(
        label = strings.aiStudioDeleteBtn,
        icon = Icons.Default.DeleteOutline,
        onClick = onDelete,
        modifier = Modifier.weight(1f).testTag("ai_studio_delete_btn"),
      )
    }
  }
}

@Composable
private fun StudioGalleryRow(
  item: AiGeneratedImageEntity,
  selected: Boolean,
  onSelect: () -> Unit,
  onRegenerate: () -> Unit,
  onDelete: () -> Unit,
) {
  val drxColors = LocalDrxColors.current
  val thumbBmp by
    produceState<ImageBitmap?>(initialValue = null, key1 = item.localPath) {
      value =
        withContext(Dispatchers.IO) {
          DrxImageUtils.decodeSampledImageBitmap(item.localPath, maxWidthPx = 320, maxHeightPx = 320)
        }
    }

  DrxGlassCard(
    accentColor = if (selected) drxColors.neonCyan else drxColors.glassBorder,
    highlighted = selected,
    cornerRadius = 18.dp,
    modifier =
      Modifier
        .fillMaxWidth()
        .clickable(onClick = onSelect)
        .testTag("ai_studio_gallery_item_${item.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(drxColors.elevatedSurface),
        contentAlignment = Alignment.Center,
      ) {
        val bmp = thumbBmp
        if (bmp != null) {
          Image(
            bitmap = bmp,
            contentDescription = item.prompt,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Icon(Icons.Default.Brush, contentDescription = null, tint = drxColors.neonCyan)
        }
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = item.prompt,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = "${item.aspectRatio} • ${item.resolution} • ${item.modelUsed}",
          style = MaterialTheme.typography.labelSmall,
          color = drxColors.iceBlue,
        )
      }
      IconButton(
        onClick = onRegenerate,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("ai_studio_item_regen_${item.id}"),
      ) {
        Icon(Icons.Default.Refresh, contentDescription = "Regenerate", tint = drxColors.neonCyan)
      }
      IconButton(
        onClick = onDelete,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("ai_studio_item_delete_${item.id}"),
      ) {
        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = drxColors.alertCrimson)
      }
    }
  }
}
