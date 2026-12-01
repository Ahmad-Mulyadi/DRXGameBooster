package com.example.system

import com.example.data.db.GameEntity
import com.example.data.db.GameSessionEntity
import com.example.data.db.NetworkTestEntity
import com.example.data.model.GameCategory
import com.example.data.model.GamingAssistantDigest
import com.example.data.model.GamingAssistantTip
import com.example.data.model.GamingProfile
import com.example.data.model.SystemTelemetry
import java.util.Locale

object GamingAssistantEngine {

  fun buildDigest(
    selectedGame: GameEntity?,
    telemetry: SystemTelemetry,
    sessions: List<GameSessionEntity>,
    latestNetworkTest: NetworkTestEntity?,
    isIndo: Boolean,
  ): GamingAssistantDigest {
    val category =
      selectedGame?.let { g ->
        GameCategory.entries.firstOrNull { it.id.equals(g.category, ignoreCase = true) }
      } ?: GameCategory.ALL

    val tempC = telemetry.batteryInfo.temperatureC
    val batteryPct = telemetry.batteryInfo.levelPercent
    val freeRamMb = telemetry.memoryInfo.availBytes / (1024L * 1024L)
    val freeStorageMb = telemetry.storageInfo.freeBytes / (1024L * 1024L)

    val (recommendedProfile, profileReason) =
      when {
        tempC >= 41.5f ->
          GamingProfile.BALANCED to
            (if (isIndo) "Suhu baterai tinggi (${String.format(Locale.US, "%.1f°C", tempC)}); gunakan Balanced agar thermal lebih stabil."
            else "Battery temp is elevated (${String.format(Locale.US, "%.1f°C", tempC)}); Balanced helps avoid thermal throttling.")
        batteryPct in 1..22 && !telemetry.batteryInfo.isCharging ->
          GamingProfile.BATTERY_SAVER to
            (if (isIndo) "Baterai sisa $batteryPct%; aktifkan Battery Saver untuk sesi lebih panjang."
            else "Battery at $batteryPct%; switch to Battery Saver for longer unplugged play.")
        category == GameCategory.FPS || category == GameCategory.BATTLE_ROYALE || category == GameCategory.MOBA ->
          GamingProfile.PERFORMANCE to
            (if (isIndo) "Genre kompetitif terbaca (${category.name}): Performance menjaga responsivitas layar & DND aktif."
            else "Competitive genre (${category.name}): Performance enables DND & responsive display config.")
        else ->
          GamingProfile.BALANCED to
            (if (isIndo) "Kondisi perangkat seimbang untuk sesi reguler dan efisiensi baterai."
            else "Balanced condition for smooth casual sessions and thermal efficiency.")
      }

    val tips = mutableListOf<GamingAssistantTip>()
    when (category) {
      GameCategory.FPS, GameCategory.BATTLE_ROYALE -> {
        tips +=
          GamingAssistantTip(
            id = "fps_audio",
            title = if (isIndo) "Preset Audio Footsteps + Network" else "Footsteps Audio + Network Probe",
            body =
              if (isIndo) "Uji ping sebelum masuk ranked match dan gunakan preset suara FPS Footsteps untuk kejelasan arah langkah."
              else "Probe latency before ranked matches and pick FPS Footsteps EQ for clearer directional cues.",
            actionRoute = "tool_network",
            actionLabel = if (isIndo) "Uji Jaringan" else "Network Test",
          )
      }
      GameCategory.MOBA -> {
        tips +=
          GamingAssistantTip(
            id = "moba_focus",
            title = if (isIndo) "Fokus Tanpa Gangguan Notifikasi" else "Distraction-Free Teamfight Focus",
            body =
              if (isIndo) "Aktifkan DND dan DRX Floating HUD untuk memantau suhu dan baterai tanpa meninggalkan lobi match."
              else "Enable DND and DRX Floating HUD to monitor thermal & battery without leaving match lobby.",
            actionRoute = "tool_focus_mode",
            actionLabel = if (isIndo) "Mode Fokus" else "Focus Mode",
          )
      }
      GameCategory.RPG, GameCategory.RACING -> {
        tips +=
          GamingAssistantTip(
            id = "rpg_thermal",
            title = if (isIndo) "Kontrol Suhu & Refresh Rate" else "Thermal & Refresh Rate Balance",
            body =
              if (isIndo) "Game dunia terbuka membebani GPU dalam durasi panjang. Hindari bermain sambil mengisi daya."
              else "Long open-world or racing sessions warm the device. Avoid fast-charging while gaming.",
            actionRoute = "tool_thermal_guard",
            actionLabel = if (isIndo) "Thermal Guard" else "Thermal Guard",
          )
      }
      else -> {
        tips +=
          GamingAssistantTip(
            id = "general_precheck",
            title = if (isIndo) "Cek Pra-Main 1 Ketukan" else "1-Tap Pre-Game Readiness",
            body =
              if (isIndo) "Pastikan RAM, jaringan, penyimpanan, dan Floating HUD siap sebelum meluncurkan game."
              else "Verify RAM, network, storage, and Floating HUD state before launching any game.",
            actionRoute = "tool_pre_game_check",
            actionLabel = if (isIndo) "Pre-Game Check" else "Pre-Game Check",
          )
      }
    }

    tips +=
      GamingAssistantTip(
        id = "booster_quick",
        title = if (isIndo) "Optimasi Cache & Kecerahan" else "Safe Cache & Brightness Boost",
        body =
          if (isIndo) "RAM tersedia saat ini $freeRamMb MB. Jalankan Smart Booster untuk membersihkan cache internal DRX."
          else "Available RAM is $freeRamMb MB. Run Smart Booster to trim DRX internal cache and apply profile tweaks.",
        actionRoute = "tool_booster",
        actionLabel = if (isIndo) "Buka Booster" else "Open Booster",
      )

    tips +=
      GamingAssistantTip(
        id = "lag_diag",
        title = if (isIndo) "Deteksi Penyebab Stutter" else "Diagnose Frame Drops Honestly",
        body =
          if (isIndo) "Jika game terasa patah-patah, jalankan Lag Detective untuk melihat data RAM, termal, storage, dan jaringan."
          else "If experiencing stutter, run Lag Detective to inspect RAM, thermal API, storage, and network RTT.",
        actionRoute = "tool_lag_detective",
        actionLabel = if (isIndo) "Lag Detective" else "Lag Detective",
      )

    val liveAlerts = mutableListOf<String>()
    if (tempC >= 40.5f) {
      liveAlerts +=
        if (isIndo) "Peringatan Suhu: Sensor baterai ${String.format(Locale.US, "%.1f°C", tempC)}. Disarankan jeda pendinginan."
        else "Thermal Alert: Battery sensor at ${String.format(Locale.US, "%.1f°C", tempC)}. Cool down briefly."
    }
    if (batteryPct in 1..20 && !telemetry.batteryInfo.isCharging) {
      liveAlerts +=
        if (isIndo) "Baterai Rendah ($batteryPct%): Segera hubungkan pengisi daya atau aktifkan Battery Saver."
        else "Low Battery ($batteryPct%): Connect charger or switch to Battery Saver."
    }
    if (freeStorageMb in 1L..1024L) {
      liveAlerts +=
        if (isIndo) "Storage Menipis ($freeStorageMb MB tersisa): Rekaman layar atau cache shader game berisiko melambat."
        else "Low Storage ($freeStorageMb MB free): Screen recording and game shader caching may slow down."
    }
    if (telemetry.memoryInfo.lowMemory || telemetry.memoryInfo.usedPercent >= 88f) {
      liveAlerts +=
        if (isIndo) "Tekanan RAM Tinggi (${freeRamMb} MB bebas): Tutup aplikasi lain sebelum membuka game."
        else "High RAM Pressure ($freeRamMb MB free): Close unused background apps before launching."
    }

    val netSummary =
      when {
        !telemetry.networkSnapshot.isConnected ->
          if (isIndo) "Offline — tidak ada koneksi aktif." else "Offline — no active network."
        latestNetworkTest != null ->
          String.format(
            Locale.US,
            "%s • Ping %.0f ms • Jitter %.1f ms • Score %d/100",
            telemetry.networkSnapshot.transportType,
            latestNetworkTest.pingMs,
            latestNetworkTest.jitterMs,
            latestNetworkTest.stabilityScore,
          )
        else ->
          "${telemetry.networkSnapshot.transportType} (${telemetry.networkSnapshot.networkSubType}) • " +
            if (isIndo) "Belum ada uji ping baru." else "No recent latency probe yet."
      }

    val lastSession = sessions.maxByOrNull { it.endedAt }
    val lastSessionSummary =
      if (lastSession != null) {
        val drain = (lastSession.batteryStartPercent - lastSession.batteryEndPercent).coerceAtLeast(0)
        val durText = TimeAndSizeFormatters.formatDurationCompact(lastSession.durationMs, isIndo)
        if (isIndo) {
          "${lastSession.gameName} • $durText • Kuras $drain% • Puncak ${String.format(Locale.US, "%.1f°C", lastSession.peakTempC)}"
        } else {
          "${lastSession.gameName} • $durText • -$drain% bat • Peak ${String.format(Locale.US, "%.1f°C", lastSession.peakTempC)}"
        }
      } else {
        if (isIndo) "Belum ada sesi tercatat. Buka game melalui DRX untuk analisis."
        else "No recorded sessions yet. Launch a game from DRX to build telemetry."
      }

    val troubleshooting =
      if (isIndo) {
        listOf(
          "Floating HUD tidak muncul di atas game" to "Pastikan izin Overlay aktif dan atur baterai DRX ke Unrestricted agar tidak dihentikan OS.",
          "FPS terasa turun di pertengahan match" to "Periksa suhu baterai (Thermal Guard) dan hentikan pengisian daya saat bermain.",
          "Ping naik mendadak / packet loss" to "Pindah ke Wi-Fi 5GHz dan cek tab Network Lab untuk memantau jitter & loss.",
          "CPU usage tampil OS Restricted" to "Android 8+ memblokir /proc/stat bagi aplikasi non-root. Gunakan RAM, Thermal & FPS sebagai patokan akurat.",
        )
      } else {
        listOf(
          "Floating HUD disappears over games" to "Grant Display Over Other Apps and set DRX battery optimization to Unrestricted.",
          "FPS drops mid-match" to "Check Thermal Guard temperature and avoid charging while playing.",
          "Sudden ping spikes or loss" to "Switch to 5GHz Wi-Fi and run Network Lab to inspect jitter and packet loss.",
          "CPU load shows OS Restricted" to "Android 8+ blocks /proc/stat for non-root apps. Rely on RAM, Thermal API, and UI FPS.",
        )
      }

    return GamingAssistantDigest(
      targetGameName = selectedGame?.appName,
      targetCategory = category,
      recommendedProfile = recommendedProfile,
      profileReason = profileReason,
      contextTips = tips,
      liveAlerts = liveAlerts,
      networkSummary = netSummary,
      lastSessionSummary = lastSessionSummary,
      troubleshootingItems = troubleshooting,
    )
  }
}
