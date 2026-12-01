package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.db.RemoteAnnouncementEntity
import com.example.data.remote.DrxControlRemoteRepository
import com.example.ui.theme.InterFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DrxPurpleBlackDeep = Color(0xFF0A0614)
private val DrxPurpleBlackCard = Color(0xFF140C26)
private val DrxVioletNeon = Color(0xFF9D4EDD)
private val DrxVioletGlow = Color(0xFFC77DFF)
private val DrxVioletBorder = Color(0xFF5A189A)
private val DrxLavenderMuted = Color(0xFFC8B6E2)

fun formatRemoteAnnouncementDate(timestampMs: Long): String {
  if (timestampMs <= 0L) return "Baru saja"
  return SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(timestampMs))
}

@Composable
fun DrxLiveAnnouncementModal(
  announcement: RemoteAnnouncementEntity?,
  animationsEnabled: Boolean,
  onDismiss: (RemoteAnnouncementEntity) -> Unit,
  onActionClick: (RemoteAnnouncementEntity) -> Unit,
) {
  var visible by remember(announcement?.id) { mutableStateOf(false) }
  LaunchedEffect(announcement?.id) {
    visible = announcement != null
  }
  if (announcement == null) return

  Dialog(
    onDismissRequest = { onDismiss(announcement) },
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    AnimatedVisibility(
      visible = visible,
      enter = if (animationsEnabled) fadeIn() + scaleIn(initialScale = 0.92f) else fadeIn(),
      exit = if (animationsEnabled) fadeOut() + scaleOut(targetScale = 0.94f) else fadeOut(),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
      ) {
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .border(
              width = 1.2.dp,
              brush = Brush.linearGradient(listOf(DrxVioletGlow, DrxVioletBorder, DrxVioletNeon)),
              shape = RoundedCornerShape(24.dp),
            )
            .testTag("drx_live_announcement_modal"),
          shape = RoundedCornerShape(24.dp),
          color = DrxPurpleBlackCard,
          tonalElevation = 12.dp,
          shadowElevation = 18.dp,
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .verticalScroll(rememberScrollState()),
          ) {
            // Premium Dark Purple-Black -> Neon Violet Gradient Header
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .background(
                  Brush.horizontalGradient(
                    colors = listOf(Color(0xFF240046), Color(0xFF5A189A), Color(0xFF7B2CBF))
                  )
                )
                .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Image(
                  painter = painterResource(id = R.drawable.drx_logo_noborder),
                  contentDescription = "DRX Logo",
                  contentScale = ContentScale.Fit,
                  modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(DrxPurpleBlackDeep.copy(alpha = 0.65f))
                    .padding(4.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Surface(
                      shape = RoundedCornerShape(8.dp),
                      color = DrxVioletGlow.copy(alpha = 0.22f),
                    ) {
                      Text(
                        text = announcement.category,
                        color = Color(0xFFF3E8FF),
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                      )
                    }
                    if (announcement.priority == "URGENT" || announcement.priority == "HIGH") {
                      Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFF4D6D).copy(alpha = 0.24f),
                      ) {
                        Text(
                          text = announcement.priority,
                          color = Color(0xFFFFB3C1),
                          fontFamily = InterFamily,
                          fontWeight = FontWeight.Bold,
                          fontSize = 10.sp,
                          modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                      }
                    }
                  }
                  Spacer(modifier = Modifier.height(3.dp))
                  Text(
                    text = "DRX LIVE ANNOUNCEMENT",
                    color = Color(0xFFE0AAFF),
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                  )
                }
                IconButton(
                  onClick = { onDismiss(announcement) },
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("live_announcement_close_btn"),
                ) {
                  Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Tutup pengumuman",
                    tint = Color.White,
                  )
                }
              }
            }

            // Optional HTTPS Banner Image (never awkwardly cropped)
            if (DrxControlRemoteRepository.isSafeHttpsImageUrl(announcement.imageUrl)) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 14.dp)
                  .clip(RoundedCornerShape(16.dp))
                  .background(DrxPurpleBlackDeep)
                  .border(1.dp, DrxVioletBorder.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
              ) {
                SubcomposeAsyncImage(
                  model = announcement.imageUrl,
                  contentDescription = announcement.title,
                  contentScale = ContentScale.Fit,
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 240.dp),
                  loading = {
                    Box(
                      modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                      contentAlignment = Alignment.Center,
                    ) {
                      CircularProgressIndicator(
                        color = DrxVioletGlow,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(28.dp),
                      )
                    }
                  },
                  error = {
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.Center,
                    ) {
                      Icon(
                        imageVector = Icons.Default.Campaign,
                        contentDescription = null,
                        tint = DrxVioletGlow,
                        modifier = Modifier.size(20.dp),
                      )
                      Spacer(modifier = Modifier.width(8.dp))
                      Text(
                        text = "Banner tidak tersedia offline",
                        color = DrxLavenderMuted,
                        fontFamily = InterFamily,
                        fontSize = 12.sp,
                      )
                    }
                  },
                )
              }
            } else {
              Spacer(modifier = Modifier.height(14.dp))
            }

            // Content Body
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
              Text(
                text = announcement.title,
                color = Color.White,
                fontFamily = InterFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                lineHeight = 25.sp,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Default.Schedule,
                  contentDescription = null,
                  tint = DrxVioletGlow,
                  modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = formatRemoteAnnouncementDate(announcement.publishedAt),
                  color = DrxLavenderMuted,
                  fontFamily = InterFamily,
                  fontWeight = FontWeight.Medium,
                  fontSize = 12.sp,
                )
              }
              Spacer(modifier = Modifier.height(12.dp))
              Text(
                text = announcement.description,
                color = Color(0xFFEDE4FA),
                fontFamily = InterFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 21.sp,
              )
              Spacer(modifier = Modifier.height(18.dp))

              // Action & Close buttons
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                OutlinedButton(
                  onClick = { onDismiss(announcement) },
                  modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("live_announcement_dismiss_btn"),
                  shape = RoundedCornerShape(14.dp),
                  border = androidx.compose.foundation.BorderStroke(1.dp, DrxVioletBorder),
                ) {
                  Text(
                    text = "Tutup",
                    color = Color(0xFFE0AAFF),
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.SemiBold,
                  )
                }

                if (
                  announcement.buttonText.isNotBlank() &&
                  DrxControlRemoteRepository.isSafeActionUrl(announcement.buttonUrl)
                ) {
                  Button(
                    onClick = { onActionClick(announcement) },
                    modifier = Modifier
                      .weight(1.3f)
                      .heightIn(min = 48.dp)
                      .testTag("live_announcement_action_btn"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                      containerColor = DrxVioletNeon,
                      contentColor = Color.White,
                    ),
                  ) {
                    Text(
                      text = announcement.buttonText,
                      fontFamily = InterFamily,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                      imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun DrxMaintenanceBanner(
  title: String,
  description: String,
  eta: String,
  onOpenDetail: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onOpenDetail,
    modifier = modifier
      .fillMaxWidth()
      .border(1.dp, DrxVioletNeon.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
      .testTag("drx_maintenance_banner"),
    shape = RoundedCornerShape(16.dp),
    color = DrxPurpleBlackCard,
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(CircleShape)
          .background(DrxVioletNeon.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Default.Build,
          contentDescription = null,
          tint = DrxVioletGlow,
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title.ifBlank { "DRX Control Maintenance" },
          color = Color.White,
          fontFamily = InterFamily,
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp,
        )
        if (description.isNotBlank()) {
          Text(
            text = description,
            color = DrxLavenderMuted,
            fontFamily = InterFamily,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (eta.isNotBlank()) {
          Text(
            text = "Estimasi selesai: $eta",
            color = DrxVioletGlow,
            fontFamily = InterFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
          )
        }
      }
    }
  }
}

@Composable
fun DrxMaintenanceScreen(
  title: String,
  description: String,
  eta: String,
  isSyncing: Boolean,
  onRecheck: () -> Unit,
  onContinueOffline: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(DrxPurpleBlackDeep, Color(0xFF1A0933), DrxPurpleBlackDeep)
        )
      )
      .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 520.dp)
        .border(1.2.dp, DrxVioletNeon.copy(alpha = 0.65f), RoundedCornerShape(24.dp))
        .testTag("drx_maintenance_screen"),
      shape = RoundedCornerShape(24.dp),
      color = DrxPurpleBlackCard,
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Image(
          painter = painterResource(id = R.drawable.drx_logo_noborder),
          contentDescription = "DRX Logo",
          modifier = Modifier.size(64.dp),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = DrxVioletNeon.copy(alpha = 0.22f),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Default.Warning,
              contentDescription = null,
              tint = DrxVioletGlow,
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "MAINTENANCE MODE",
              color = DrxVioletGlow,
              fontFamily = InterFamily,
              fontWeight = FontWeight.Bold,
              fontSize = 11.sp,
            )
          }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
          text = title.ifBlank { "Pemeliharaan Sistem DRX" },
          color = Color.White,
          fontFamily = InterFamily,
          fontWeight = FontWeight.Bold,
          fontSize = 21.sp,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text =
            description.ifBlank {
              "Layanan sinkronisasi DRX sedang dalam pemeliharaan. Fitur optimasi lokal perangkat tetap tersedia."
            },
          color = DrxLavenderMuted,
          fontFamily = InterFamily,
          fontSize = 14.sp,
          lineHeight = 20.sp,
          textAlign = TextAlign.Center,
        )
        if (eta.isNotBlank()) {
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = "Estimasi selesai: $eta",
            color = Color(0xFFE0AAFF),
            fontFamily = InterFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
          )
        }
        Spacer(modifier = Modifier.height(22.dp))
        Button(
          onClick = onRecheck,
          enabled = !isSyncing,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("maintenance_recheck_btn"),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(containerColor = DrxVioletNeon),
        ) {
          if (isSyncing) {
            CircularProgressIndicator(
              color = Color.White,
              strokeWidth = 2.dp,
              modifier = Modifier.size(18.dp),
            )
          } else {
            Icon(imageVector = Icons.Default.Refresh, contentDescription = null)
          }
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = if (isSyncing) "Memeriksa Status..." else "Cek Status Sekarang",
            fontFamily = InterFamily,
            fontWeight = FontWeight.Bold,
          )
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
          onClick = onContinueOffline,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("maintenance_offline_btn"),
          shape = RoundedCornerShape(14.dp),
          border = androidx.compose.foundation.BorderStroke(1.dp, DrxVioletBorder),
        ) {
          Text(
            text = "Lanjutkan Mode Lokal",
            color = Color(0xFFE0AAFF),
            fontFamily = InterFamily,
            fontWeight = FontWeight.Medium,
          )
        }
      }
    }
  }
}
