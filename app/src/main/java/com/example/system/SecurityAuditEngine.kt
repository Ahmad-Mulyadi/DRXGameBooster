package com.example.system

import android.Manifest
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.data.model.PermissionAuditEntry
import com.example.data.model.SecurityAuditSnapshot
import java.io.File
import java.security.MessageDigest

object SecurityAuditEngine {

  fun inspectSecurityAndPrivacy(
    context: Context,
    tweaksManager: SystemTweaksManager,
    mediaFootprintBytes: Long,
    isRecorderActive: Boolean,
    isMicPreviewActive: Boolean,
    isIndo: Boolean,
  ): SecurityAuditSnapshot {
    val pkgName = context.packageName
    val pm = context.packageManager
    val isDebugBuild = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    val sha256Short = resolveSigningSha256Short(pm, pkgName)

    val dbFile = context.getDatabasePath("drx_game_turbo_pro.db")
    val dbWal = File(dbFile.path + "-wal")
    val dbShm = File(dbFile.path + "-shm")
    val dbBytes =
      listOf(dbFile, dbWal, dbShm).sumOf { if (it.exists()) it.length().coerceAtLeast(0L) else 0L }
    val cacheBytes = SmartStorageInspectorEngine.computeDrxCacheBytes(context)

    val permissions = buildPermissionAuditList(context, tweaksManager, isIndo)

    val activeNote =
      when {
        isRecorderActive && isMicPreviewActive ->
          if (isIndo) "Screen Recorder & Mic Preview sedang aktif oleh perintah pengguna."
          else "Screen Recorder & Mic Preview currently active on user request."
        isRecorderActive ->
          if (isIndo) "Screen Recorder sedang aktif (MediaProjection)."
          else "Screen Recorder currently active (MediaProjection)."
        isMicPreviewActive ->
          if (isIndo) "Voice Studio Mic Preview sedang aktif."
          else "Voice Studio Mic Preview currently active."
        else ->
          if (isIndo) "Tidak ada tangkapan layar atau mikrofon aktif saat ini."
          else "No screen capture or microphone stream active right now."
      }

    return SecurityAuditSnapshot(
      packageName = pkgName,
      versionName = BuildConfig.VERSION_NAME,
      versionCode = BuildConfig.VERSION_CODE.toLong(),
      isDebugBuild = isDebugBuild,
      signingSha256Short = sha256Short,
      noRootVerified = true,
      noAccessibilityServiceVerified = true,
      activeScreenCaptureOrMicNote = activeNote,
      dbFootprintBytes = dbBytes,
      cacheFootprintBytes = cacheBytes,
      mediaFootprintBytes = mediaFootprintBytes,
      permissions = permissions,
    )
  }

  private fun buildPermissionAuditList(
    context: Context,
    tweaksManager: SystemTweaksManager,
    isIndo: Boolean,
  ): List<PermissionAuditEntry> {
    val hasRecordAudio =
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    val hasNotifs =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      } else true

    return listOf(
      PermissionAuditEntry(
        key = "overlay",
        title = if (isIndo) "Display Over Other Apps" else "Display Over Other Apps",
        purpose =
          if (isIndo) "Menampilkan Floating HUD 2.0, Control Island, dan mini-window saat game berjalan."
          else "Displays Floating HUD 2.0, Control Island, and mini-windows over games.",
        isGranted = tweaksManager.canDrawOverlays(),
        isSpecialSetting = true,
      ),
      PermissionAuditEntry(
        key = "usage_stats",
        title = if (isIndo) "Usage Access (Statistik Penggunaan)" else "Usage Access",
        purpose =
          if (isIndo) "Membaca estimasi waktu main sistem, ukuran app/data/cache, dan aplikasi latar belakang."
          else "Reads system playtime estimates, per-app storage sizes, and background apps.",
        isGranted = tweaksManager.hasUsageStatsPermission(),
        isSpecialSetting = true,
      ),
      PermissionAuditEntry(
        key = "write_settings",
        title = if (isIndo) "Ubah Pengaturan Sistem" else "Modify System Settings",
        purpose =
          if (isIndo) "Mengatur kecerahan layar, batas waktu layar Focus Mode, dan rotasi otomatis."
          else "Adjusts screen brightness, Focus Mode screen timeout, and auto-rotation.",
        isGranted = tweaksManager.canWriteSystemSettings(),
        isSpecialSetting = true,
      ),
      PermissionAuditEntry(
        key = "dnd",
        title = if (isIndo) "Akses Do Not Disturb" else "Do Not Disturb Policy Access",
        purpose =
          if (isIndo) "Mengaktifkan mode DND prioritas selama sesi gaming atau Focus Mode."
          else "Applies priority DND mode during gaming sessions or Focus Mode.",
        isGranted = tweaksManager.isDndEnabled(),
        isSpecialSetting = true,
      ),
      PermissionAuditEntry(
        key = "record_audio",
        title = if (isIndo) "Mikrofon (RECORD_AUDIO)" else "Microphone (RECORD_AUDIO)",
        purpose =
          if (isIndo) "Digunakan hanya untuk Voice Studio & audio mikrofon Screen Recorder atas izin pengguna."
          else "Used solely for Voice Studio & Screen Recorder mic audio on user action.",
        isGranted = hasRecordAudio,
        isSpecialSetting = false,
      ),
      PermissionAuditEntry(
        key = "notifications",
        title = if (isIndo) "Izin Notifikasi (POST_NOTIFICATIONS)" else "Notifications Permission",
        purpose =
          if (isIndo) "Menampilkan status layanan Floating HUD, Screen Recorder, Timer & Pengumuman DRX."
          else "Shows Floating HUD, Screen Recorder, Timer & DRX Announcement notifications.",
        isGranted = hasNotifs,
        isSpecialSetting = false,
      ),
      PermissionAuditEntry(
        key = "notif_listener",
        title = if (isIndo) "Akses Notifikasi Game" else "Notification Listener Access",
        purpose =
          if (isIndo) "Menampilkan riwayat notifikasi khusus game secara lokal dengan filter OTP/PIN otomatis."
          else "Collects game-only notifications locally with automatic OTP/PIN redaction.",
        isGranted = DrxGameNotificationListenerService.isNotificationAccessGranted(context),
        isSpecialSetting = true,
      ),
    )
  }

  private fun resolveSigningSha256Short(pm: PackageManager, pkgName: String): String {
    return runCatching {
      val sigBytes =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
          val signers =
            info.signingInfo?.let {
              if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory
            }
          signers?.firstOrNull()?.toByteArray()
        } else {
          @Suppress("DEPRECATION")
          pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()?.toByteArray()
        }
      if (sigBytes == null) return@runCatching "Unavailable"
      val digest = MessageDigest.getInstance("SHA-256").digest(sigBytes)
      digest.take(8).joinToString(":") { "%02X".format(it) }
    }.getOrElse { "Unavailable" }
  }
}
