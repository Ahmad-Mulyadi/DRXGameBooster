package com.example.system

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.db.DrxDatabase
import com.example.data.db.DrxRepository
import com.example.data.db.RemoteAnnouncementEntity
import com.example.data.prefs.DrxPreferences
import com.example.data.remote.DrxControlRemoteRepository
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

class DrxRemoteSyncWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    return try {
      val context = applicationContext
      val prefsStore = DrxPreferences(context)
      val prefs = prefsStore.prefsFlow.first()
      val repository = DrxRepository(DrxDatabase.getInstance(context))

      val result =
        DrxControlRemoteRepository.syncBootstrap(
          context = context,
          prefs = prefs,
          prefsStore = prefsStore,
          repository = repository,
        )

      if (
        prefs.announcementsEnabled &&
        prefs.remoteAnnouncementEnabled &&
        result.newlyAddedIds.isNotEmpty() &&
        hasNotificationPermission(context)
      ) {
        val newest =
          result.announcements.firstOrNull { it.id in result.newlyAddedIds && it.enabled && !it.isDismissed }
        if (newest != null) {
          postLiveAnnouncementNotification(context, newest, prefs.announcementSoundEnabled)
        }
      }
      Result.success()
    } catch (_: Throwable) {
      Result.success()
    }
  }

  private fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  private fun postLiveAnnouncementNotification(
    context: Context,
    item: RemoteAnnouncementEntity,
    globalSoundEnabled: Boolean,
  ) {
    val nm = context.getSystemService(NotificationManager::class.java) ?: return
    val useSound = globalSoundEnabled && item.soundEnabled
    val channelId = if (useSound) CHANNEL_ID_SOUND else CHANNEL_ID_SILENT
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel =
        NotificationChannel(
          channelId,
          "DRX Live Announcements",
          if (useSound) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
          description = "Pengumuman resmi & rilis terbaru dari DRX Control System"
          if (!useSound) setSound(null, null)
          else setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), null)
        }
      nm.createNotificationChannel(channel)
    }

    val route =
      if (item.buttonUrl.startsWith("drx://")) item.buttonUrl.removePrefix("drx://")
      else "announcement_center"
    val intent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra("open_route", route)
      }
    val reqCode = item.id.hashCode() and 0x7FFFFFFF
    val pi =
      PendingIntent.getActivity(
        context,
        reqCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val builder =
      NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.drawable.ic_drx_notification)
        .setContentTitle("[${item.category}] ${item.title}")
        .setContentText(item.description)
        .setStyle(NotificationCompat.BigTextStyle().bigText(item.description))
        .setContentIntent(pi)
        .setAutoCancel(true)
        .setPriority(
          if (item.priority == "URGENT" || item.priority == "HIGH") {
            NotificationCompat.PRIORITY_HIGH
          } else {
            NotificationCompat.PRIORITY_DEFAULT
          }
        )
    if (!useSound) {
      builder.setSilent(true)
    }
    nm.notify(9600 + (reqCode % 400), builder.build())
  }

  companion object {
    private const val UNIQUE_WORK_NAME = "drx_remote_control_sync_periodic"
    private const val CHANNEL_ID_SOUND = "drx_live_announcements_sound"
    private const val CHANNEL_ID_SILENT = "drx_live_announcements_silent"

    fun enqueuePeriodic(context: Context) {
      try {
        val constraints =
          Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request =
          PeriodicWorkRequestBuilder<DrxRemoteSyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context)
          .enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
          )
      } catch (_: Throwable) {
      }
    }
  }
}
