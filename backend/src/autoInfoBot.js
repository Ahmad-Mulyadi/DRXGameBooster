export const AUTO_INFO_CATALOG = [
  // A. Gaming Performance Tips
  {
    key: "tips_fps_vs_hz",
    group: "GAMING_TIPS",
    category: "GAMING_TIPS",
    title: "Selaraskan Refresh Rate & Frame Target",
    description:
      "Gunakan Display Intelligence di DRX untuk memeriksa mode Hz layar yang didukung perangkat. Menyesuaikan target FPS in-game dengan refresh rate stabil membantu menjaga konsistensi frame pacing.",
    deepLink: "drx://tool_display",
  },
  {
    key: "tips_ram_headroom",
    group: "GAMING_TIPS",
    category: "GAMING_TIPS",
    title: "Sisakan Ruang RAM Sebelum Sesi Berat",
    description:
      "Tutup aplikasi berat dari Recent Apps sebelum meluncurkan game agar sistem Android tidak memicu low-memory killer di tengah pertandingan.",
    deepLink: "drx://tool_booster",
  },
  {
    key: "tips_graphics_stability",
    group: "GAMING_TIPS",
    category: "GAMING_TIPS",
    title: "Prioritaskan Stabilitas Grafis Daripada Beban Maksimal",
    description:
      "Jika perangkat cepat hangat, turunkan kualitas bayangan atau resolusi render satu tingkat untuk mencegah thermal throttling OS selama sesi panjang.",
    deepLink: "drx://tool_gaming_assistant",
  },
  {
    key: "tips_battery_charging",
    group: "GAMING_TIPS",
    category: "GAMING_TIPS",
    title: "Hindari Bermain Sambil Fast-Charging Bila Suhu Naik",
    description:
      "Pengisian cepat menambah panas baterai bersamaan dengan beban GPU. Pantau suhu baterai melalui DRX Thermal Guard dan istirahatkan perangkat bila melewati ambang hangat.",
    deepLink: "drx://tool_thermal_guard",
  },

  // B. DRX Feature Education
  {
    key: "edu_live_hud",
    group: "FEATURE_NEWS",
    category: "FEATURE_NEWS",
    title: "Panduan DRX Control Island & Live HUD",
    description:
      "Aktifkan Floating Control Center untuk menggeser panel cepat dari tepi layar saat bermain—akses cepat kalkulator mini, pengatur profil, tangkapan layar, dan monitor telemetri real-time.",
    deepLink: "drx://tool_sidebar",
  },
  {
    key: "edu_lag_detective",
    group: "FEATURE_NEWS",
    category: "FEATURE_NEWS",
    title: "Gunakan DRX Lag Detective Saat Stutter Terjadi",
    description:
      "DRX Lag Detective memeriksa tekanan RAM, status thermal Android, ruang penyimpanan bebas, serta latensi jaringan dalam satu analisis 6-bagian terstruktur.",
    deepLink: "drx://tool_lag_detective",
  },
  {
    key: "edu_capture_studio",
    group: "FEATURE_NEWS",
    category: "FEATURE_NEWS",
    title: "Rekam Gameplay & Screenshot Tanpa Watermark",
    description:
      "DRX Pro Recorder dan Screenshot Studio menyimpan hasil rekaman MP4 dan tangkapan PNG/JPEG langsung ke MediaStore Android Anda di folder DRXGameBooster.",
    deepLink: "drx://tool_screen_recorder",
  },
  {
    key: "edu_session_intel",
    group: "FEATURE_NEWS",
    category: "FEATURE_NEWS",
    title: "Cek Game Health Score di Session Intelligence",
    description:
      "Setelah bermain, buka Session Intelligence untuk membandingkan durasi, perubahan baterai, puncak suhu, dan mengekspor laporan sesi dalam format TXT atau JSON.",
    deepLink: "drx://tool_session_intelligence",
  },
  {
    key: "edu_storage_inspector",
    group: "FEATURE_NEWS",
    category: "FEATURE_NEWS",
    title: "Pantau Pertumbuhan Cache Game di Storage Inspector",
    description:
      "DRX Smart Storage Inspector menampilkan rincian ukuran App, Data, Cache, serta perubahan ukuran sejak pemindaian sebelumnya (membutuhkan izin Usage Access).",
    deepLink: "drx://tool_storage_inspector",
  },

  // C. Device Care
  {
    key: "care_thermal_health",
    group: "DEVICE_CARE",
    category: "GENERAL",
    title: "Tips Perawatan Suhu Perangkat Saat Gaming",
    description:
      "Lepas casing tebal saat bermain di ruangan hangat dan beri jeda pendinginan antar sesi panjang agar kesehatan baterai dan kenyamanan genggam tetap terjaga.",
    deepLink: "drx://tool_thermal_guard",
  },
  {
    key: "care_storage_free",
    group: "DEVICE_CARE",
    category: "GENERAL",
    title: "Jaga Ruang Penyimpanan Internal Minimal 15% Kosong",
    description:
      "Penyimpanan flash yang hampir penuh memperlambat penulisan asset game dan rekaman video. Periksa kapasitas bebas secara berkala lewat DRX Storage Inspector.",
    deepLink: "drx://tool_storage_inspector",
  },
  {
    key: "care_background_apps",
    group: "DEVICE_CARE",
    category: "GAMING_TIPS",
    title: "Deteksi Aktivitas Latar Belakang Sebelum Match",
    description:
      "Sinkronisasi cloud atau unduhan latar belakang dapat memicu lonjakan ping. Jalankan Pre-Game Check dan Network Monitor sebelum masuk mode kompetitif.",
    deepLink: "drx://tool_pre_game_check",
  },

  // D. Security Education
  {
    key: "sec_permissions",
    group: "SECURITY",
    category: "SECURITY",
    title: "Edukasi Privasi & Izin Minimal DRX",
    description:
      "DRX GAME TURBO PRO bekerja tanpa akses Root dan tanpa AccessibilityService pengintip layar. Anda dapat memeriksa setiap izin dan log auditnya di Security & Privacy Center.",
    deepLink: "drx://tool_security_privacy",
  },
  {
    key: "sec_apk_verify",
    group: "SECURITY",
    category: "SECURITY",
    title: "Verifikasi SHA-256 Sebelum Memasang Update APK",
    description:
      "Selalu pastikan pembaruan DRX berasal dari kanal resmi dan lolos verifikasi SHA-256 serta tanda tangan paket di DRX Update Center.",
    deepLink: "drx://tool_update_center",
  },

  // E. DRX News
  {
    key: "news_control_v135",
    group: "DRX_NEWS",
    category: "FEATURE_NEWS",
    title: "DRX v1.35.0: Control System, Gaming Assistant & Security Center",
    description:
      "Versi v1.35.0 menghadirkan DRX Gaming Assistant, Security & Privacy Center, Upload Speed test, Live Announcement Center, serta peningkatan HUD & Customization Studio.",
    deepLink: "drx://tool_update_news",
  },
];

export function pickNextAutoInfoItem({ enabledCategories = [], recentKeys = [], categoryFilter = null }) {
  const allowedGroups = new Set(
    enabledCategories.length > 0
      ? enabledCategories
      : ["GAMING_TIPS", "FEATURE_NEWS", "DEVICE_CARE", "SECURITY", "DRX_NEWS"]
  );
  let pool = AUTO_INFO_CATALOG.filter((item) => allowedGroups.has(item.group));
  if (categoryFilter) {
    const filtered = pool.filter(
      (item) => item.group === categoryFilter || item.category === categoryFilter
    );
    if (filtered.length > 0) pool = filtered;
  }
  if (pool.length === 0) pool = AUTO_INFO_CATALOG;

  const recentSet = new Set(recentKeys.slice(-8));
  const fresh = pool.filter((item) => !recentSet.has(item.key));
  const candidates = fresh.length > 0 ? fresh : pool;
  return candidates[Math.floor(Math.random() * candidates.length)];
}
