export type SearchFilter =
  | 'Semua'
  | 'Apps'
  | 'Activities'
  | 'Kontak'
  | 'Files'
  | 'Images'
  | 'Video'
  | 'Docs'
  | 'Audio'
  | 'Settings';

export const SEARCH_FILTERS: SearchFilter[] = [
  'Semua',
  'Apps',
  'Activities',
  'Kontak',
  'Files',
  'Images',
  'Video',
  'Docs',
  'Audio',
  'Settings',
];

export const PRIMARY_SEARCH_FILTERS: SearchFilter[] = [
  'Semua',
  'Apps',
  'Files',
  'Settings',
  'Kontak',
  'Activities',
];

export const FILE_SUB_FILTERS: { id: SearchFilter; label: string }[] = [
  { id: 'Files', label: 'Semua File' },
  { id: 'Images', label: 'Gambar' },
  { id: 'Video', label: 'Video' },
  { id: 'Docs', label: 'Dokumen' },
  { id: 'Audio', label: 'Audio' },
];

export type AppCategory = 'Semua' | 'Komunikasi' | 'Media' | 'Produktivitas' | 'Sistem';

export const APP_CATEGORIES: AppCategory[] = [
  'Semua',
  'Komunikasi',
  'Media',
  'Produktivitas',
  'Sistem',
];

const APP_CATEGORY_MAP: Record<string, Exclude<AppCategory, 'Semua'>> = {
  'com.android.dialer': 'Komunikasi',
  'com.google.android.apps.messaging': 'Komunikasi',
  'com.whatsapp': 'Komunikasi',
  'com.google.android.gm': 'Komunikasi',
  'com.google.android.contacts': 'Komunikasi',
  'com.android.camera2': 'Media',
  'com.google.android.apps.photos': 'Media',
  'com.google.android.apps.youtube.music': 'Media',
  'com.android.fmradio': 'Media',
  'com.android.chrome': 'Produktivitas',
  'com.google.android.documentsui': 'Produktivitas',
  'com.google.android.calendar': 'Produktivitas',
  'com.google.android.deskclock': 'Produktivitas',
  'com.google.android.calculator': 'Produktivitas',
  'com.google.android.keep': 'Produktivitas',
  'com.google.android.apps.maps': 'Produktivitas',
  'com.github.android': 'Produktivitas',
  'com.termux': 'Produktivitas',
  'com.android.settings': 'Sistem',
  'com.android.vending': 'Sistem',
};

export function getAppCategory(
  packageName: string,
  overrides?: Record<string, Exclude<AppCategory, 'Semua'>>
): Exclude<AppCategory, 'Semua'> {
  if (overrides && overrides[packageName]) return overrides[packageName];
  return APP_CATEGORY_MAP[packageName] || 'Sistem';
}

/**
 * Returns a positive score if `query` matches `target` directly, by subsequence, or by small typo distance;
 * returns 0 when there is no match. Higher is better.
 */
export function fuzzyScore(query: string, target: string): number {
  const q = query.trim().toLowerCase();
  const t = target.toLowerCase();
  if (!q) return 1;
  if (t === q) return 100;
  if (t.startsWith(q)) return 90;
  if (t.includes(q)) return 75;

  // Ordered subsequence check (e.g. "whtsp" -> "whatsapp")
  let qi = 0;
  for (let ti = 0; ti < t.length && qi < q.length; ti++) {
    if (t[ti] === q[qi]) qi++;
  }
  if (q.length >= 3 && qi === q.length) {
    return 55;
  }

  // Light typo tolerance (Levenshtein distance <= 1 for short words, <= 2 for longer words)
  if (q.length >= 4) {
    const words = t.split(/[\s._-]+/);
    const maxDist = q.length >= 6 ? 2 : 1;
    for (const w of words) {
      if (Math.abs(w.length - q.length) > maxDist) continue;
      if (levenshtein(q, w) <= maxDist) return 45;
    }
  }
  return 0;
}

export function fuzzyMatch(query: string, target: string): boolean {
  return fuzzyScore(query, target) > 0;
}

function levenshtein(a: string, b: string): number {
  const m = a.length;
  const n = b.length;
  const dp = new Array<number>(n + 1);
  for (let j = 0; j <= n; j++) dp[j] = j;
  for (let i = 1; i <= m; i++) {
    let prev = dp[0];
    dp[0] = i;
    for (let j = 1; j <= n; j++) {
      const temp = dp[j];
      const cost = a[i - 1] === b[j - 1] ? 0 : 1;
      dp[j] = Math.min(dp[j] + 1, dp[j - 1] + 1, prev + cost);
      prev = temp;
    }
  }
  return dp[n];
}

/**
 * Detects direct domain/URL input such as "detik.com", "sub.domain.co.id", or "https://example.com".
 */
export function detectDirectUrl(raw: string): { displayUrl: string; fullUrl: string } | null {
  const trimmed = raw.trim();
  if (!trimmed || /\s/.test(trimmed)) return null;
  if (/^https?:\/\/[^\s/]+\.[a-z]{2,24}(\/.*)?$/i.test(trimmed)) {
    return {
      displayUrl: trimmed.replace(/^https?:\/\//i, ''),
      fullUrl: trimmed,
    };
  }
  // Matches domain like xxx.xx, xxx.xxxxx.xx, with optional path/query
  if (/^(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,24}(?:[/:?#][^\s]*)?$/i.test(trimmed)) {
    return {
      displayUrl: trimmed,
      fullUrl: `https://${trimmed}`,
    };
  }
  return null;
}

/**
 * Safe pure arithmetic evaluator for quick calculator in Unified Search.
 * Supports +, -, *, /, x, ×, ÷, parentheses, decimals, and unary minus.
 */
export function evaluateQuickCalc(raw: string): { expression: string; result: string } | null {
  const normalized = raw
    .trim()
    .replace(/×/g, '*')
    .replace(/÷/g, '/')
    .replace(/,/g, '.')
    .replace(/\s+/g, '');
  if (!normalized || normalized.length < 3 || normalized.length > 64) return null;
  if (!/^[0-9+\-*/().]+$/.test(normalized)) return null;
  if (!/[+\-*/]/.test(normalized.replace(/^-/, ''))) return null;
  if (!/\d/.test(normalized)) return null;

  let pos = 0;
  const peek = () => normalized[pos];

  const parseExpr = (): number => {
    let left = parseTerm();
    while (peek() === '+' || peek() === '-') {
      const op = normalized[pos++];
      const right = parseTerm();
      left = op === '+' ? left + right : left - right;
    }
    return left;
  };

  const parseTerm = (): number => {
    let left = parseFactor();
    while (peek() === '*' || peek() === '/') {
      const op = normalized[pos++];
      const right = parseFactor();
      if (op === '/') {
        if (right === 0) return NaN;
        left /= right;
      } else {
        left *= right;
      }
    }
    return left;
  };

  const parseFactor = (): number => {
    if (peek() === '+') {
      pos++;
      return parseFactor();
    }
    if (peek() === '-') {
      pos++;
      return -parseFactor();
    }
    if (peek() === '(') {
      pos++;
      const val = parseExpr();
      if (peek() !== ')') return NaN;
      pos++;
      return val;
    }
    const start = pos;
    while (pos < normalized.length && /[0-9.]/.test(normalized[pos])) pos++;
    if (start === pos) return NaN;
    const token = normalized.slice(start, pos);
    if ((token.match(/\./g) || []).length > 1) return NaN;
    return Number(token);
  };

  const value = parseExpr();
  if (pos !== normalized.length || !Number.isFinite(value)) return null;

  const rounded = Math.round(value * 1_000_000) / 1_000_000;
  const formatted = new Intl.NumberFormat('id-ID', { maximumFractionDigits: 6 }).format(rounded);
  return {
    expression: raw.trim(),
    result: formatted,
  };
}

/**
 * Offline unit & approximate currency converter for Unified Search.
 * Examples: "10 km to m", "25 c ke f", "2 gb to mb", "50 usd to idr".
 */
export function evaluateQuickConvert(
  raw: string
): { expression: string; result: string; unit: string; note?: string } | null {
  const m = raw
    .trim()
    .toLowerCase()
    .match(/^(-?\d+(?:[.,]\d+)?)\s*([a-z]+)\s+(?:to|ke|in|=)\s*([a-z]+)$/);
  if (!m) return null;

  const value = Number(m[1].replace(',', '.'));
  if (!Number.isFinite(value)) return null;
  const from = m[2];
  const to = m[3];
  if (from === to) return null;

  const fmt = (n: number, maxFrac = 4) =>
    new Intl.NumberFormat('id-ID', { maximumFractionDigits: maxFrac }).format(
      Math.abs(n) < 1e-12 ? 0 : n
    );

  // Temperature
  const tempUnits = new Set(['c', 'f', 'k']);
  if (tempUnits.has(from) && tempUnits.has(to)) {
    const celsius = from === 'c' ? value : from === 'f' ? ((value - 32) * 5) / 9 : value - 273.15;
    const out = to === 'c' ? celsius : to === 'f' ? (celsius * 9) / 5 + 32 : celsius + 273.15;
    const label = to === 'c' ? '°C' : to === 'f' ? '°F' : 'K';
    return { expression: raw.trim(), result: `${fmt(out, 2)} ${label}`, unit: label };
  }

  // Factor-based tables (unit -> base)
  const tables: { map: Record<string, number>; note?: string; maxFrac?: number }[] = [
    { map: { mm: 0.001, cm: 0.01, m: 1, km: 1000, in: 0.0254, ft: 0.3048, mi: 1609.344 } },
    { map: { mg: 0.001, g: 1, kg: 1000, oz: 28.3495, lb: 453.592 } },
    { map: { b: 1, kb: 1024, mb: 1024 ** 2, gb: 1024 ** 3, tb: 1024 ** 4 } },
    {
      map: { idr: 1, rp: 1, usd: 16000, eur: 17300, sgd: 11900, jpy: 105, myr: 3600 },
      note: 'Kurs estimasi offline',
      maxFrac: 2,
    },
  ];

  for (const t of tables) {
    if (from in t.map && to in t.map) {
      const base = value * t.map[from];
      const out = base / t.map[to];
      const displayUnit = to === 'rp' ? 'IDR' : to.toUpperCase();
      return {
        expression: raw.trim(),
        result: `${fmt(out, t.maxFrac ?? 4)} ${displayUnit}`,
        unit: displayUnit,
        note: t.note,
      };
    }
  }

  return null;
}

export const WALLPAPERS = [
  {
    id: 'alpine',
    label: 'Alpine Dusk',
    url: '/src/assets/images/wallpaper_alpine_dusk_1797745330977.jpg',
    isDark: true,
  },
  {
    id: 'coastal',
    label: 'Coastal Mist',
    url: '/src/assets/images/wallpaper_coastal_mist_1797745332126.jpg',
    isDark: false,
  },
  {
    id: 'arch',
    label: 'Architectural Light',
    url: '/src/assets/images/wallpaper_architectural_light_1797745334874.jpg',
    isDark: false,
  },
];

export interface MockApp {
  label: string;
  packageName: string;
  versionName: string;
  color: string;
  iconKey: string;
  shortcuts: string[];
}

export const INITIAL_APPS: MockApp[] = [
  { label: 'Telepon', packageName: 'com.android.dialer', versionName: '14.2', color: '#16A34A', iconKey: 'phone', shortcuts: ['Panggil Favorit', 'Riwayat Panggilan'] },
  { label: 'Pesan', packageName: 'com.google.android.apps.messaging', versionName: '2026.1', color: '#2563EB', iconKey: 'message', shortcuts: ['Pesan Baru', 'Pesan Belum Dibaca'] },
  { label: 'Chrome', packageName: 'com.android.chrome', versionName: '132.0', color: '#EA4335', iconKey: 'globe', shortcuts: ['Tab Baru', 'Tab Samaran'] },
  { label: 'Kamera', packageName: 'com.android.camera2', versionName: '9.4', color: '#334155', iconKey: 'camera', shortcuts: ['Ambil Selfie', 'Rekam Video'] },
  { label: 'Galeri', packageName: 'com.google.android.apps.photos', versionName: '6.98', color: '#0284C7', iconKey: 'image', shortcuts: ['Tangkapan Layar', 'Favorit'] },
  { label: 'File Saya', packageName: 'com.google.android.documentsui', versionName: '14.0', color: '#D97706', iconKey: 'folder', shortcuts: ['Download', 'Dokumen Terbaru'] },
  { label: 'Musik', packageName: 'com.google.android.apps.youtube.music', versionName: '7.28', color: '#DC2626', iconKey: 'music', shortcuts: ['Putar Terakhir', 'Unduhan'] },
  { label: 'Kalender', packageName: 'com.google.android.calendar', versionName: '2026.4', color: '#1D4ED8', iconKey: 'calendar', shortcuts: ['Jadwal Baru', 'Agenda Hari Ini'] },
  { label: 'Jam', packageName: 'com.google.android.deskclock', versionName: '7.9', color: '#475569', iconKey: 'clock', shortcuts: ['Setel Alarm', 'Mulai Timer'] },
  { label: 'Kalkulator', packageName: 'com.google.android.calculator', versionName: '8.7', color: '#0F766E', iconKey: 'calculator', shortcuts: ['Riwayat Hitung'] },
  { label: 'Catatan', packageName: 'com.google.android.keep', versionName: '5.24', color: '#CA8A04', iconKey: 'note', shortcuts: ['Catatan Baru', 'Daftar Centang'] },
  { label: 'Peta', packageName: 'com.google.android.apps.maps', versionName: '11.150', color: '#15803D', iconKey: 'map', shortcuts: ['Navigasi Rumah', 'SPBU Terdekat'] },
  { label: 'Kontak', packageName: 'com.google.android.contacts', versionName: '4.42', color: '#2563EB', iconKey: 'users', shortcuts: ['Tambah Kontak'] },
  { label: 'Email', packageName: 'com.google.android.gm', versionName: '2026.2', color: '#B91C1C', iconKey: 'mail', shortcuts: ['Tulis Email', 'Kotak Masuk'] },
  { label: 'WhatsApp', packageName: 'com.whatsapp', versionName: '2.26.2', color: '#16A34A', iconKey: 'chat', shortcuts: ['Chat Baru', 'Status'] },
  { label: 'GitHub', packageName: 'com.github.android', versionName: '1.170', color: '#111827', iconKey: 'code', shortcuts: ['Notifikasi', 'Repository'] },
  { label: 'Terminal', packageName: 'com.termux', versionName: '0.118', color: '#1E293B', iconKey: 'terminal', shortcuts: ['Sesi Baru'] },
  { label: 'Setelan', packageName: 'com.android.settings', versionName: '14.0', color: '#4B5563', iconKey: 'settings', shortcuts: ['Wi-Fi', 'Baterai', 'Penyimpanan'] },
  { label: 'Play Store', packageName: 'com.android.vending', versionName: '44.2', color: '#0891B2', iconKey: 'bag', shortcuts: ['Aplikasi Saya', 'Update'] },
  { label: 'Radio', packageName: 'com.android.fmradio', versionName: '4.1', color: '#64748B', iconKey: 'radio', shortcuts: ['Saluran Tersimpan'] },
];

export interface NovaActionDef {
  id: string;
  title: string;
  subtitle: string;
  keywords: string[];
}

export const NOVA_ACTIONS: NovaActionDef[] = [
  { id: 'app_drawer', title: 'App Drawer', subtitle: 'Buka laci seluruh aplikasi', keywords: ['drawer', 'apps', 'laci'] },
  { id: 'lock_screen', title: 'Lock Screen', subtitle: 'Kunci layar segera', keywords: ['lock', 'kunci', 'sleep'] },
  { id: 'expand_notifications', title: 'Expand Notifications', subtitle: 'Tarik panel notifikasi', keywords: ['notif', 'notification', 'notifikasi', 'panel'] },
  { id: 'expand_quick_settings', title: 'Expand Quick Settings', subtitle: 'Buka setelan cepat sistem', keywords: ['quick', 'qs', 'setelan cepat', 'toggle'] },
  { id: 'recent_apps', title: 'Recent Apps', subtitle: 'Tampilkan aplikasi terbaru', keywords: ['recent', 'overview', 'terbaru'] },
  { id: 'screenshot', title: 'Screenshot', subtitle: 'Ambil tangkapan layar', keywords: ['screenshot', 'ss', 'tangkap'] },
  { id: 'toggle_wifi', title: 'Toggle WiFi', subtitle: 'Aktifkan / matikan Wi-Fi', keywords: ['wifi', 'wi-fi', 'internet'] },
  { id: 'toggle_bluetooth', title: 'Toggle Bluetooth', subtitle: 'Aktifkan / matikan Bluetooth', keywords: ['bluetooth', 'bt'] },
  { id: 'toggle_flashlight', title: 'Toggle Flashlight', subtitle: 'Nyalakan / matikan senter', keywords: ['flash', 'senter', 'torch', 'lampu'] },
  { id: 'open_camera', title: 'Open Camera', subtitle: 'Buka aplikasi kamera', keywords: ['camera', 'kamera', 'foto'] },
];

export interface MockIndexedFile {
  id: number;
  name: string;
  extension: string;
  category: 'IMAGE' | 'VIDEO' | 'AUDIO' | 'DOCUMENT' | 'APK' | 'ARCHIVE';
  size: string;
  folder: string;
  date: string;
  path: string;
}

export const INITIAL_INDEXED_FILES: MockIndexedFile[] = [
  { id: 1, name: 'sunset_bromo.jpg', extension: 'jpg', category: 'IMAGE', size: '3.8 MB', folder: 'DCIM', date: '18 Des 2026', path: '/storage/emulated/0/DCIM/Camera/sunset_bromo.jpg' },
  { id: 2, name: 'mockup_home_launcher.png', extension: 'png', category: 'IMAGE', size: '1.2 MB', folder: 'Pictures', date: '19 Des 2026', path: '/storage/emulated/0/Pictures/mockup_home_launcher.png' },
  { id: 3, name: 'demo_gesture_drawer.mp4', extension: 'mp4', category: 'VIDEO', size: '24.6 MB', folder: 'Movies', date: '17 Des 2026', path: '/storage/emulated/0/Movies/demo_gesture_drawer.mp4' },
  { id: 4, name: 'lofi_coding_session.mp3', extension: 'mp3', category: 'AUDIO', size: '6.4 MB', folder: 'Music', date: '12 Des 2026', path: '/storage/emulated/0/Music/lofi_coding_session.mp3' },
  { id: 5, name: 'Panduan_Harpa_Launcher.pdf', extension: 'pdf', category: 'DOCUMENT', size: '842 KB', folder: 'Documents', date: '19 Des 2026', path: '/storage/emulated/0/Documents/Panduan_Harpa_Launcher.pdf' },
  { id: 6, name: 'Laporan_Proyek_2026.docx', extension: 'docx', category: 'DOCUMENT', size: '410 KB', folder: 'Documents', date: '15 Des 2026', path: '/storage/emulated/0/Documents/Laporan_Proyek_2026.docx' },
  { id: 7, name: 'Daftar_Fitur_Checklist.xlsx', extension: 'xlsx', category: 'DOCUMENT', size: '128 KB', folder: 'Download', date: '16 Des 2026', path: '/storage/emulated/0/Download/Daftar_Fitur_Checklist.xlsx' },
  { id: 8, name: 'Presentasi_Arsitektur.pptx', extension: 'pptx', category: 'DOCUMENT', size: '5.1 MB', folder: 'Download', date: '14 Des 2026', path: '/storage/emulated/0/Download/Presentasi_Arsitektur.pptx' },
  { id: 9, name: 'harpalauncher.apk', extension: 'apk', category: 'APK', size: '7.6 MB', folder: 'Download', date: '20 Des 2026', path: '/storage/emulated/0/Download/harpalauncher.apk' },
  { id: 10, name: 'icon_pack_rounded.zip', extension: 'zip', category: 'ARCHIVE', size: '14.2 MB', folder: 'Download', date: '10 Des 2026', path: '/storage/emulated/0/Download/icon_pack_rounded.zip' },
];

export interface SystemSettingEntry {
  id: string;
  title: string;
  subtitle: string;
  keywords: string[];
  action: string;
  category: 'Network' | 'Device' | 'Apps' | 'Privacy' | 'System';
}

export const SYSTEM_SETTING_MAP: SystemSettingEntry[] = [
  { id: 'wifi', title: 'Wi-Fi', subtitle: 'Koneksi nirkabel & jaringan tersimpan', keywords: ['wifi', 'wi-fi', 'internet', 'jaringan', 'network'], action: 'Settings.ACTION_WIFI_SETTINGS', category: 'Network' },
  { id: 'bluetooth', title: 'Bluetooth', subtitle: 'Perangkat terhubung & pairing', keywords: ['bluetooth', 'bt', 'headset', 'speaker', 'earbuds'], action: 'Settings.ACTION_BLUETOOTH_SETTINGS', category: 'Network' },
  { id: 'airplane', title: 'Airplane Mode', subtitle: 'Mode pesawat & radio nirkabel', keywords: ['airplane', 'pesawat', 'flight'], action: 'Settings.ACTION_AIRPLANE_MODE_SETTINGS', category: 'Network' },
  { id: 'mobile_data', title: 'Mobile Network', subtitle: 'SIM card, roaming & jaringan seluler', keywords: ['data', 'seluler', 'sim', 'mobile', '4g', '5g'], action: 'Settings.ACTION_DATA_ROAMING_SETTINGS', category: 'Network' },
  { id: 'data_usage', title: 'Data Usage', subtitle: 'Pemakaian kuota & batas data', keywords: ['kuota', 'usage', 'pemakaian'], action: 'Settings.ACTION_DATA_USAGE_SETTINGS', category: 'Network' },
  { id: 'vpn', title: 'VPN', subtitle: 'Konfigurasi jaringan privat virtual', keywords: ['vpn', 'proxy', 'tunnel'], action: 'Settings.ACTION_VPN_SETTINGS', category: 'Network' },
  { id: 'nfc', title: 'NFC', subtitle: 'Near Field Communication & pembayaran', keywords: ['nfc', 'tap', 'e-money', 'flazz'], action: 'Settings.ACTION_NFC_SETTINGS', category: 'Network' },
  { id: 'wireless', title: 'Network & Internet', subtitle: 'Semua pengaturan nirkabel', keywords: ['wireless', 'koneksi', 'hotspot'], action: 'Settings.ACTION_WIRELESS_SETTINGS', category: 'Network' },
  { id: 'apn', title: 'Access Point Names', subtitle: 'Pengaturan APN operator', keywords: ['apn', 'operator', 'mms'], action: 'Settings.ACTION_APN_SETTINGS', category: 'Network' },
  { id: 'cast', title: 'Cast Screen', subtitle: 'Mirror layar ke TV atau Chromecast', keywords: ['cast', 'mirror', 'chromecast', 'tv'], action: 'Settings.ACTION_CAST_SETTINGS', category: 'Network' },
  { id: 'battery', title: 'Battery', subtitle: 'Status baterai, penggunaan & hemat daya', keywords: ['battery', 'baterai', 'power', 'daya'], action: 'Intent.ACTION_POWER_USAGE_SUMMARY', category: 'Device' },
  { id: 'battery_saver', title: 'Battery Saver', subtitle: 'Pengaturan penghemat baterai otomatis', keywords: ['saver', 'battery saver', 'hemat daya'], action: 'Settings.ACTION_BATTERY_SAVER_SETTINGS', category: 'Device' },
  { id: 'display', title: 'Display', subtitle: 'Kecerahan, ukuran font & timeout layar', keywords: ['display', 'layar', 'brightness', 'kecerahan', 'screen'], action: 'Settings.ACTION_DISPLAY_SETTINGS', category: 'Device' },
  { id: 'night_display', title: 'Night Light', subtitle: 'Filter cahaya biru & mode malam', keywords: ['night', 'malam', 'blue light'], action: 'Settings.ACTION_NIGHT_DISPLAY_SETTINGS', category: 'Device' },
  { id: 'sound', title: 'Sound & Vibration', subtitle: 'Volume media, dering, alarm & getar', keywords: ['sound', 'suara', 'volume', 'audio', 'dering'], action: 'Settings.ACTION_SOUND_SETTINGS', category: 'Device' },
  { id: 'zen_mode', title: 'Do Not Disturb', subtitle: 'Mode jangan ganggu & prioritas', keywords: ['dnd', 'jangan ganggu', 'silent', 'zen'], action: 'Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS', category: 'Device' },
  { id: 'wallpaper', title: 'Wallpaper', subtitle: 'Ubah gambar latar beranda & kunci', keywords: ['wallpaper', 'background', 'latar', 'tema'], action: 'Intent.ACTION_SET_WALLPAPER', category: 'Device' },
  { id: 'storage', title: 'Storage', subtitle: 'Penyimpanan internal & pembersihan cache', keywords: ['storage', 'penyimpanan', 'memori', 'space'], action: 'Settings.ACTION_INTERNAL_STORAGE_SETTINGS', category: 'Device' },
  { id: 'memory', title: 'Memory', subtitle: 'Penggunaan RAM perangkat', keywords: ['memory', 'ram', 'kinerja'], action: 'Settings.ACTION_MEMORY_CARD_SETTINGS', category: 'Device' },
  { id: 'home', title: 'Default Home App', subtitle: 'Pilih aplikasi launcher utama', keywords: ['home', 'launcher', 'default launcher', 'beranda'], action: 'Settings.ACTION_HOME_SETTINGS', category: 'Apps' },
  { id: 'apps', title: 'Apps & Notifications', subtitle: 'Kelola seluruh aplikasi terpasang', keywords: ['apps', 'aplikasi', 'manage apps', 'uninstall'], action: 'Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS', category: 'Apps' },
  { id: 'all_apps', title: 'All Applications', subtitle: 'Daftar lengkap termasuk aplikasi sistem', keywords: ['all apps', 'semua aplikasi', 'system apps'], action: 'Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS', category: 'Apps' },
  { id: 'default_apps', title: 'Default Apps', subtitle: 'Browser, telepon, SMS & launcher bawaan', keywords: ['default apps', 'bawaan', 'browser'], action: 'Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS', category: 'Apps' },
  { id: 'overlay', title: 'Display Over Other Apps', subtitle: 'Izin overlay jendela mengambang', keywords: ['overlay', 'draw over', 'floating'], action: 'Settings.ACTION_MANAGE_OVERLAY_PERMISSION', category: 'Apps' },
  { id: 'unknown_sources', title: 'Install Unknown Apps', subtitle: 'Izin instalasi APK di luar Play Store', keywords: ['unknown', 'apk', 'install'], action: 'Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES', category: 'Apps' },
  { id: 'write_settings', title: 'Modify System Settings', subtitle: 'Izin ubah pengaturan sistem', keywords: ['write settings', 'modify', 'ubah sistem'], action: 'Settings.ACTION_MANAGE_WRITE_SETTINGS', category: 'Apps' },
  { id: 'usage_access', title: 'Usage Access', subtitle: 'Akses statistik pemakaian aplikasi', keywords: ['usage access', 'screen time'], action: 'Settings.ACTION_USAGE_ACCESS_SETTINGS', category: 'Apps' },
  { id: 'notification', title: 'Notifications', subtitle: 'Kontrol notifikasi & bubble pesan', keywords: ['notification', 'notifikasi', 'alert', 'pemberitahuan'], action: 'Settings.ACTION_NOTIFICATION_SETTINGS', category: 'Apps' },
  { id: 'notification_listener', title: 'Notification Access', subtitle: 'Akses baca notifikasi untuk launcher', keywords: ['notification access', 'listener', 'badge'], action: 'Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS', category: 'Apps' },
  { id: 'security', title: 'Security', subtitle: 'Kunci layar, sidik jari & enkripsi', keywords: ['security', 'keamanan', 'lock', 'pin', 'kunci'], action: 'Settings.ACTION_SECURITY_SETTINGS', category: 'Privacy' },
  { id: 'privacy', title: 'Privacy', subtitle: 'Dashboard privasi & izin aplikasi', keywords: ['privacy', 'privasi', 'permission', 'izin'], action: 'Settings.ACTION_PRIVACY_SETTINGS', category: 'Privacy' },
  { id: 'location', title: 'Location', subtitle: 'GPS, akurasi & izin lokasi', keywords: ['location', 'lokasi', 'gps', 'maps'], action: 'Settings.ACTION_LOCATION_SOURCE_SETTINGS', category: 'Privacy' },
  { id: 'biometric', title: 'Biometric & Fingerprint', subtitle: 'Daftar sidik jari & wajah', keywords: ['biometric', 'fingerprint', 'sidik jari'], action: 'Settings.ACTION_BIOMETRIC_ENROLL', category: 'Privacy' },
  { id: 'accounts', title: 'Accounts & Sync', subtitle: 'Akun Google, email & sinkronisasi', keywords: ['account', 'akun', 'google', 'sync'], action: 'Settings.ACTION_SYNC_SETTINGS', category: 'System' },
  { id: 'add_account', title: 'Add Account', subtitle: 'Tambahkan akun baru ke perangkat', keywords: ['add account', 'tambah akun', 'login'], action: 'Settings.ACTION_ADD_ACCOUNT', category: 'System' },
  { id: 'language', title: 'Language & Input', subtitle: 'Bahasa sistem & tata letak keyboard', keywords: ['language', 'bahasa', 'locale'], action: 'Settings.ACTION_LOCALE_SETTINGS', category: 'System' },
  { id: 'input_method', title: 'Keyboard & Input', subtitle: 'Pilih keyboard default & kamus', keywords: ['keyboard', 'input', 'gboard'], action: 'Settings.ACTION_INPUT_METHOD_SETTINGS', category: 'System' },
  { id: 'date', title: 'Date & Time', subtitle: 'Tanggal, jam otomatis & zona waktu', keywords: ['date', 'time', 'tanggal', 'jam', 'waktu'], action: 'Settings.ACTION_DATE_SETTINGS', category: 'System' },
  { id: 'accessibility', title: 'Accessibility', subtitle: 'Layanan aksesibilitas & TalkBack', keywords: ['accessibility', 'aksesibilitas', 'talkback'], action: 'Settings.ACTION_ACCESSIBILITY_SETTINGS', category: 'System' },
  { id: 'developer', title: 'Developer Options', subtitle: 'USB debugging, animasi & GPU', keywords: ['developer', 'pengembang', 'adb', 'debug'], action: 'Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS', category: 'System' },
  { id: 'device_info', title: 'About Phone', subtitle: 'Versi Android, IMEI & build number', keywords: ['about', 'tentang ponsel', 'imei', 'build'], action: 'Settings.ACTION_DEVICE_INFO_SETTINGS', category: 'System' },
  { id: 'print', title: 'Printing', subtitle: 'Layanan cetak & printer nirkabel', keywords: ['print', 'printer', 'cetak'], action: 'Settings.ACTION_PRINT_SETTINGS', category: 'System' },
  { id: 'captioning', title: 'Captions', subtitle: 'Subtitle otomatis & gaya teks', keywords: ['caption', 'subtitle', 'cc'], action: 'Settings.ACTION_CAPTIONING_SETTINGS', category: 'System' },
  { id: 'voice_input', title: 'Voice Input', subtitle: 'Pengenalan suara & asisten', keywords: ['voice', 'suara', 'mic'], action: 'Settings.ACTION_VOICE_INPUT_SETTINGS', category: 'System' },
  { id: 'dream', title: 'Screen Saver', subtitle: 'Screensaver saat mengisi daya', keywords: ['dream', 'screensaver', 'daydream'], action: 'Settings.ACTION_DREAM_SETTINGS', category: 'Device' },
  { id: 'hard_keyboard', title: 'Physical Keyboard', subtitle: 'Pengaturan keyboard eksternal', keywords: ['physical keyboard', 'external'], action: 'Settings.ACTION_HARD_KEYBOARD_SETTINGS', category: 'System' },
  { id: 'search', title: 'Search Settings', subtitle: 'Preferensi pencarian sistem', keywords: ['search setting', 'pencarian'], action: 'Settings.ACTION_SEARCH_SETTINGS', category: 'System' },
  { id: 'settings_home', title: 'All System Settings', subtitle: 'Buka halaman utama Setelan Android', keywords: ['settings', 'setelan', 'pengaturan'], action: 'Settings.ACTION_SETTINGS', category: 'System' },
];

export interface CustomSearchKeyword {
  keyword: string;
  packageName: string;
  urlTemplate?: string;
}

export type AccentColorId = 'blue' | 'emerald' | 'purple' | 'amber' | 'rose' | 'cyan';

export const ACCENT_COLORS: { id: AccentColorId; label: string; hex: string }[] = [
  { id: 'blue', label: 'Biru', hex: '#3B82F6' },
  { id: 'emerald', label: 'Hijau', hex: '#10B981' },
  { id: 'purple', label: 'Ungu', hex: '#A855F7' },
  { id: 'amber', label: 'Oranye', hex: '#F59E0B' },
  { id: 'rose', label: 'Merah Rose', hex: '#F43F5E' },
  { id: 'cyan', label: 'Toska', hex: '#06B6D4' },
];

export function getAccentHex(id?: AccentColorId | string): string {
  return ACCENT_COLORS.find((c) => c.id === id)?.hex || '#3B82F6';
}

export interface LauncherConfig {
  version: number;
  desktopGrid: '4x4' | '4x5' | '5x5' | '5x6' | '6x5' | '6x6';
  snapToGrid: boolean;
  iconSize: number;
  showLabels: boolean;
  wallpaperScrolling: boolean;
  addNewAppsToHome: boolean;
  searchBarPosition: 'top' | 'bottom';
  showCustomStatusBar: boolean;
  homeClockDraggable: boolean;
  homeClockOffsetX: number;
  homeClockOffsetY: number;
  homeClockSize?: number;
  homeDateSize?: number;
  accentColor?: AccentColorId;
  drawerStyle: 'vertical' | 'horizontal' | 'list';
  drawerGrid: 4 | 5 | 6;
  drawerSearchBar: boolean;
  drawerSearchBarPosition: 'top' | 'bottom';
  drawerTabBar: boolean;
  loadingIndicatorMode: 'bar' | 'popup';
  performanceMode: 'normal' | 'light';
  disabledBuiltInKeywords: string[];
  enabledKeywordPackages: string[];
  hiddenApps: string[];
  dockEnabled: boolean;
  dockPages: 1 | 2 | 3;
  dockIcons: number;
  dockDraggable: boolean;
  dockBackground: 'rect' | 'rounded' | 'none';
  iconTheme: 'system' | 'rounded' | 'squircle';
  darkMode: 'auto' | 'always_dark' | 'always_light';
  drawerBackground: 'putih' | 'hitam' | 'blur' | 'transparan';
  searchBarStyle: 'pill' | 'pixel';
  myAppsPopupPosition: 'bottom' | 'lower' | 'center';
  notificationBadgesEnabled: boolean;
  customSearchKeywords: CustomSearchKeyword[];
  gestureSwipeUp: 'app_drawer' | 'search' | 'nothing';
  gestureSwipeDown: 'notifications' | 'search' | 'nothing';
  gestureDoubleTap: 'lock_screen' | 'app_drawer' | 'nothing';
  gesturePinch: 'overview' | 'nothing';
  fileSearchEnabled: boolean;
  indexedFolders: string[];
  wallpaperId: string;
  lockLayout: boolean;
  focusMode: boolean;
  vaultPin: string;
  autoOrganizeFolders: boolean;
  customAppCategories: Record<string, Exclude<AppCategory, 'Semua'>>;
  ultraMinimalMode: boolean;
  textModeFontSize?: number;
  drawerTextSize?: number;
  drawerSliderAnimSize?: number;
  drawerTransparency?: number;
  folderTransparency?: number;
  hudSize?: number;
  hudColorMode?: 'random' | 'accent';
  quickBrightness: number;
  quickVolume: number;
}

export interface LauncherPreset {
  id: 'minimal' | 'compact' | 'onehand';
  label: string;
  desc: string;
  patch: Partial<LauncherConfig>;
}

export const LAUNCHER_PRESETS: LauncherPreset[] = [
  {
    id: 'minimal',
    label: 'Minimal',
    desc: 'Bersih, tanpa label, dock transparan',
    patch: {
      desktopGrid: '4x5',
      showLabels: false,
      dockBackground: 'none',
      dockIcons: 4,
      searchBarPosition: 'bottom',
      drawerStyle: 'list',
      drawerSearchBarPosition: 'bottom',
      iconTheme: 'rounded',
    },
  },
  {
    id: 'compact',
    label: 'Padat',
    desc: 'Grid 6x6, ikon ringkas, cepat dicari',
    patch: {
      desktopGrid: '6x6',
      showLabels: true,
      iconSize: 90,
      dockBackground: 'rounded',
      dockIcons: 6,
      searchBarPosition: 'top',
      drawerStyle: 'vertical',
      drawerGrid: 6,
      iconTheme: 'squircle',
    },
  },
  {
    id: 'onehand',
    label: 'Satu Tangan',
    desc: 'Search & popup di bawah jangkauan jempol',
    patch: {
      desktopGrid: '5x5',
      showLabels: true,
      iconSize: 105,
      dockBackground: 'rounded',
      dockIcons: 5,
      searchBarPosition: 'bottom',
      drawerSearchBarPosition: 'bottom',
      myAppsPopupPosition: 'bottom',
      drawerStyle: 'vertical',
      drawerGrid: 4,
    },
  },
];

export const INITIAL_UNREAD_BADGES: Record<string, number> = {
  'com.whatsapp': 4,
  'com.google.android.gm': 2,
  'com.google.android.apps.messaging': 1,
  'com.github.android': 3,
};

export const PRESET_KEYWORDS = [
  { key: 'youtube', aliases: ['youtube', 'yt'], label: 'YouTube', example: 'youtube deddy corbuzier', desc: 'Cari video langsung di YouTube' },
  { key: 'gmail', aliases: ['gmail', 'email', 'mail'], label: 'Gmail', example: 'gmail tagihan', desc: 'Cari email aktif di Gmail' },
  { key: 'chatgpt', aliases: ['chatgpt', 'gpt'], label: 'ChatGPT', example: 'chatgpt resep rendang', desc: 'Buka ChatGPT & kirim prompt langsung' },
  { key: 'whatsapp', aliases: ['whatsapp', 'wa'], label: 'WhatsApp', example: 'wa ibu', desc: 'Cari kontak terdaftar & chat WhatsApp' },
  { key: 'chrome', aliases: ['chrome'], label: 'Chrome', example: 'chrome berita terbaru', desc: 'Buka URL atau pencarian di Chrome' },
  { key: 'google', aliases: ['google'], label: 'Google', example: 'google cuaca jakarta', desc: 'Cari informasi langsung di Google' },
  { key: 'shopee', aliases: ['shopee'], label: 'Shopee', example: 'shopee keyboard', desc: 'Cari produk langsung di Shopee' },
  { key: 'tokopedia', aliases: ['tokopedia', 'tokped'], label: 'Tokopedia', example: 'tokped ssd nvme', desc: 'Cari produk langsung di Tokopedia' },
  { key: 'maps', aliases: ['maps'], label: 'Maps', example: 'maps spbu terdekat', desc: 'Cari lokasi & rute di Maps' },
  { key: 'spotify', aliases: ['spotify'], label: 'Spotify', example: 'spotify tulus', desc: 'Cari lagu di Spotify' },
  { key: 'playstore', aliases: ['playstore'], label: 'Play Store', example: 'playstore kalkulator', desc: 'Cari aplikasi di Play Store' },
  { key: 'tiktok', aliases: ['tiktok', 'tt'], label: 'TikTok', example: 'tiktok resep kopi', desc: 'Cari video di TikTok' },
  { key: 'instagram', aliases: ['instagram', 'ig'], label: 'Instagram', example: 'ig nasa', desc: 'Cari tagar/profil di Instagram' },
  { key: 'telegram', aliases: ['telegram', 'tg'], label: 'Telegram', example: 'telegram android', desc: 'Buka pencarian di Telegram' },
  { key: 'github', aliases: ['github', 'gh'], label: 'GitHub', example: 'github harpa-launcher', desc: 'Cari repository di GitHub' },
];

export const HELP_ACTIVITIES_GUIDE = [
  { title: 'Ekstra Redup', cls: '.Settings$ReduceBrightColorsSettingsActivity', desc: 'Menurunkan kecerahan layar lebih gelap dari batas minimum untuk ruangan gelap.' },
  { title: 'Penghemat Data', cls: '.Settings$DataSaverSummaryActivity', desc: 'Membatasi penggunaan data latar belakang agar kuota lebih hemat.' },
  { title: 'Ukuran Layar', cls: '.display.ScreenZoomActivity', desc: 'Mengatur skala DPI ikon, teks, dan antarmuka sistem.' },
  { title: 'WebView DevTools', cls: '.devui.MainActivity', desc: 'Memeriksa versi, flag eksperimen, dan log Android System WebView.' },
  { title: 'Opsi Developer', cls: '.DevelopmentSettingsDashboardActivity', desc: 'USB Debugging, skala animasi, batas proses latar belakang, dll.' },
  { title: 'Penggunaan Data', cls: '.Settings$DataUsageSummaryActivity', desc: 'Statistik pemakaian kuota seluler dan Wi-Fi per aplikasi.' },
  { title: 'Akses Notifikasi', cls: '.Settings$NotificationAccessSettingsActivity', desc: 'Mengaktifkan izin untuk Badge Hijau & indeks chat WhatsApp.' },
  { title: 'Akses Semua File', cls: '.Settings$ManageAppAllFilesAccessActivity', desc: 'Izin penuh memindai memori internal, SD Card, dan USB OTG.' },
];

export const DEFAULT_LAUNCHER_CONFIG: LauncherConfig = {
  version: 2,
  desktopGrid: '5x5',
  snapToGrid: true,
  iconSize: 100,
  showLabels: true,
  wallpaperScrolling: true,
  addNewAppsToHome: false,
  searchBarPosition: 'top',
  showCustomStatusBar: false,
  homeClockDraggable: true,
  homeClockOffsetX: 0,
  homeClockOffsetY: 0,
  homeClockSize: 28,
  homeDateSize: 10.5,
  accentColor: 'blue',
  drawerStyle: 'vertical',
  drawerGrid: 5,
  drawerSearchBar: true,
  drawerSearchBarPosition: 'top',
  drawerTabBar: true,
  loadingIndicatorMode: 'bar',
  performanceMode: 'normal',
  disabledBuiltInKeywords: [],
  enabledKeywordPackages: ['com.github.android'],
  hiddenApps: [],
  dockEnabled: true,
  dockPages: 1,
  dockIcons: 5,
  dockDraggable: true,
  dockBackground: 'rounded',
  iconTheme: 'rounded',
  darkMode: 'auto',
  drawerBackground: 'blur',
  searchBarStyle: 'pill',
  myAppsPopupPosition: 'bottom',
  notificationBadgesEnabled: true,
  customSearchKeywords: [
    { keyword: 'chatgpt', packageName: 'com.android.chrome', urlTemplate: 'https://chatgpt.com/?q={query}' },
  ],
  gestureSwipeUp: 'app_drawer',
  gestureSwipeDown: 'notifications',
  gestureDoubleTap: 'lock_screen',
  gesturePinch: 'overview',
  fileSearchEnabled: true,
  indexedFolders: ['Semua'],
  wallpaperId: 'alpine',
  lockLayout: false,
  focusMode: false,
  vaultPin: '',
  autoOrganizeFolders: false,
  customAppCategories: {},
  ultraMinimalMode: false,
  textModeFontSize: 17,
  drawerTextSize: 12,
  drawerSliderAnimSize: 18,
  drawerTransparency: 20,
  folderTransparency: 15,
  hudSize: 100,
  hudColorMode: 'random',
  quickBrightness: 100,
  quickVolume: 70,
};

export interface MockContact {
  id: string;
  displayName: string;
  phoneNumber: string;
  isWhatsApp: boolean;
  email?: string;
  lastSnippet?: string;
}

export const INITIAL_CONTACTS: MockContact[] = [
  { id: 'c0', displayName: 'Ibu', phoneNumber: '+62 811-2233-4455', isWhatsApp: true, lastSnippet: 'WA: Nak, sudah makan?' },
  { id: 'c0b', displayName: 'Ibu Kost', phoneNumber: '+62 812-0000-1122', isWhatsApp: true, lastSnippet: 'WA: Listrik token bulan ini ya' },
  { id: 'c1', displayName: 'Budi Santoso', phoneNumber: '+62 812-3456-7890', isWhatsApp: true, email: 'budi.santoso@gmail.com', lastSnippet: 'WA: Bro, APK barunya sudah build?' },
  { id: 'c2', displayName: 'Siti Rahma', phoneNumber: '+62 813-9876-5432', isWhatsApp: true, email: 'siti.rahma@gmail.com', lastSnippet: 'WA: Kirim file PDF panduan ya' },
  { id: 'c3', displayName: 'Andi Wijaya', phoneNumber: '+62 856-1122-3344', isWhatsApp: true, email: 'andi.wijaya@gmail.com', lastSnippet: 'Gmail: Undangan Review Launcher' },
  { id: 'c4', displayName: 'Rizky Pratama', phoneNumber: '+62 821-5566-7788', isWhatsApp: false, email: 'rizky.dev@gmail.com' },
  { id: 'c5', displayName: 'Dina Kusuma', phoneNumber: '+62 877-2233-4455', isWhatsApp: true, lastSnippet: 'WA: OTW meeting jam 10' },
];

export interface MockActivityEntry {
  appLabel: string;
  activityLabel: string;
  packageName: string;
  activityName: string;
  totalActivities: number;
  exported: boolean;
}

export const INITIAL_ACTIVITIES: MockActivityEntry[] = [
  {
    appLabel: 'Setelan',
    activityLabel: 'Penghemat data',
    packageName: 'com.android.settings',
    activityName: 'com.android.settings.Settings$DataSaverSummaryActivity',
    totalActivities: 142,
    exported: true,
  },
  {
    appLabel: 'Setelan',
    activityLabel: 'Ekstra redup',
    packageName: 'com.android.settings',
    activityName: 'com.android.settings.Settings$ReduceBrightColorsSettingsActivity',
    totalActivities: 142,
    exported: true,
  },
  {
    appLabel: 'Setelan',
    activityLabel: 'Ukuran layar',
    packageName: 'com.android.settings',
    activityName: 'com.android.settings.display.ScreenZoomActivity',
    totalActivities: 142,
    exported: true,
  },
  {
    appLabel: 'Android System WebView',
    activityLabel: 'WebView DevTools',
    packageName: 'com.google.android.webview',
    activityName: 'org.chromium.android_webview.devui.MainActivity',
    totalActivities: 12,
    exported: true,
  },
  {
    appLabel: 'Setelan',
    activityLabel: 'Opsi developer',
    packageName: 'com.android.settings',
    activityName: 'com.android.settings.Settings$DevelopmentSettingsDashboardActivity',
    totalActivities: 142,
    exported: true,
  },
  {
    appLabel: 'Chrome',
    activityLabel: 'Tab Utama',
    packageName: 'com.android.chrome',
    activityName: 'org.chromium.chrome.browser.ChromeTabbedActivity',
    totalActivities: 34,
    exported: true,
  },
  {
    appLabel: 'WhatsApp',
    activityLabel: 'Beranda Chat',
    packageName: 'com.whatsapp',
    activityName: 'com.whatsapp.HomeActivity',
    totalActivities: 48,
    exported: true,
  },
  {
    appLabel: 'Gmail',
    activityLabel: 'Kotak Masuk',
    packageName: 'com.google.android.gm',
    activityName: 'com.google.android.gm.ConversationListActivityGmail',
    totalActivities: 22,
    exported: true,
  },
];

export interface MockWidget {
  title: string;
  size: string;
  source: string;
}

export const MOCK_WIDGETS: MockWidget[] = [
  { title: 'Jam Analog & Digital', size: '4 × 2 dp', source: 'com.google.android.deskclock' },
  { title: 'Agenda Hari Ini', size: '4 × 3 dp', source: 'com.google.android.calendar' },
  { title: 'Catatan Cepat', size: '3 × 2 dp', source: 'com.google.android.keep' },
  { title: 'Pemutar Musik', size: '4 × 1 dp', source: 'com.google.android.apps.youtube.music' },
  { title: 'Search Bar Harpa', size: '5 × 1 dp', source: 'com.harissabtulibur.harpalauncher' },
];
