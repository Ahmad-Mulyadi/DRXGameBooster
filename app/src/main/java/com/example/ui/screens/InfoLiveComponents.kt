package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.InfoLiveFilter
import com.example.data.model.InfoLiveItem
import com.example.ui.theme.DrxAnimatedModalContainer
import com.example.ui.theme.DrxCustomModal
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxHairlineDivider
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.DrxTypographyTokens
import com.example.ui.theme.LocalDrxColors

@Composable
fun InfoLiveShimmerSkeletonList(
  animationsEnabled: Boolean,
  count: Int = 3,
) {
  val drxColors = LocalDrxColors.current
  val shimmerShift =
    if (animationsEnabled) {
      val transition = rememberInfiniteTransition(label = "info_live_shimmer")
      val anim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmer_x",
      )
      anim
    } else {
      300f
    }

  val brush =
    Brush.linearGradient(
      colors =
        listOf(
          drxColors.cardSurface.copy(alpha = 0.72f),
          drxColors.elevatedSurface.copy(alpha = 0.96f),
          drxColors.cardSurface.copy(alpha = 0.72f),
        ),
      start = Offset(shimmerShift - 300f, 0f),
      end = Offset(shimmerShift, 220f),
    )

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    repeat(count) { idx ->
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(brush)
            .border(1.dp, drxColors.glassBorder, RoundedCornerShape(20.dp))
            .padding(14.dp)
            .testTag("info_live_shimmer_$idx"),
      ) {
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .height(110.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(drxColors.elevatedSurface.copy(alpha = 0.5f)),
        )
        Spacer(Modifier.height(10.dp))
        Box(
          modifier =
            Modifier
              .fillMaxWidth(0.65f)
              .height(16.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(drxColors.elevatedSurface.copy(alpha = 0.65f)),
        )
        Spacer(Modifier.height(8.dp))
        Box(
          modifier =
            Modifier
              .fillMaxWidth(0.92f)
              .height(12.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(drxColors.elevatedSurface.copy(alpha = 0.45f)),
        )
      }
    }
  }
}

@Composable
fun InfoLiveArticleCard(
  item: InfoLiveItem,
  selectionMode: Boolean,
  isSelected: Boolean,
  onCardClick: () -> Unit,
  onToggleSelect: () -> Unit,
  onQuickMarkRead: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val drxColors = LocalDrxColors.current
  val accent =
    when {
      isSelected -> drxColors.neonCyan
      item.isPinnedImportant || !item.isRead -> drxColors.electricBlue
      item.filterCategory == InfoLiveFilter.SYSTEM_STATUS -> drxColors.optimalGreen
      else -> drxColors.glassBorder
    }

  DrxGlassCard(
    accentColor = accent,
    highlighted = !item.isRead || isSelected,
    cornerRadius = 20.dp,
    contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
    onClick = { if (selectionMode) onToggleSelect() else onCardClick() },
    modifier = modifier.testTag("info_live_item_${item.key}"),
  ) {
    if (item.imageUrl.startsWith("https://", ignoreCase = true) || item.bannerDrawableRes != null) {
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 7.5f)
            .clip(RoundedCornerShape(14.dp))
            .background(drxColors.secondaryBg),
      ) {
        if (item.imageUrl.startsWith("https://", ignoreCase = true)) {
          AsyncImage(
            model = item.imageUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth(),
          )
        } else if (item.bannerDrawableRes != null) {
          Image(
            painter = painterResource(item.bannerDrawableRes),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        Row(
          modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          DrxStatusPill(text = item.badgeText, color = drxColors.neonCyan)
          if (!item.isRead) {
            DrxStatusPill(text = "NEW", color = drxColors.optimalGreen)
          }
        }
      }
      Spacer(Modifier.height(10.dp))
    } else {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          DrxStatusPill(text = item.badgeText, color = drxColors.neonCyan)
          if (!item.isRead) {
            DrxStatusPill(text = "NEW", color = drxColors.optimalGreen)
          }
        }
      }
      Spacer(Modifier.height(8.dp))
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (!item.isRead) {
            Box(
              modifier =
                Modifier
                  .size(8.dp)
                  .clip(CircleShape)
                  .background(drxColors.neonCyan),
            )
            Spacer(Modifier.width(6.dp))
          }
          Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Spacer(Modifier.height(4.dp))
        Text(
          text = item.summary,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (selectionMode) {
        IconButton(
          onClick = onToggleSelect,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("info_live_select_${item.key}"),
        ) {
          Icon(
            imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = if (isSelected) "Selected" else "Unselected",
            tint = if (isSelected) drxColors.neonCyan else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else if (!item.isRead) {
        IconButton(
          onClick = onQuickMarkRead,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("info_live_read_${item.key}"),
        ) {
          Icon(
            imageVector = Icons.Default.MarkEmailRead,
            contentDescription = "Mark Read",
            tint = drxColors.neonCyan,
          )
        }
      }
    }

    Spacer(Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = item.timestampLabel,
        style = DrxTypographyTokens.caption,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = item.filterCategory.labelEn.uppercase(),
        style = DrxTypographyTokens.caption.copy(fontWeight = FontWeight.SemiBold),
        color = drxColors.electricBlue,
      )
    }
  }
}

@Composable
fun InfoLiveDetailModal(
  item: InfoLiveItem,
  isIndo: Boolean,
  onActionClick: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val drxColors = LocalDrxColors.current
  DrxCustomModal(
    title = item.title,
    onDismiss = onDismiss,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(max = 460.dp)
          .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        DrxStatusPill(text = item.badgeText, color = drxColors.neonCyan)
        Text(
          text = item.timestampLabel,
          style = DrxTypographyTokens.caption,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      if (item.imageUrl.startsWith("https://", ignoreCase = true)) {
        AsyncImage(
          model = item.imageUrl,
          contentDescription = item.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)),
        )
      } else if (item.bannerDrawableRes != null) {
        Image(
          painter = painterResource(item.bannerDrawableRes),
          contentDescription = item.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)),
        )
      }

      Text(
        text = item.fullBody.ifBlank { item.summary },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )

      if (item.bullets.isNotEmpty()) {
        DrxHairlineDivider()
        item.bullets.forEach { bullet ->
          Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
            Icon(
              imageVector = Icons.Default.CheckCircle,
              contentDescription = null,
              tint = drxColors.optimalGreen,
              modifier = Modifier.padding(top = 2.dp).size(15.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = bullet,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      if (item.actionLabel.isNotBlank() && item.actionRouteOrUrl.isNotBlank()) {
        Spacer(Modifier.height(4.dp))
        DrxPrimaryButton(
          label = item.actionLabel,
          icon = Icons.AutoMirrored.Filled.OpenInNew,
          onClick = {
            onActionClick(item.actionRouteOrUrl)
            onDismiss()
          },
          modifier = Modifier.fillMaxWidth().testTag("info_live_modal_action_btn"),
        )
      }

      DrxSecondaryButton(
        label = if (isIndo) "Tutup" else "Close",
        onClick = onDismiss,
        modifier = Modifier.fillMaxWidth().testTag("info_live_modal_close_btn"),
      )
    }
  }
}
