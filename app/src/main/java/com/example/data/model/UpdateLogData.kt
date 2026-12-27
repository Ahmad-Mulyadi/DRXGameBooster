package com.example.data.model

import androidx.annotation.DrawableRes
import com.example.R

object DrxUpdateHeroRegistry {

  @DrawableRes
  fun drawableForVersion(versionNumber: String): Int {
    val clean = versionNumber.trim().removePrefix("v").removePrefix("V")
    return when {
      clean.startsWith("1.60.0") || clean.startsWith("1.53.1") || clean.startsWith("1.53.0") || clean.startsWith("1.52.5") || clean.startsWith("1.51.3") ->
        R.drawable.img_update_hero_v151_3
      clean.startsWith("1.50.0") -> R.drawable.img_drx_v150_update_hero
      else -> R.drawable.img_drx_update_hero
    }
  }

  fun assetPathForVersion(versionNumber: String): String {
    val clean = versionNumber.trim().removePrefix("v").removePrefix("V")
    return when {
      clean.startsWith("1.60.0") || clean.startsWith("1.53.1") || clean.startsWith("1.53.0") || clean.startsWith("1.52.5") || clean.startsWith("1.51.3") ->
        "update/v1.51.3-update-hero.webp"
      else -> ""
    }
  }
}

enum class UpdateBadgeType(val label: String) {
  NEW_FEATURE("NEW FEATURE"),
  IMPROVEMENT("IMPROVEMENT"),
  FIXED("FIXED"),
  SECURITY("SECURITY"),
}

data class AppUpdateEntry(
  val versionNumber: String,
  val releaseDate: String,
  val title: String,
  val badges: List<UpdateBadgeType>,
  val newFeatures: List<String>,
  val improvements: List<String>,
  val bugFixes: List<String>,
  val performanceImprovements: List<String>,
  val additionalNotes: String,
)

object DrxUpdateCatalog {

  val entries: List<AppUpdateEntry> =
    listOf(
      AppUpdateEntry(
        versionNumber = "1.60.0",
        releaseDate = "2026-12-12",
        title = "DRX GAME TURBO PRO — PERFORMANCE & FLOATING EXPERIENCE UPDATE",
        badges = listOf(UpdateBadgeType.NEW_FEATURE, UpdateBadgeType.IMPROVEMENT, UpdateBadgeType.FIXED, UpdateBadgeType.SECURITY),
        newFeatures =
          listOf(
            "Menghadirkan gaya pemicu DRX Gaming Orb pada Floating HUD dengan ketahanan sesi saat membuka WhatsApp atau aplikasi lain melalui Freeform/Split-Screen jujur.",
            "Menghadirkan DRX AI Image Studio terpisah dengan pemilihan rasio aspek (1:1, 16:9, 9:16, 4:3), resolusi 1K/2K Pro, galeri riwayat Room v13, dan ekspor ke Galeri.",
            "Menambahkan Riwayat Uninstall Persisten di Room v13 serta mode Adaptif Perangkat (Auto / HP Ringan / Seimbang / Performa Maksimal) di Setelan.",
          ),
        improvements =
          listOf(
            "Memperbarui DRXBOT Gemini Chat dengan manajemen multi-percakapan persisten, streaming jawaban langsung, tombol hentikan generasi, dan lampiran telemetri nyata.",
            "Memperbarui layar startup AAA Game Loading dengan tips interaktif, batas waktu aman 15 detik, tombol Coba Lagi, serta lanjut mode aman.",
          ),
        bugFixes =
          listOf(
            "Memperbaiki alur Uninstaller Android agar mendeteksi pembatalan pengguna maupun penghapusan sukses dengan banner umpan balik akurat tanpa menghapus statistik arsip.",
            "Menutup celah akses fitur Pro pada akun berstatus kebijakan khusus (SPECIAL_ACCOUNT) melalui verifikasi Firestore & backend entitlement.",
          ),
        performanceImprovements =
          listOf(
            "Mengatur anggaran cache bitmap 4 MB (vs 16 MB), menonaktifkan partikel latar, meminimalkan animasi, dan menyesuaikan interval polling telemetri saat mode HP Ringan aktif.",
          ),
        additionalNotes =
          "Versi mayor v1.60.0 (versionCode 19) mempertahankan kompatibilitas migrasi Room v12 -> v13 tanpa kehilangan data lama dan 100% bebas fitur palsu.",
      ),
      AppUpdateEntry(
        versionNumber = "1.53.1",
        releaseDate = "2026-12-10",
        title = "Build Failure Repair, Privacy Cleanup & Android Keystore Security Hardening",
        badges = listOf(UpdateBadgeType.FIXED, UpdateBadgeType.SECURITY, UpdateBadgeType.IMPROVEMENT),
        newFeatures =
          listOf(
            "Menambahkan DrxKeystoreCryptoManager berbasis AndroidKeyStore AES-256-GCM untuk mengenkripsi data konfigurasi sensitif di DataStore secara lokal dengan migrasi transparan.",
          ),
        improvements =
          listOf(
            "Menerapkan Network Security Config resmi (HTTPS-only dengan pengecualian loopback pengujian lokal) dan membatasi aturan backup agar DataStore sensitif tidak ikut tercadangkan ke cloud.",
            "Memperbarui skrip build otomatis agar memeriksa kredensial penandatanganan Release sebelum menjalankan R8/assembleRelease sehingga proses build APK stabil dan tidak mengalami timeout.",
          ),
        bugFixes =
          listOf(
            "Menghapus seluruh alamat email pribadi yang sebelumnya tertanam di source code, UI, aturan Firestore, dan log aplikasi serta mengganti tampilan status akun menjadi non-PII.",
            "Menonaktifkan pencatatan URL query HTTP di OkHttp interceptor sehingga parameter kunci API tidak pernah muncul di Logcat.",
          ),
        performanceImprovements =
          listOf(
            "Menjaga ukuran dan kestabilan proses kompilasi serta verifikasi otomatis aapt2/apksigner untuk APK v1.53.1.",
          ),
        additionalNotes =
          "Versi v1.53.1 (versionCode 18) adalah patch keamanan dan keandalan build yang mempertahankan seluruh fitur Floating HUD, Dashboard 6 bagian, Room Profile Automation, dan Gemini DRXBOT.",
      ),
      AppUpdateEntry(
        versionNumber = "1.53.0",
        releaseDate = "2026-12-10",
        title = "Floating HUD Control Center Rework, Freeform App Launcher & Clean 6-Section Dashboard",
        badges = listOf(UpdateBadgeType.NEW_FEATURE, UpdateBadgeType.IMPROVEMENT, UpdateBadgeType.FIXED),
        newFeatures =
          listOf(
            "Merombak Floating HUD menjadi DRX Game Space Control Center 6 tab yang adaptif di orientasi portrait maupun landscape, lengkap dengan kontrol cepat kecerahan layar, volume media, rotasi layar, Do Not Disturb, izin notifikasi, dan session timer.",
            "Menghadirkan Peluncur Aplikasi Mengambang di Floating HUD untuk WhatsApp, Telegram, Browser, Kalkulator, Notes, Music Player, Gallery, File Manager, YouTube, dan aplikasi favorit tersemat menggunakan Android Freeform Window jika didukung sistem, dengan fallback multi-window/normal yang transparan tanpa simulasi palsu.",
          ),
        improvements =
          listOf(
            "Menyusun ulang Home Dashboard menjadi 6 bagian bersih dan fokus (Header, Gaming Overview, Performance Overview, My Games, DRX Smart Tools, Recent Activity) serta menghapus tombol penggantian tema duplikat dari Dashboard utama (Theme Studio tetap tersedia di Tools & Settings).",
            "Menampilkan 5 fase status sesi Floating HUD secara konsisten (GAME ACTIVE, GAME TEMPORARILY BACKGROUND, GAME SESSION ENDING, GAME SESSION FINISHED, UNKNOWN) dengan penjagaan anti-putus saat transisi singkat atau layar mati.",
          ),
        bugFixes =
          listOf(
            "Memperbaiki batas posisi mini-window dan Floating HUD agar otomatis menyesuaikan layar saat perangkat diputar (orientation reclamping).",
            "Memastikan tidak ada klaim palsu ketika perangkat/ROM Android belum mendukung mode jendela mengambang paksa untuk aplikasi pihak ketiga seperti WhatsApp.",
          ),
        performanceImprovements =
          listOf(
            "Menghentikan animasi pulsa FPS ring otomatis saat panel HUD diminimalkan, disembunyikan, atau tab non-Performance dibuka untuk menjaga hemat baterai.",
          ),
        additionalNotes =
          "Versi v1.53.0 (versionCode 17) mempertahankan seluruh fitur premium, Room v12 Game Profile Automation, Gemini DRXBOT, dan kompatibilitas penuh tanpa root.",
      ),
      AppUpdateEntry(
        versionNumber = "1.52.5",
        releaseDate = "2026-12-07",
        title = "DRX Smart Startup Engine — Adaptive Booting, Lifecycle Guard & Real Diagnostics",
        badges = listOf(UpdateBadgeType.NEW_FEATURE, UpdateBadgeType.IMPROVEMENT, UpdateBadgeType.SECURITY),
        newFeatures =
          listOf(
            "Meluncurkan DRX Smart Startup Engine 4 tahap nyata (Pemeriksaan Pembaruan, Memuat Data, Memuat Tampilan, Memuat Fitur) dengan progres akurat berdasarkan tugas yang benar-benar selesai.",
            "Menghadirkan Smart Adaptive Loading yang membaca jumlah core CPU, kapasitas RAM bebas, dan ruang penyimpanan untuk menyeimbangkan paralelisme atau mode hemat memori.",
          ),
        improvements =
          listOf(
            "Menghubungkan Stage 1 langsung dengan verifikasi PackageInfo dan DRX Update Center agar perangkat offline atau HTTP error tetap aman masuk ke Dashboard tanpa terkunci.",
            "Menampilkan status ✓/⚠/✕ real-time per sub-tugas, daftar data & fitur aktual yang sedang dimuat, serta status DRX SYSTEM READY sebelum transisi ke Dashboard.",
          ),
        bugFixes =
          listOf(
            "Mencegah proses startup berjalan ganda saat rotasi layar atau keluar-masuk aplikasi dengan penjaga lifecycle di ViewModel.",
            "Mengisolasi kegagalan fitur opsional ke log diagnostik agar aplikasi tidak pernah crash saat inisialisasi.",
          ),
        performanceImprovements =
          listOf(
            "Inisialisasi lazy-on-demand untuk Screen Recorder dan Floating HUD agar startup tetap ringan tanpa delay buatan.",
          ),
        additionalNotes =
          "Versi v1.52.5 (versionCode 16) menjaga penuh seluruh data Room & DataStore pengguna serta kompatibilitas tanpa root.",
      ),
      AppUpdateEntry(
        versionNumber = "1.51.3",
        releaseDate = "2026-12-07",
        title = "Critical Update System Fix, Release Experience & Functional Loader",
        badges = listOf(UpdateBadgeType.FIXED, UpdateBadgeType.IMPROVEMENT, UpdateBadgeType.SECURITY),
        newFeatures =
          listOf(
            "Menghadirkan ilustrasi hero khusus DRX v1.51.3 bergaya dark sci-fi pada Update News, Update Center, dan Update Log serta loader startup fungsional tanpa tombol Skip dengan progres tahap inisialisasi nyata.",
            "Memisahkan prioritas Release APK resmi dari Debug APK testing di Update Center lengkap dengan label jelas serta penyembunyian tombol unduh otomatis saat aset APK belum dipublikasikan.",
          ),
        improvements =
          listOf(
            "Menambahkan partikel latar mikro yang halus dan mengikuti tema aktif (Anime Sketch, Cartoon, Manga Dark, Anime Neon, Classic, Minimal) tanpa mengubah tata letak layar maupun mengganggu performa.",
            "Meningkatkan perbandingan versi OTA menggunakan versionCode langsung dari PackageManager dan sinkronisasi otomatis manifest serta file cache setelah update terpasang.",
          ),
        bugFixes =
          listOf(
            "Memperbaiki bug update wajib yang terus muncul atau memblokir aplikasi saat versi sudah terbaru maupun saat server mengembalikan HTTP 404, offline, atau aset APK belum tersedia.",
            "Memperbaiki tampilan What's New yang sebelumnya memotong teks turun satu huruf per baris menjadi daftar poin yang rapi dan terbaca penuh.",
          ),
        performanceImprovements =
          listOf(
            "Pembersihan otomatis file APK staged kedaluwarsa dan reset hitung skip usang segera setelah aplikasi diperbarui.",
          ),
        additionalNotes =
          "Versi v1.51.3 (versionCode 15) mempertahankan seluruh data pengguna Room & DataStore serta kompatibilitas penuh anti-cheat tanpa root.",
      ),
      AppUpdateEntry(
        versionNumber = "1.50.0",
        releaseDate = "2026-12-06",
        title = "DRX FPS Performance Engine, Honest Telemetry & Anime/Hand-Drawn Theme Studio",
        badges = listOf(UpdateBadgeType.NEW_FEATURE, UpdateBadgeType.IMPROVEMENT, UpdateBadgeType.SECURITY),
        newFeatures =
          listOf(
            "Meluncurkan DRX FPS Performance Engine: pemindaian performa nyata (RAM, Heap, Storage, Baterai, Thermal OS, Refresh Rate, Jaringan & Usage Advisory) serta optimasi 1-ketuk OPTIMIZE GAMING dengan laporan Before vs After nyata dan ADPF PerformanceHintManager.",
            "Menghadirkan Monitor FPS Jujur & Transparan yang memisahkan DRX UI/Overlay FPS, Display Refresh Rate (Hz), dan Frame Stability, sekaligus menampilkan status External Game FPS sebagai Not Available dengan penjelasan batasan isolasi OS Android tanpa angka palsu.",
            "Menghadirkan Pemeriksaan Kompatibilitas Android Game Mode (android.app.GameManager pada Android 12/13+), DRX Game Safety Guard (DRX SAFE MODE ACTIVE), Peningkatan Thermal Intelligence, Network Diagnostics nyata, Game Health Report v2, dan perbandingan 2 sesi nyata.",
            "Meluncurkan DRX Theme Studio dengan tema baru Anime Sketch, Hand-Drawn Cartoon, Manga Dark, Anime Neon, Minimal Paper, serta DRX Classic (perubahan nama dari DRX Default) lengkap dengan ilustrasi orisinal DRX, animasi adaptif bertema, Live Preview Studio, dan sinkronisasi tampilan Floating HUD.",
          ),
        improvements =
          listOf(
            "Memperbarui Floating Control Center dengan palet dan gaya bingkai mengikuti tema aktif, serta mempertahankan Smart Floating Session lifecycle agar tidak hilang di game maupun tertinggal di luar game.",
            "Menyempurnakan profil kustom per-game di Room Database v11 (gaya HUD, metrik terlihat, transparansi, intensitas monitoring, notifikasi & shortcut) dan pelestarian riwayat saat game dihapus.",
          ),
        bugFixes =
          listOf(
            "Menjamin akurasi pelaporan metrik tanpa pernah menampilkan Display Refresh Rate (Hz) atau angka acak sebagai Game FPS eksternal.",
            "Menjaga migrasi Room v10 -> v11 (MIGRATION_10_11) berjalan aman tanpa kehilangan data profil dan riwayat lama.",
          ),
        performanceImprovements =
          listOf(
            "Optimalisasi Canvas & efek tema ringan yang menghormati Reduce Motion serta Battery Saver mode.",
          ),
        additionalNotes =
          "Versi v1.50.0 (versionCode 14) 100% aman dari anti-cheat, tanpa root, tanpa modifikasi file game, dan mengirim sinyal rilis resmi ke versi terdahulu melalui Update Center.",
      ),
      AppUpdateEntry(
        versionNumber = "1.41.0",
        releaseDate = "2026-12-05",
        title = "Room v10 Game Profiles, Material 3 5-Tab Navigation & Anti-Cheat-Safe Auto FPS Booster",
        badges = listOf(UpdateBadgeType.NEW_FEATURE, UpdateBadgeType.IMPROVEMENT, UpdateBadgeType.SECURITY),
        newFeatures =
          listOf(
            "Menghadirkan Auto FPS Booster otomatis yang 100% aman dari anti-cheat menggunakan API resmi Android (ADPF PerformanceHintManager, refresh rate display mode, pembersihan cache aplikasi sendiri, dan Thermal Guard adaptif) tanpa menyentuh file, OBB, atau memori game lain.",
            "Menambahkan profil performa kustom per-game di Room Database v10 (target FPS, Boost Tier, kecerahan layar, DND otomatis, mode imersif, serta preferensi high refresh rate) lengkap dengan pemindai PackageManager serta fitur tambah/hapus game manual.",
            "Memperbarui navigasi utama dengan Material 3 NavigationBar 5 destinasi (Home, Games, Tools, Voice Studio, Settings) dan transisi tab halus yang selaras dengan NavigationRail.",
          ),
        improvements =
          listOf(
            "Menampilkan status Auto FPS Booster aktif secara real-time di Home Dashboard, Booster, Settings, serta Smart Floating Session.",
            "Memastikan pemulihan otomatis pengaturan perangkat (kecerahan, DND, dan sesi ADPF) saat keluar dari game.",
          ),
        bugFixes =
          listOf(
            "Memastikan state sesi Floating HUD kembali ke INACTIVE secara sinkron ketika sesi diakhiri dari notifikasi.",
          ),
        performanceImprovements =
          listOf(
            "Migrasi Room Database v10 (MIGRATION_9_10) untuk menyimpan profil performa kustom per-game tanpa kehilangan riwayat lama.",
          ),
        additionalNotes =
          "Versi v1.41.0 (versionCode 13) dibangun 100% aman dari deteksi anti-cheat, tanpa root, dan tanpa modifikasi data game.",
      ),
      AppUpdateEntry(
        versionNumber = "1.40.5",
        releaseDate = "2026-12-03",
        title = "Info Live Hub, Game Archive Lifecycle, Animated Identity & Landscape Launch Cockpit",
        badges = listOf(UpdateBadgeType.NEW_FEATURE, UpdateBadgeType.IMPROVEMENT, UpdateBadgeType.FIXED, UpdateBadgeType.SECURITY),
        newFeatures =
          listOf(
            "Menyatukan Update Log, Live Announcements, System Status, DRX Activity, serta Gaming Tips ke dalam halaman terpadu DRX Info Live lengkap dengan pencarian real-time, filter kategori, penghitung belum dibaca, Mark Read / Mark All Read, multi-select hapus, pull-to-refresh, animasi shimmer, lazy pagination, dan gambar editorial resmi DRX.",
            "Menghadirkan aksi Uninstall Game resmi Android (Intent.ACTION_DELETE) di Detail Game & Game Library beserta arsip Uninstalled Games di Room v9 agar durasi main, total sesi, versi terakhir, waktu deteksi awal/uninstall, dan catatan lama tetap tersimpan rapi serta menyatu kembali secara otomatis saat game dipasang ulang.",
            "Menghadirkan kokpit Game Launch Overlay adaptif otomatis (landscape 2-panel horizontal vs portrait vertikal) berdasarkan orientasi ActivityInfo peluncur game yang dideteksi PackageManager.",
          ),
        improvements =
          listOf(
            "Memperbarui kartu pengembang About DerreX dengan animasi GIF logo resmi DRX + halo Electric Cyan, informasi versi v1.40.5 (Build #12), serta profil supporter read-only NANAY (@naila27302).",
            "Menambahkan indikator progres minimalis dan badge versi v1.40.5 pada layar Splash Screen DRX dengan dukungan Skip & Reduce Motion.",
            "Menyempurnakan respons gestur tutup keluar pada Floating Control Center serta keakuratan sinkronisasi paket terpasang di OnResume.",
          ),
        bugFixes =
          listOf(
            "Memastikan game yang dihapus tidak tersangkut di daftar terpasang ataupun membuat baris duplikat saat dipasang ulang.",
            "Memastikan item Info Live yang sudah dibaca atau dihapus tersimpan persisten di Room Database v9.",
          ),
        performanceImprovements =
          listOf(
            "Migrasi Room Database v9 (MIGRATION_8_9) untuk metadata arsip game dan tabel info_live_state dengan loading bertahap ringan.",
          ),
        additionalNotes =
          "Versi v1.40.5 (versionCode 12) dibangun di atas arsitektur Smart Floating Session tanpa root dan 100% kejujuran API Android.",
      ),
      AppUpdateEntry(
        versionNumber = "1.35.0",
        releaseDate = "2026-12-01",
        title = "DRX Live Announcement, Discord Control System & Major Intelligence Expansion",
        badges = listOf(UpdateBadgeType.NEW_FEATURE, UpdateBadgeType.IMPROVEMENT, UpdateBadgeType.FIXED, UpdateBadgeType.SECURITY),
        newFeatures =
          listOf(
            "Meluncurkan DRX Live Announcement & Discord Owner Control System: popup pengumuman jarak jauh bergaya Dark Purple-Black & Neon Violet dengan banner HTTPS Coil, deep link drx://, maintenance banner/screen, cache offline Room v8, sinkronisasi WorkManager 6 jam, dan pengiriman feedback langsung.",
            "Menghadirkan DRX Gaming Assistant Engine (rekomendasi persiapan pre-game, catatan suhu/RAM/jaringan/penyimpanan, dan ringkasan tren sesi) serta Security & Privacy Center (audit izin sensitif, kebijakan nol-root, dan log audit lokal).",
            "Memperluas Floating HUD 2.0 dengan quick TCP ping probe nyata di Tools tab serta tombol mini window kalkulator.",
            "Menghadirkan Customization Studio (5 preset panel floating, intensitas animasi, kepadatan statistik, skala teks global, gaya ikon HUD + live preview) dan Smart Automation (auto-restore profil setelah sesi, auto-stop HUD opsional, peringatan baterai/thermal/storage).",
          ),
        improvements =
          listOf(
            "Menambahkan Session Health Score 0–100, Background Activity Detector, grafik timeline sesi, ekspor laporan JSON, serta komparasi delta antar laporan pada Lag Detective 6-sektor.",
            "Menambahkan estimasi Upload Mbps nyata pada Network Monitor, inspektor penyimpanan per-game detail dengan riwayat delta ukuran, serta ekspor/impor profil otomasi JSON.",
            "Mendukung kebijakan forceUpdate & minimumSupportedVersion serta kecepatan unduh real-time pada Smart Auto APK Updater.",
          ),
        bugFixes =
          listOf(
            "Memperbaiki propagasi konfigurasi Floating Panel Style, Animation Intensity, HudIconStyle, dan TextScalePreset ke seluruh antarmuka.",
            "Memastikan aplikasi tetap berjalan mulus secara offline maupun saat backend DRX Control belum dikonfigurasi tanpa crash atau pemblokiran.",
          ),
        performanceImprovements =
          listOf(
            "Migrasi Room Database v8 (MIGRATION_7_8) yang aman untuk tabel remote_announcements serta throttling kalkulasi telemetri.",
          ),
        additionalNotes =
          "Versi v1.35.0 (versionCode 11) tetap menjaga profil supporter read-only NANAY (@naila27302), tanpa root, tanpa AccessibilityService, dan 100% kejujuran metrik OS.",
      ),
      AppUpdateEntry(
        versionNumber = "1.31.0",
        releaseDate = "2026-11-30",
        title = "DRX Game Space Control Center, Auto Floating Control & Social Community",
        badges = listOf(UpdateBadgeType.NEW_FEATURE, UpdateBadgeType.IMPROVEMENT, UpdateBadgeType.FIXED, UpdateBadgeType.SECURITY),
        newFeatures =
          listOf(
            "Merombak Floating HUD menjadi DRX GAME SPACE (Performance Control Center) dengan navigasi rel vertikal 6 ikon vektor (Perf, Tools, Apps, Monitor, Custom, Settings), gauge FPS animasi, badge status telemetri, dan 10 Gaming Tools cepat.",
            "Menghadirkan Auto Floating Control yang memunculkan HUD otomatis saat game berada di foreground dan menyembunyikannya dengan rapi saat keluar ke launcher atau layar DRX tanpa memutus layanan.",
            "Menghadirkan kartu komunitas sosial resmi DRX (@ahmdmlyadi_, DerreXSA, WhatsApp Channel, serta supporter terkunci NANAY @naila27302).",
          ),
        improvements =
          listOf(
            "Menyelaraskan seluruh Floating HUD bebas emoji menggunakan ikon vektor tajam serta kontrol kustomisasi opacity, skala panel, posisi tepi, dan auto-hide langsung di panel.",
            "Merapikan konfigurasi internal DRX dan keamanan build tanpa kredensial di repositori.",
          ),
        bugFixes =
          listOf(
            "Memperbaiki masalah Floating HUD yang tetap tertinggal di luar game atau hilang permanen setelah berpindah aplikasi / Recent Apps.",
            "Menyederhanakan tampilan kartu komunitas agar cepat dibuka dan mudah disalin tanpa informasi status berlebih.",
          ),
        performanceImprovements =
          listOf(
            "Mengoptimalkan DrxCircularFpsGaugeView dengan caching SweepGradient di onSizeChanged serta pembersihan seluruh peringatan Android Lint.",
          ),
        additionalNotes =
          "Versi v1.31.0 (versionCode 10) menjaga profil supporter read-only NANAY (@naila27302) serta 100% kejujuran metrik OS tanpa root.",
      ),
      AppUpdateEntry(
        versionNumber = "1.30.0",
        releaseDate = "2026-11-26",
        title = "DRX Aether Reconstruction — Modern Futuristic Gaming Ecosystem",
        badges = listOf(UpdateBadgeType.NEW_FEATURE, UpdateBadgeType.IMPROVEMENT, UpdateBadgeType.SECURITY),
        newFeatures =
          listOf(
            "Meluncurkan bahasa desain DRX AETHER (#05060A, #090D15, #101722, #151E2B, Electric Blue #087BFF, Neon Cyan #12D9FF, Ice Blue #9AEAFF) dengan partikel latar dinamis, border rim kaca berlapis, dan kapsul navigasi mengambang yang menghormati Reduce Motion.",
            "Menghadirkan DRX Unified Diagnostic Report Engine yang menggabungkan Thermal, Memory, Storage, Network, Battery, dan Stabilitas Aplikasi ke dalam satu laporan siap salin & bagikan.",
            "Menata ulang Tools Hub menjadi 6 modul kategori terstruktur (Performance, Capture, Audio, Diagnostics, Utilities, Gaming Intelligence) lengkap dengan pill status langsung (READY/ACTIVE/REC/NEW).",
            "Menghadirkan DRX Activity Center bersegmen modern (All, Gaming, Captures, Notifications) dengan feed kronologis terpadu dan pintasan laporan diagnostik.",
            "Menyelaraskan DRX Control Island (Floating Edge Control Center) dengan panel kaca semi-transparan dan strip tepi Ice-Blue/Cyan/Electric-Blue.",
          ),
        improvements =
          listOf(
            "Merekonstruksi Home Dashboard sebagai Aether Performance Center dengan cincin kesiapan (DrxAetherPerformanceRing), grid telemetri 6-KPI, Quick Profile, dan 6 kartu cepat.",
            "Mengorganisasi Settings menjadi 9 grup terstruktur rapi (Appearance, Floating Controls, Gaming Tools, Notifications, Capture Settings, Performance Monitoring terhubung live, Permissions, Storage & Privacy, dan About).",
            "Menyatukan seluruh layar lain (Games, Game Detail, Profiles, Utilities, Statistics, About, dan Cinematic/Boost/Launch overlays) ke atmosfer DRX Aether transparan.",
          ),
        bugFixes =
          listOf(
            "Memperbaiki struktur kurung dan keterbacaan tata letak pada Settings serta menghapus impor ganda di modul Utilities/Profile.",
            "Menyelesaikan audit mendalam Kelompok 1–8: sinkronisasi izin ON_RESUME di Settings, Focus Mode, Pre-Game Check, Crash/Compatibility/Storage/Profile, konfirmasi hapus & reset aman, pengisian banner status interaktif tanpa Toast blocking, serta konsistensi target sentuh minimal 48dp di seluruh layar.",
            "Memperkuat keandalan Capture & Diagnostics: pengosongan session orphan saat gagal meluncurkan game, penundaan MediaProjection blank-frame, SessionGuard snooze/dismiss sync, Network & Update error handling, dan validasi lampiran wallpaper/SAF.",
          ),
        performanceImprovements =
          listOf(
            "Menggunakan parameter spring terpadu (SpringSnappy & SpringBouncy) dengan bypass otomatis saat Reduce Motion OS atau penghemat animasi aktif.",
          ),
        additionalNotes =
          "Tetap 100% mempertahankan fitur, profil supporter read-only NANAY, jalur MediaStore Screenshot & ScreenRecorder, serta kejujuran metrik OS Android.",
      ),
      AppUpdateEntry(
        versionNumber = "1.25.5",
        releaseDate = "2026-11-25",
        title = "DRX Elite Blue Overhaul, Screenshot Studio Fix & Gaming Intelligence Suite",
        badges = listOf(UpdateBadgeType.NEW_FEATURE, UpdateBadgeType.IMPROVEMENT, UpdateBadgeType.FIXED, UpdateBadgeType.SECURITY),
        newFeatures =
          listOf(
            "Menghadirkan DRX Screenshot Studio dengan 2 mode tangkapan nyata: Mode 1 App Window (PixelCopy/Canvas) & Mode 2 Full Screen Capture (MediaProjection) dalam format PNG atau JPEG, efek flash, pratinjau layar penuh, Share, Rename, Delete, dan Capture Again.",
            "Mengintegrasikan animasi GIF Reveal DRX borderless (berlatar #000000 tanpa bingkai kotak) ke dalam App Intro, Dedicated Boost Overlay, dan Game Launch Overlay dengan kontrol Skip serta dukungan Reduce Motion.",
            "Menghadirkan suite fitur Gaming Intelligence lengkap: DRX Session & Lag Timeline (MEMORY_PRESSURE, RECORDING_STARTED, FPS_DROP + korelasi), Live Network Stability Monitor, DRX Thermal Guard, DRX Session Guard (pengingat istirahat, baterai rendah, thermal & durasi sesi), DRX Session Recap otomatis setelah sesi selesai, DRX Smart Storage Inspector, dan DRX Game Compatibility Check.",
            "Melengkapi DRX Resource Report, Game Profile Automation, Pre-Game Check, Touch Response Test 5 mode, Display Intelligence (pemilih Display.Mode), Gaming Focus Mode (Priority DND aman untuk alarm), serta indikator DevicePerformanceState nyata di Dashboard.",
            "Menyelaraskan palet DRX ELITE BLUE (#050609, #090D14, #101722, #151E2B, #087BFF, #15D9FF) di seluruh layar dan Floating Control Center.",
          ),
        improvements =
          listOf(
            "Mengonsolidasikan Floating Edge Control Center menjadi 5 tab ringkas (Home, Apps, Voice, Tools, Monitor) serta memperbarui akses cepat Screenshot di Dashboard menuju DRX Screenshot Studio.",
            "Menambahkan pencarian cepat, pinch/double-tap zoom pada pratinjau DRX Media Hub & Screenshot Studio, serta dukungan NetworkCallback langsung pada Network Monitor.",
          ),
        bugFixes =
          listOf(
            "Memperbaiki sistem Screenshot agar membuang frame hitam/kosong saat warm-up VirtualDisplay, menyembunyikan tombol Floating Edge sementara sebelum tangkapan layar agar tidak ikut terekam, memotong rowStride/pixelStride ImageReader secara presisi, dan menangani surface FLAG_SECURE secara jujur.",
            "Memperkuat migrasi Room Database v6 (MIGRATION_5_6) untuk tabel session_timeline_events dan game_profile_automations.",
          ),
        performanceImprovements =
          listOf(
            "Mengoptimalkan animasi spring/stagger dan menonaktifkan efek dekoratif berlebih saat Reduced Motion OS atau preferensi hemat animasi aktif.",
          ),
        additionalNotes =
          "Tetap 100% bebas root, tanpa AccessibilityService, tanpa modifikasi file game, serta jujur terhadap pembatasan OS Android pada CPU dan game ping privat.",
      ),
      AppUpdateEntry(
        versionNumber = "1.20.0",
        releaseDate = "2026-11-24",
        title = "DRX Elite Blue UI/UX Overhaul & Cinematic Brand Experience",
        badges = listOf(UpdateBadgeType.NEW_FEATURE, UpdateBadgeType.IMPROVEMENT, UpdateBadgeType.SECURITY),
        newFeatures =
          listOf(
            "Merombak identitas visual ke DRX Elite Blue (#050609 Deep Black, #0B0E14 Dark Graphite, #111722 Elevated Surface, #DCE4F0 Metallic Silver, #087BFF Electric Blue, #13D9FF Neon Cyan) bergaya modern gaming flagship.",
            "Menghadirkan DRX Cinematic Logo Intro 6 adegan (ambient glow, shimmer metallic, energy orbit, tagline resmi POWER YOUR GAME. OWN YOUR EXPERIENCE., dan tombol Skip) yang menghormati setelan Reduced Motion & Low-RAM.",
            "Merancang ulang Home Dashboard menjadi lebih ringkas: Header berlogo DRX + pill v1.20.0, Hero READY FOR GAMING, grid telemetri 6-KPI real-time (UI FPS, CPU, RAM, Baterai, Suhu, Jaringan + Storage), serta Quick Tools 6 pintasan ringkas.",
            "Menyatukan 5 tab kapsul mengambang di bawah layar (Home, Games, Tools, Activity, Profile) serta menyelaraskan gaya Floating Edge Control Center & Mini-Windows.",
          ),
        improvements =
          listOf(
            "Menyelaraskan animasi Game Boost Launch Flow dengan warna DRX Elite Blue dan tahapan persiapan sesi yang transparan.",
            "Menghilangkan tombol duplikat pada header Dashboard dan Profile agar fokus pada hierarki visual yang bersih dan nyaman disentuh.",
          ),
        bugFixes =
          listOf(
            "Menjaga koordinasi antara animasi pembuka DRX dan Smart Update Modal agar dialog pembaruan tidak menutupi intro.",
          ),
        performanceImprovements =
          listOf(
            "Mengoptimalkan efek animasi ringan berbasis Compose Animatable & Canvas dengan bypass otomatis saat mode hemat animasi aktif.",
          ),
        additionalNotes =
          "Menggunakan logo resmi DRX apa adanya tanpa distorsi dan tetap mempertahankan 100% kejujuran metrik OS Android tanpa root maupun modifikasi file game.",
      ),
      AppUpdateEntry(
        versionNumber = "1.10.0",
        releaseDate = "2026-11-23",
        title = "DRX Fluid Motion Redesign, Session Intelligence, Stability Watch & Smart APK Updater",
        badges = listOf(UpdateBadgeType.NEW_FEATURE, UpdateBadgeType.IMPROVEMENT, UpdateBadgeType.SECURITY),
        newFeatures =
          listOf(
            "Menghadirkan DRX Fluid Motion Design System global yang ringan (60 FPS) dan otomatis menghormati setelan penghemat baterai / Reduce Motion OS.",
            "Menambahkan DRX Gaming Session Intelligence untuk total & rata-rata durasi bermain, sesi terlama, game paling sering & terakhir dimainkan, grafik harian/mingguan, perbandingan 2 sesi maupun minggu ini vs 7 hari sebelumnya, statistik jam puncak, serta ekspor laporan.",
            "Menambahkan DRX Game Stability Watch yang memantau RAM nyata, thermal OS, suhu/level baterai, penyimpanan, dan jaringan dengan kartu PERFORMANCE WARNING serta riwayat peringatan Room v5.",
            "Menambahkan 4 DRX Gaming Quick Profile (Balanced, Performance Monitoring, Battery Saver, Minimal Overlay) untuk mengatur mode HUD, interval polling telemetri, dan efek gerak DRX secara instan.",
            "Menyempurnakan DRX Smart Game Library (badge notifikasi & info versi/ukuran), Media Hub (tab All/Screenshots/Recordings/Favorites, Preview modal, Open Folder, multi-select), Smart Notification Control (filter Event/Reward/Update/Tanggal/Game), dan Smart Update Modal dengan tombol View Changelog.",
          ),
        improvements =
          listOf(
            "Menambah animasi slide-in spring/overshoot pada Floating Edge Control Center, transisi tab mulus, waveform mikrofon nyata pada Screen Recorder (datar saat mute/idle), serta dialog scale + fade.",
            "Menyelaraskan skrip drx_apk_detector.py dan UpdatePolicyEngine untuk memindai src/apk/, memverifikasi SHA-256 & sertifikat penandatanganan, dan mencegah downgrade versionCode.",
          ),
        bugFixes =
          listOf(
            "Memastikan indikator pulse peringatan hanya aktif saat kondisi Warning/Critical terdeteksi secara nyata dan berhenti saat status normal.",
            "Menjaga akurasi durasi rekaman layar MediaStore & menampilkan keterbatasan izin Android OS secara transparan.",
          ),
        performanceImprovements =
          listOf(
            "Menambahkan Room Database v5 (MIGRATION_4_5) untuk tabel stability_warnings serta interval polling telemetri adaptif mengikuti Quick Profile aktif.",
          ),
        additionalNotes =
          "Semua metrik performa, peringatan stabilitas, notifikasi game, dan analisis sesi berasal 100% dari API Android resmi dan penyimpanan lokal Room/DataStore tanpa modifikasi file game maupun sistem anti-cheat.",
      ),
      AppUpdateEntry(
        versionNumber = "1.9.0",
        releaseDate = "2026-11-23",
        title = "DRX Game Notification Viewer & Smart Update Center",
        badges = listOf(UpdateBadgeType.NEW_FEATURE, UpdateBadgeType.IMPROVEMENT, UpdateBadgeType.SECURITY),
        newFeatures =
          listOf(
            "Menghadirkan DRX Game Notification Viewer berbasis NotificationListenerService resmi Android untuk membaca & mengelola riwayat notifikasi game dengan tab Menurut Tanggal dan Menurut Game.",
            "Menambahkan DRX Notification Insights berisi total notifikasi, game paling aktif, jam tersibuk, grafik harian & mingguan, serta distribusi per-game langsung dari data lokal Room.",
            "Menambahkan DRX Game Event Tracker untuk klasifikasi otomatis Event, Reward, Update, Maintenance, Tournament, dan Reminder lengkap dengan penjadwal pengingat WorkManager.",
            "Menghadirkan DRX Game Activity Center sebagai pusat ringkasan game terakhir dimainkan, total playtime, notifikasi game, event terbaru, rekaman layar, dan tangkapan layar.",
            "Menambahkan DRX Update Center dengan deteksi APK rilis vs debug, verifikasi arsip + SHA-256 + tanda tangan paket, instalasi via PackageInstaller/FileProvider, serta Smart Update Skip Policy (2 kali tunda opsional, ke-3 wajib diperbarui).",
          ),
        improvements =
          listOf(
            "Menambahkan kontrol privasi notifikasi di Setelan & menu Game Notifications: Add as Game, Exclude Game, Clear History, dan pengaman otomatis yang memblokir/menyensor pola OTP, PIN, serta password.",
            "Menstandarkan sistem tipografi modern Inter & Manrope di seluruh halaman baru dan memperbaiki seluruh peringatan Android Lint & Kotlin hingga bersih.",
          ),
        bugFixes =
          listOf(
            "Memastikan halaman Game Notifications & Insights menampilkan status izin dan empty state secara jujur tanpa data notifikasi palsu.",
            "Memperbarui skrip drx_auto_build.sh dengan keluaran APK terversi DRX-GAME-TURBO-PRO-v1.9.0.apk beserta SHA256SUMS.txt dan manifest APK.",
          ),
        performanceImprovements =
          listOf(
            "Menyimpan riwayat notifikasi 100% lokal di Room Database v4 (MIGRATION_3_4) dengan deduplikasi key serta pembersihan cache thumbnail terkelola.",
          ),
        additionalNotes =
          "DRX hanya mengumpulkan notifikasi game sejak akses notifikasi diaktifkan oleh pengguna, tanpa AccessibilityService dan tanpa modifikasi file game.",
      ),
      AppUpdateEntry(
        versionNumber = "1.3.0",
        releaseDate = "2026-11-21",
        title = "DRX Game Statistics & Customization Center",
        badges = listOf(UpdateBadgeType.NEW_FEATURE, UpdateBadgeType.IMPROVEMENT, UpdateBadgeType.SECURITY),
        newFeatures =
          listOf(
            "Menghadirkan DRX Game Statistics per-game: Info Paket, Version Code, Tanggal Pertama Kali Dipasang, Last Update, Sumber Instalasi, Ukuran APK, dan Storage Data/Cache nyata lewat StorageStatsManager.",
            "Menambahkan penggabungan cerdas DRX Room Session + Android UsageStatsManager (berlabel Estimated) tanpa penghitungan ganda untuk statistik Hari Ini, Kemarin, 7 Hari, 30 Hari, Rata-rata, Sesi Terlama, dan Hari Tersibuk.",
            "Memperbarui Global Game Statistics dengan metrik total game, game paling sering dimainkan & dibuka, grafik 7 hari & 30 hari, serta filter riwayat sesi.",
            "Menambahkan DRX Customization Center dengan 7 preset tema (DRX Default, AMOLED Black, Cyberpunk Blue, RGB Gaming, Purple Neon, Red Inferno, Minimal Dark), aksen kustom, wallpaper Photo Picker, dan roadmap Editions.",
            "Memperluas DRX Daily Messages menjadi 105+ pesan unik dalam 7 kategori plus generator kombinasi kalimat, anti-kategori berulang berturut-turut, dan tombol Reset Message Rotation.",
          ),
        improvements =
          listOf(
            "Menambahkan pengurutan Game Library (Nama, Playtime, Terakhir Main), tampilan kartu berstatistik, dan tombol VIEW GAME STATISTICS.",
            "Menambahkan Start/Stop Monitoring serta Performance Report modal di Device Monitor, dan Soundboard FX di Voice Studio.",
            "Menampilkan zona waktu lokal akurat termasuk WIB untuk zona Asia/Jakarta dan tooltip Info penjelas metrik.",
          ),
        bugFixes =
          listOf(
            "Memastikan ukuran data/cache yang dibatasi OS tampil jujur sebagai Not Available tanpa angka estimasi palsu.",
          ),
        performanceImprovements =
          listOf(
            "Batch query UsageStatsManager dan caching ikon aplikasi untuk scrolling Game Library yang tetap mulus.",
          ),
        additionalNotes =
          "Izin Usage Access bersifat opsional namun direkomendasikan agar UsageStats & StorageStatsManager dapat membaca data statistik aplikasi penuh.",
      ),
      AppUpdateEntry(
        versionNumber = "1.2.0",
        releaseDate = "2026-11-20",
        title = "DRX Update Log & DRX Smart Announcement",
        badges = listOf(UpdateBadgeType.NEW_FEATURE, UpdateBadgeType.IMPROVEMENT),
        newFeatures =
          listOf(
            "Menambahkan halaman DRX Update Log lengkap dengan timeline kronologis terbaru hingga terlama, tombol What's New, dan status dibaca lokal.",
            "Menghadirkan DRX Smart Announcement berbasis WorkManager yang menjadwalkan 1–3 notifikasi acak per hari ke panel notifikasi Android.",
            "Menambahkan halaman Announcement Center di Setelan untuk mengatur frekuensi harian, Quiet Hours, filter 6 kategori, suara/getaran, preview notifikasi, dan riwayat pengumuman Room.",
            "Menyertakan pintasan Update Log berlabel NEW di Dashboard saat ada catatan rilis yang belum dibaca.",
          ),
        improvements =
          listOf(
            "Menambah BroadcastReceiver untuk BOOT_COMPLETED, TIMEZONE_CHANGED, dan TIME_SET agar jadwal acak tetap terjaga.",
            "Menambahkan dukungan deep-link ketukan notifikasi menuju halaman terkait di aplikasi.",
            "Menyegarkan halaman About dengan akses langsung ke DRX Update Log.",
          ),
        bugFixes =
          listOf(
            "Memastikan saluran notifikasi DRX Announcements mendukung perubahan setelan suara dan getaran pada Android 8–16.",
          ),
        performanceImprovements =
          listOf(
            "Menggunakan penjadwalan WorkManager hemat baterai tanpa exact alarm atau background loop aktif terus-menerus.",
            "Menjaga penanda duplikasi pesan agar pengumuman yang baru tampil tidak langsung berulang.",
          ),
        additionalNotes =
          "Catatan rilis ini hanya mencatat fitur nyata yang terpasang di DRXGameBooster v1.2.0. Pastikan izin notifikasi aktif di Android 13+.",
      ),
      AppUpdateEntry(
        versionNumber = "1.1.0",
        releaseDate = "2026-11-12",
        title = "About DRX Developer Profile & Elite Dark UI",
        badges = listOf(UpdateBadgeType.NEW_FEATURE, UpdateBadgeType.IMPROVEMENT, UpdateBadgeType.SECURITY),
        newFeatures =
          listOf(
            "Menghadirkan halaman About DRXGameBooster bergaya AMOLED hitam dengan aksen neon biru dan ungu untuk profil resmi DerreX.",
            "Menambahkan kartu Social Connections (YouTube DerreXSA, TikTok @ahmdmlyadi_, WhatsApp DRX Official Channel) beserta tombol salin & buka link.",
            "Menambahkan kartu apresiasi Supported By NANAY (@naila27302) dengan avatar custom via Android Photo Picker di Setelan.",
            "Menampilkan informasi build aplikasi dinamis di halaman About.",
          ),
        improvements =
          listOf(
            "Memperbarui modal Privacy Policy, Terms of Service, Open Source Licenses, dan Check for Updates.",
            "Menyelaraskan navigasi About tunggal dari Profile dan Setelan tanpa halaman duplikat.",
          ),
        bugFixes =
          listOf(
            "Merapikan penanganan tautan eksternal agar aman ketika aplikasi pembuka tidak tersedia.",
          ),
        performanceImprovements =
          listOf(
            "Mengoptimalkan render kartu profil About agar tetap ringan dan responsif.",
          ),
        additionalNotes =
          "Semua data pribadi pengguna tetap 100% berada di perangkat menggunakan DataStore & Room.",
      ),
      AppUpdateEntry(
        versionNumber = "1.0.0",
        releaseDate = "2026-11-01",
        title = "DRXGameBooster Initial Suite",
        badges = listOf(UpdateBadgeType.NEW_FEATURE, UpdateBadgeType.SECURITY),
        newFeatures =
          listOf(
            "Dashboard Elite Dark Technology dengan tombol BOOST NOW, 4 gauge telemetri (CPU, RAM, Baterai, Suhu), Storage bar, dan My Games.",
            "Game Library dengan pemindaian aplikasi launcher terpasang, profil per-game, favorit, pencarian, serta Game Launch Overlay 60 FPS.",
            "Edge-Swipe Floating Control Center 5-tab (Home, Apps, Voice, Tools, Monitor) serta DRX Floating Mini-Windows (Calculator, Notes, Timer, HUD).",
            "Voice Studio 10 preset suara real-time via AudioRecord, Gaming Sound Center 5-Band EQ, Network Monitor TCP, Multi-Touch Canvas, dan Statistics.",
          ),
        improvements =
          listOf(
            "Antarmuka dwibahasa penuh (Indonesia & English) dengan dukungan layar compact maupun tablet wide-screen NavigationRail.",
          ),
        bugFixes =
          listOf(
            "Menambahkan penanganan izin Android secara eksplisit (Overlay, Write Settings, DND, Usage Stats, Audio, Notifications) lengkap dengan transparansi batas OS.",
          ),
        performanceImprovements =
          listOf(
            "Penyimpanan sesi & catatan game lokal lewat Room Database serta manajemen preferensi reaktif menggunakan DataStore.",
          ),
        additionalNotes =
          "Dibangun dengan Kotlin, Jetpack Compose, dan Material 3 oleh DerreX tanpa memerlukan akses root.",
      ),
    )

  val latestVersion: String
    get() = entries.first().versionNumber
}
