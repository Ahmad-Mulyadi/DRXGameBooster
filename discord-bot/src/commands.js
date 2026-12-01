export const ANNOUNCEMENT_CATEGORY_CHOICES = [
  { name: "GENERAL", value: "GENERAL" },
  { name: "IMPORTANT", value: "IMPORTANT" },
  { name: "UPDATE", value: "UPDATE" },
  { name: "EVENT", value: "EVENT" },
  { name: "MAINTENANCE", value: "MAINTENANCE" },
  { name: "SECURITY", value: "SECURITY" },
  { name: "GAMING_TIPS", value: "GAMING_TIPS" },
  { name: "FEATURE_NEWS", value: "FEATURE_NEWS" },
  { name: "SYSTEM_NOTICE", value: "SYSTEM_NOTICE" },
];

export const PRIORITY_CHOICES = [
  { name: "LOW", value: "LOW" },
  { name: "NORMAL", value: "NORMAL" },
  { name: "HIGH", value: "HIGH" },
  { name: "CRITICAL", value: "CRITICAL" },
];

function strOpt(name, description, required = false, choices = null) {
  const opt = { type: 3, name, description, required };
  if (choices) opt.choices = choices;
  return opt;
}
function intOpt(name, description, required = false) {
  return { type: 4, name, description, required };
}
function boolOpt(name, description, required = false) {
  return { type: 5, name, description, required };
}

export const DRX_SLASH_COMMANDS = [
  {
    name: "announce",
    description: "Buat announcement baru untuk DRX GAME TURBO PRO",
    dm_permission: false,
    options: [
      strOpt("title", "Judul announcement", true),
      strOpt("description", "Isi deskripsi announcement", true),
      strOpt("category", "Kategori announcement", true, ANNOUNCEMENT_CATEGORY_CHOICES),
      strOpt("priority", "Prioritas", false, PRIORITY_CHOICES),
      strOpt("image_url", "URL gambar banner HTTPS (opsional)", false),
      strOpt("button_text", "Teks tombol aksi (opsional)", false),
      strOpt("button_url", "URL HTTPS atau drx:// route (opsional)", false),
      boolOpt("publish_now", "Langsung terbitkan sekarang?", false),
      boolOpt("popup", "Tampilkan sebagai popup?", false),
      boolOpt("send_push", "Kirim FCM push notification jika tersedia?", false),
      strOpt("target_version", "Filter versi aplikasi (misal <11 atau >=10)", false),
    ],
  },
  {
    name: "broadcast",
    description: "Publikasikan pengumuman langsung ke seluruh user (dengan konfirmasi)",
    dm_permission: false,
    options: [
      strOpt("title", "Judul siaran", true),
      strOpt("description", "Deskripsi siaran", true),
      strOpt("category", "Kategori", false, ANNOUNCEMENT_CATEGORY_CHOICES),
      strOpt("priority", "Prioritas", false, PRIORITY_CHOICES),
      strOpt("image_url", "URL banner HTTPS", false),
      strOpt("button_text", "Teks tombol", false),
      strOpt("button_url", "URL tombol / drx://", false),
    ],
  },
  {
    name: "preview",
    description: "Pratinjau tampilan Discord Embed & Android Popup sebelum diterbitkan",
    dm_permission: false,
    options: [
      strOpt("title", "Judul pratinjau", true),
      strOpt("description", "Isi pratinjau", true),
      strOpt("category", "Kategori", false, ANNOUNCEMENT_CATEGORY_CHOICES),
      strOpt("image_url", "URL gambar banner HTTPS", false),
      strOpt("button_text", "Teks tombol", false),
    ],
  },
  {
    name: "edit",
    description: "Perbarui announcement berdasarkan ID",
    dm_permission: false,
    options: [
      strOpt("announcement_id", "ID announcement", true),
      strOpt("title", "Judul baru", false),
      strOpt("description", "Deskripsi baru", false),
      strOpt("category", "Kategori baru", false, ANNOUNCEMENT_CATEGORY_CHOICES),
      strOpt("priority", "Prioritas baru", false, PRIORITY_CHOICES),
      strOpt("image_url", "URL gambar HTTPS baru", false),
    ],
  },
  {
    name: "delete",
    description: "Hapus announcement berdasarkan ID (dengan konfirmasi)",
    dm_permission: false,
    options: [strOpt("announcement_id", "ID announcement yang dihapus", true)],
  },
  {
    name: "deleteannounce",
    description: "Alias hapus announcement dari server & aplikasi (dengan konfirmasi)",
    dm_permission: false,
    options: [strOpt("announcement_id", "ID announcement yang dihapus", true)],
  },
  {
    name: "schedule",
    description: "Jadwalkan announcement untuk tayang otomatis dalam beberapa jam ke depan",
    dm_permission: false,
    options: [
      strOpt("title", "Judul announcement terjadwal", true),
      strOpt("description", "Deskripsi announcement", true),
      intOpt("delay_minutes", "Tunda publikasi (menit dari sekarang)", true),
      strOpt("category", "Kategori", false, ANNOUNCEMENT_CATEGORY_CHOICES),
      strOpt("priority", "Prioritas", false, PRIORITY_CHOICES),
    ],
  },
  {
    name: "cancel",
    description: "Batalkan announcement terjadwal",
    dm_permission: false,
    options: [strOpt("announcement_id", "ID announcement terjadwal", true)],
  },
  {
    name: "maintenance",
    description: "Aktifkan atau matikan mode maintenance remote (dengan konfirmasi)",
    dm_permission: false,
    options: [
      boolOpt("enabled", "Aktifkan maintenance?", true),
      strOpt("title", "Judul maintenance", false),
      strOpt("description", "Penjelasan maintenance", false),
      strOpt("estimated_completion", "Estimasi selesai", false),
    ],
  },
  {
    name: "event",
    description: "Kirim pengumuman event DRX ke aplikasi",
    dm_permission: false,
    options: [
      strOpt("title", "Judul event", true),
      strOpt("description", "Detail event", true),
      strOpt("image_url", "Banner HTTPS (opsional)", false),
      strOpt("button_url", "Link/route event (opsional)", false),
    ],
  },
  {
    name: "tips",
    description: "Terbitkan tips gaming baru secara manual atau pemicu Auto Info Bot",
    dm_permission: false,
    options: [
      strOpt("title", "Judul tips (kosongkan untuk ambil otomatis non-duplikat)", false),
      strOpt("description", "Isi tips", false),
    ],
  },
  {
    name: "updateinfo",
    description: "Kirim informasi pembaruan versi ke feed announcement",
    dm_permission: false,
    options: [
      strOpt("version", "Versi rilis (misal 1.35.0)", true),
      strOpt("changelog", "Ringkasan changelog", true),
    ],
  },
  {
    name: "update",
    description: "Publikasikan metadata update APK terbaru untuk Auto Updater Android",
    dm_permission: false,
    options: [
      strOpt("version", "Version name (misal 1.35.0)", true),
      intOpt("version_code", "Version code integer", true),
      strOpt("title", "Judul rilis", true),
      strOpt("description", "Deskripsi rilis", true),
      strOpt("download_url", "URL HTTPS unduhan APK", true),
      strOpt("release_notes", "Changelog lengkap", true),
      boolOpt("force_update", "Wajib update?", false),
      intOpt("minimum_supported_version", "Minimum versionCode didukung", false),
      strOpt("checksum_sha256", "Checksum SHA-256 APK (opsional)", false),
    ],
  },
  {
    name: "setversion",
    description: "Atur versi terbaru APK yang tersedia di Remote Config",
    dm_permission: false,
    options: [
      strOpt("version", "Version name terbaru", true),
      intOpt("version_code", "Version code terbaru", true),
      strOpt("download_url", "URL HTTPS APK terbaru", true),
    ],
  },
  {
    name: "alert",
    description: "Kirim peringatan penting ke aplikasi",
    dm_permission: false,
    options: [
      strOpt("title", "Judul alert", true),
      strOpt("description", "Isi alert", true),
      strOpt("priority", "Prioritas", false, PRIORITY_CHOICES),
      strOpt("target", "Target audiens", false, [
        { name: "ALL", value: "ALL" },
        { name: "OUTDATED", value: "OUTDATED" },
        { name: "LATEST", value: "LATEST" },
      ]),
    ],
  },
  {
    name: "popup",
    description: "Kelola popup banner pengumuman di aplikasi Android",
    dm_permission: false,
    options: [
      boolOpt("enabled", "Aktifkan popup?", true),
      strOpt("title", "Judul popup", false),
      strOpt("description", "Deskripsi popup", false),
      strOpt("image_url", "URL banner HTTPS", false),
      strOpt("button_text", "Teks tombol", false),
      strOpt("button_url", "URL tombol / drx://", false),
      intOpt("duration", "Durasi tayang (jam)", false),
    ],
  },
  {
    name: "publish",
    description: "Aktifkan/publikasikan ulang announcement berdasarkan ID",
    dm_permission: false,
    options: [strOpt("announcement_id", "ID announcement", true)],
  },
  {
    name: "unpublish",
    description: "Nonaktifkan announcement berdasarkan ID",
    dm_permission: false,
    options: [strOpt("announcement_id", "ID announcement", true)],
  },
  {
    name: "autoinfo",
    description: "Atur atau picu Automatic DRX Information Bot",
    dm_permission: false,
    options: [
      strOpt("action", "Aksi bot otomatis", true, [
        { name: "trigger_now", value: "trigger_now" },
        { name: "pause", value: "pause" },
        { name: "resume", value: "resume" },
      ]),
      intOpt("interval_minutes", "Jeda antar posting otomatis (minimal 60 menit)", false),
    ],
  },
  {
    name: "statistics",
    description: "Tampilkan Owner Dashboard & statistik nyata dari database backend",
    dm_permission: false,
  },
  {
    name: "history",
    description: "Lihat riwayat announcement & update terbaru",
    dm_permission: false,
  },
  {
    name: "audit",
    description: "Lihat log audit tindakan owner terbaru",
    dm_permission: false,
  },
  {
    name: "botstatus",
    description: "Periksa status koneksi Discord Bot & server lock",
    dm_permission: false,
  },
  {
    name: "systemhealth",
    description: "Periksa kesehatan backend, database, Firebase & scheduler",
    dm_permission: false,
  },
  {
    name: "faq",
    description: "Tampilkan panduan ringkas pengoperasian DRX Control Bot",
    dm_permission: false,
  },
  {
    name: "feedback",
    description: "Lihat feedback pengguna terbaru atau kirim catatan feedback",
    dm_permission: false,
    options: [strOpt("note", "Catatan opsional untuk disimpan", false)],
  },
];
