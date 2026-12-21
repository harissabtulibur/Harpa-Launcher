import { Check, Copy, ExternalLink, Download } from 'lucide-react';
import { useState } from 'react';

interface SetupGuideViewProps {
  onDownloadZip: () => void;
}

const COMMANDS = [
  {
    id: 'clone',
    title: '1. Push Project ke GitHub',
    code: `git init
git add .
git commit -m "Release: Harpa Launcher v1.0.3"
git branch -M main
git remote add origin https://github.com/harissabtulibur/Harpa-Launcher.git
git push -u origin main`,
  },
  {
    id: 'build',
    title: '2. Build Release APK Manual (Lokal)',
    code: `cd harpa-launcher
chmod +x gradlew
./gradlew assembleRelease
# Lokasi APK hasil build:
# harpa-launcher/app/build/outputs/apk/release/harpalauncher.apk`,
  },
  {
    id: 'json',
    title: '3. Contoh Format Backup JSON (v3)',
    code: `{
  "version": 3,
  "desktopGrid": "5x5",
  "homeClockDraggable": true,
  "dockDraggable": true,
  "ultraMinimalMode": false,
  "autoOrganizeFolders": true,
  "appCategoryOverrides": { "com.whatsapp": "Sosial" },
  "quickNotes": [
    { "id": "note_1", "title": "Catatan.txt", "content": "Isi catatan lokal" }
  ],
  "customSearchKeywords": [
    { "keyword": "chatgpt", "packageName": "com.openai.chatgpt", "urlTemplate": "" }
  ]
}`,
  },
];

export function SetupGuideView({ onDownloadZip }: SetupGuideViewProps) {
  const [copiedId, setCopiedId] = useState<string | null>(null);

  const copy = async (id: string, text: string) => {
    try {
      await navigator.clipboard.writeText(text);
      setCopiedId(id);
      setTimeout(() => setCopiedId(null), 1600);
    } catch {
      // ignore
    }
  };

  return (
    <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
      <div className="lg:col-span-2 space-y-6">
        <div className="bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] rounded-xl p-6">
          <h2 className="text-xl font-bold text-[#111827] dark:text-[#F1F5F9]">
            Panduan Build, GitHub Actions &amp; Default Launcher
          </h2>
          <p className="text-sm text-[#64748B] mt-2 leading-relaxed">
            Seluruh source code Kotlin, XML, Room Database, DataStore, manifest, dan workflow
            GitHub Actions sudah disusun rapi sesuai struktur standar Android Studio
            (minSdk 28, targetSdk 34).
          </p>

          <div className="mt-6 space-y-5">
            {COMMANDS.map((cmd) => (
              <div key={cmd.id}>
                <div className="flex items-center justify-between mb-2">
                  <h3 className="text-sm font-semibold text-[#111827] dark:text-[#F1F5F9]">
                    {cmd.title}
                  </h3>
                  <button
                    onClick={() => copy(cmd.id, cmd.code)}
                    className="inline-flex items-center gap-1.5 text-xs font-medium text-[#2563EB] hover:underline"
                  >
                    {copiedId === cmd.id ? (
                      <Check className="w-3.5 h-3.5" />
                    ) : (
                      <Copy className="w-3.5 h-3.5" />
                    )}
                    {copiedId === cmd.id ? 'Disalin' : 'Salin'}
                  </button>
                </div>
                <pre className="p-4 rounded-lg bg-[#0B0F17] text-[#E2E8F0] text-xs font-mono leading-relaxed overflow-x-auto thin-scroll">
                  <code>{cmd.code}</code>
                </pre>
              </div>
            ))}
          </div>
        </div>

        <div className="bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] rounded-xl p-6">
          <h3 className="text-base font-bold text-[#111827] dark:text-[#F1F5F9]">
            Cara Jadikan Default Launcher
          </h3>
          <ol className="mt-3 space-y-2.5 text-sm text-[#475569] dark:text-[#CBD5E1] list-decimal list-inside leading-relaxed">
            <li>Install <span className="font-mono text-xs">harpalauncher.apk</span> pada perangkat Android 9.0 (API 28) ke atas.</li>
            <li>Buka <strong>Harpa Launcher</strong> dan izinkan akses media/kontak (auto-index berjalan otomatis).</li>
            <li>Buka <strong>Settings → Permissions → Set Default Launcher</strong> lalu tekan <strong>Buka Setelan</strong>.</li>
            <li>Pilih <strong>Harpa Launcher</strong> sebagai aplikasi beranda default.</li>
          </ol>
        </div>

        <div className="bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] rounded-xl p-6">
          <h3 className="text-base font-bold text-[#111827] dark:text-[#F1F5F9]">
            Panduan Lengkap Fitur &amp; Gesture
          </h3>
          <ul className="mt-3 space-y-2 text-sm text-[#475569] dark:text-[#CBD5E1] list-disc list-inside leading-relaxed">
            <li><strong>Radial HUD (area kosong Home saja)</strong>: tahan area kosong di Home Screen (tidak aktif di atas jam/tanggal, dock, atau ikon). Mengarahkan jari keluar area HUD menjaga HUD tetap aktif; ketuk area luar untuk menutup HUD.</li>
            <li><strong>Slider Kecerahan, Volume &amp; Toggle Cepat</strong>: menggeser slider tidak menutup HUD. Di bawah Volume tersedia toggle <strong>WiFi, Bluetooth, &amp; Lokasi</strong> dengan pengecekan izin <strong>Device Admin</strong> (muncul popup <em>Izinkan Sekarang</em> bila belum diizinkan).</li>
            <li><strong>Jam &amp; Tanggal (padding/margin)</strong>: ketuk untuk buka Jam Android; tahan di area padding maupun margin jam &amp; tanggal <strong>tidak membuka HUD</strong>, melainkan mengaktifkan geser (move) &amp; resize seperti widget.</li>
            <li><strong>Mode Teks Ultra-Minimalis (Hemat RAM)</strong>: App Drawer menjadi daftar teks murni tanpa ikon sama sekali, sedangkan Home, Folder, Dock, My Apps, &amp; Search berubah menjadi rounded square berhuruf awal sesuai warna aksen. Animasi perbesar huruf di rel A–Z kanan <strong>hanya aktif di Mode Teks</strong>.</li>
            <li><strong>Pencarian Cepat</strong>: ketuk aplikasi langsung buka normal; tahan aplikasi (Search/Drawer/Home/Dock) untuk membuka Radial HUD aksi aplikasi. Ketik domain seperti <span className="font-mono text-xs">example.com</span> untuk langsung membuka Chrome.</li>
            <li><strong>Simple Read-Only File Viewer</strong>: mendukung PDF, DOC/DOCX, PPT/PPTX, XLS/XLSX/CSV, gambar (murni di RAM tanpa cache), &amp; teks lengkap dengan <strong>Zoom In/Out/Reset</strong>, pinch-zoom, klik nama file untuk lokasi folder, &amp; App Lain (termasuk <strong>Mi File Manager</strong> <span className="font-mono text-xs">com.mi.android.globalFileexplorer</span>).</li>
            <li><strong>Quick Notes (Notesly)</strong>: buka dari Radial HUD → <strong>Notes</strong>. Beranda grid judul + 3–5 kata isi, editor bernomor baris, database lokal Room &amp; ikut backup JSON v3.</li>
            <li><strong>Stabilitas, RAM &amp; Loading Lingkaran</strong>: <strong>Minimal RAM 3 GB · Rekomendasi 4 GB</strong>. Operasi &gt;200ms (backup/restore, file picker, perpindahan Mode Teks) menampilkan popup loading lingkaran. Indeks file berjalan via <strong>WorkManager</strong>, cache ikon dengan <strong>LruCache</strong>, dan state Home/Dock di <strong>ViewModel</strong>.</li>
          </ul>
        </div>
      </div>

      <div className="space-y-6">
        <div className="bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] rounded-xl p-6">
          <h3 className="text-base font-bold text-[#111827] dark:text-[#F1F5F9]">
            Auto Build APK via GitHub Actions
          </h3>
          <p className="text-sm text-[#64748B] mt-2 leading-relaxed">
            File <span className="font-mono text-xs">.github/workflows/build-apk.yml</span> tersedia
            baik di root repository maupun di dalam ZIP project, dan otomatis berjalan setiap ada
            push atau pull request ke branch <span className="font-mono text-xs">main</span> /{' '}
            <span className="font-mono text-xs">master</span>. Workflow memasang JDK 17, Android SDK,
            dan Gradle 8.7 untuk membangun serta mengunggah artifact{' '}
            <span className="font-mono text-xs">harpalauncher-apk</span> (berisi{' '}
            <span className="font-mono text-xs">harpalauncher.apk</span> release &amp; otomatis membuat
            GitHub Release saat push tag <span className="font-mono text-xs">v*</span>). Saat
            menekan <strong>Cek Update</strong> di aplikasi, export backup wajib dilakukan dulu.
          </p>
          <div className="mt-4 flex flex-col gap-2.5">
            <button
              onClick={onDownloadZip}
              className="w-full inline-flex items-center justify-center gap-2 px-4 py-2.5 text-sm font-medium rounded-lg bg-[#2563EB] text-white hover:bg-[#1D4ED8] transition-colors"
            >
              <Download className="w-4 h-4" />
              Unduh Project ZIP
            </button>
            <a
              href="https://github.com/harissabtulibur/Harpa-Launcher/actions"
              target="_blank"
              rel="noreferrer"
              className="w-full inline-flex items-center justify-center gap-2 px-4 py-2.5 text-sm font-medium rounded-lg border border-[#E5E7EB] dark:border-[#1E293B] text-[#111827] dark:text-[#F1F5F9] hover:bg-[#F6F7F9] dark:hover:bg-[#1E293B] transition-colors"
            >
              <ExternalLink className="w-4 h-4" />
              Buka GitHub Actions
            </a>
          </div>
        </div>

        <div className="bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] rounded-xl p-6 text-sm space-y-2">
          <h3 className="text-base font-bold text-[#111827] dark:text-[#F1F5F9] mb-3">
            Tentang Aplikasi
          </h3>
          <div className="text-[#475569] dark:text-[#CBD5E1]"><strong>Nama Aplikasi:</strong> Harpa Launcher</div>
          <div className="text-[#475569] dark:text-[#CBD5E1]"><strong>Versi:</strong> 1.0.3 (4)</div>
          <div className="text-[#475569] dark:text-[#CBD5E1]"><strong>Author:</strong> harissabtulibur</div>
          <div className="text-[#64748B] text-xs leading-relaxed pt-1">
            Launcher Android ringan dan cepat dengan integrasi File Search, System Setting
            Activity, Activity Launcher, Notification Badge hijau, dan backup JSON lengkap.
          </div>
          <div className="text-[#64748B] text-xs pt-2">© 2026 harissabtulibur</div>
        </div>
      </div>
    </div>
  );
}
