import { useEffect, useState } from 'react';
import JSZip from 'jszip';
import {
  ArrowUpRight,
  Download,
  FileCode2,
  Moon,
  Sun,
} from 'lucide-react';
import { ANDROID_PROJECT_FILES } from './generated/projectBundle';
import {
  DEFAULT_LAUNCHER_CONFIG,
  SYSTEM_SETTING_MAP,
  type LauncherConfig,
} from './data/launcherData';
import { NovaPhonePreview } from './components/NovaPhonePreview';
import { SourceExplorer } from './components/SourceExplorer';
import { SystemMapView } from './components/SystemMapView';
import { SetupGuideView } from './components/SetupGuideView';

type ActiveTab = 'preview' | 'source' | 'system-map' | 'guide';

const KEY_FILES = [
  {
    name: 'MainActivity.kt',
    path: 'app/src/main/java/com/harissabtulibur/harpalauncher/MainActivity.kt',
    desc: 'Home Screen, ViewPager2 desktop, Dock, App Drawer, Unified Search, dan gestur.',
  },
  {
    name: 'SystemSettingMap.kt',
    path: 'app/src/main/java/com/harissabtulibur/harpalauncher/data/system/SystemSettingMap.kt',
    desc: '48 pemetaan keyword langsung ke Intent halaman Setelan Android.',
  },
  {
    name: 'FileIndexer.kt',
    path: 'app/src/main/java/com/harissabtulibur/harpalauncher/data/indexer/FileIndexer.kt',
    desc: 'MediaStore + Coroutines + ContentObserver ke Room Database tanpa Android/data.',
  },
  {
    name: 'LauncherSettingsActivity.kt',
    path: 'app/src/main/java/com/harissabtulibur/harpalauncher/ui/settings/LauncherSettingsActivity.kt',
    desc: 'Pengaturan Harpa Launcher, Custom Kata → Ikon, cek izin, Cek Update wajib export, dan backup JSON.',
  },
  {
    name: 'SettingsExportImportManager.kt',
    path: 'app/src/main/java/com/harissabtulibur/harpalauncher/data/settings/SettingsExportImportManager.kt',
    desc: 'Backup harpa-launcher-backup.json schema v2 lengkap (layout, jam, dock, keyword) + kompatibel v1.',
  },
  {
    name: 'build-apk.yml',
    path: '.github/workflows/build-apk.yml',
    desc: 'Workflow GitHub Actions JDK 17 + Gradle untuk auto build dan upload APK.',
  },
];

export default function App() {
  const [activeTab, setActiveTab] = useState<ActiveTab>('preview');
  const [selectedSourcePath, setSelectedSourcePath] = useState<string | undefined>(undefined);
  const [config, setConfig] = useState<LauncherConfig>(() => {
    try {
      const saved =
        localStorage.getItem('harpa_launcher_preview_config') ||
        localStorage.getItem('haris_launcher_preview_config');
      if (!saved) return DEFAULT_LAUNCHER_CONFIG;
      const parsed = JSON.parse(saved);
      if (parsed.searchBarStyle === 'nova') parsed.searchBarStyle = 'pill';
      return { ...DEFAULT_LAUNCHER_CONFIG, ...parsed };
    } catch {
      return DEFAULT_LAUNCHER_CONFIG;
    }
  });
  const [darkMode, setDarkMode] = useState(false);
  const [downloading, setDownloading] = useState(false);

  useEffect(() => {
    localStorage.setItem('harpa_launcher_preview_config', JSON.stringify(config));
  }, [config]);

  useEffect(() => {
    document.documentElement.classList.toggle('dark', darkMode);
  }, [darkMode]);

  const handleDownloadZip = async () => {
    if (downloading) return;
    setDownloading(true);
    try {
      const zip = new JSZip();
      const rootFolder = zip.folder('harpa-launcher');
      for (const file of ANDROID_PROJECT_FILES) {
        rootFolder?.file(file.path, file.content, file.isBinary ? { base64: true } : undefined);
      }
      const blob = await zip.generateAsync({ type: 'blob' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'harpa-launcher-android.zip';
      a.click();
      URL.revokeObjectURL(url);
    } finally {
      setDownloading(false);
    }
  };

  const openFileInExplorer = (path: string) => {
    setSelectedSourcePath(path);
    setActiveTab('source');
  };

  const kotlinCount = ANDROID_PROJECT_FILES.filter((f) => f.path.endsWith('.kt')).length;
  const xmlCount = ANDROID_PROJECT_FILES.filter((f) => f.path.endsWith('.xml')).length;

  return (
    <div className="min-h-screen flex flex-col bg-[#F6F7F9] dark:bg-[#0B0F17] text-[#111827] dark:text-[#F1F5F9]">
      {/* Strict 3-Zone Top Bar */}
      <header className="sticky top-0 z-30 bg-white/90 dark:bg-[#0B0F17]/90 backdrop-blur-md border-b border-[#E5E7EB] dark:border-[#1E293B]">
        <div className="max-w-7xl mx-auto px-6 h-16 flex items-center justify-between gap-8">
          {/* Zone 1: Brand wordmark only */}
          <button
            onClick={() => setActiveTab('preview')}
            className="text-lg font-extrabold tracking-tight text-[#111827] dark:text-white whitespace-nowrap shrink-0"
          >
            Harpa Launcher
          </button>

          {/* Zone 2: Clean single-line text nav links */}
          <nav className="hidden md:flex items-center gap-6 text-sm font-medium text-[#64748B] dark:text-[#94A3B8]">
            {(
              [
                ['preview', 'Preview'],
                ['source', 'Source Code'],
                ['system-map', 'System Map'],
                ['guide', 'Setup Guide'],
              ] as const
            ).map(([id, label]) => (
              <button
                key={id}
                onClick={() => setActiveTab(id)}
                className={`py-1 border-b-2 transition-colors whitespace-nowrap shrink-0 ${
                  activeTab === id
                    ? 'text-[#111827] dark:text-white border-[#2563EB]'
                    : 'border-transparent hover:text-[#111827] dark:hover:text-white'
                }`}
              >
                {label}
              </button>
            ))}
          </nav>

          {/* Zone 3: Primary action */}
          <button
            onClick={handleDownloadZip}
            disabled={downloading}
            className="inline-flex items-center gap-2 px-4 py-2 text-xs font-semibold text-white bg-[#2563EB] hover:bg-[#1D4ED8] disabled:opacity-60 rounded-lg transition-colors whitespace-nowrap shrink-0"
          >
            <Download className="w-3.5 h-3.5" />
            {downloading ? 'Menyiapkan ZIP...' : 'Download Project ZIP'}
          </button>
        </div>
      </header>

      {/* Mobile Nav Strip */}
      <div className="md:hidden border-b border-[#E5E7EB] dark:border-[#1E293B] bg-white dark:bg-[#111827] px-4 py-2 flex items-center gap-2 overflow-x-auto no-scrollbar">
        {(
          [
            ['preview', 'Preview'],
            ['source', 'Source Code'],
            ['system-map', 'System Map'],
            ['guide', 'Setup Guide'],
          ] as const
        ).map(([id, label]) => (
          <button
            key={id}
            onClick={() => setActiveTab(id)}
            className={`px-3 py-1.5 text-xs font-medium rounded-md whitespace-nowrap shrink-0 ${
              activeTab === id
                ? 'bg-[#2563EB] text-white'
                : 'text-[#64748B] dark:text-[#94A3B8]'
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {/* Main Content */}
      <main className="flex-1 max-w-7xl w-full mx-auto px-6 py-8 lg:py-10">
        {activeTab === 'preview' && (
          <div className="space-y-10">
            <div className="grid grid-cols-1 lg:grid-cols-[380px_1fr] gap-10 items-start">
              {/* Left: Interactive Harpa Launcher Preview */}
              <NovaPhonePreview
                config={config}
                onChangeConfig={setConfig}
                onResetConfig={() => setConfig(DEFAULT_LAUNCHER_CONFIG)}
              />

              {/* Right: Project Overview & Key Files */}
              <div className="space-y-8">
                <div className="space-y-4">
                  <div className="flex items-center justify-between gap-4">
                    <p className="text-xs text-[#64748B] tabular-nums">
                      Kotlin · XML · minSdk 28 · targetSdk 34 · v1.0.3 (4)
                    </p>
                    <button
                      onClick={() => setDarkMode((d) => !d)}
                      className="inline-flex items-center gap-1.5 px-2.5 py-1.5 text-xs font-medium rounded-lg border border-[#E5E7EB] dark:border-[#1E293B] bg-white dark:bg-[#111827] text-[#475569] dark:text-[#CBD5E1] hover:text-[#111827] dark:hover:text-white transition-colors whitespace-nowrap"
                    >
                      {darkMode ? <Sun className="w-3.5 h-3.5" /> : <Moon className="w-3.5 h-3.5" />}
                      {darkMode ? 'Light' : 'Dark'}
                    </button>
                  </div>

                  <h1 className="text-3xl lg:text-4xl font-extrabold tracking-tight text-balance text-[#111827] dark:text-white">
                    Android Launcher ringan &amp; cepat, siap build &amp; push ke GitHub.
                  </h1>

                  <p className="text-[15px] leading-relaxed text-[#475569] dark:text-[#94A3B8] max-w-2xl">
                    Seluruh source code asli Android Studio (Room Database, DataStore Preferences,
                    Coroutines, ViewBinding, Notification Badge hijau, Clock &amp; Dock Draggable,
                    Custom Keyword → Ikon, Auto-Index, dan GitHub Actions CI) telah disiapkan lengkap
                    tanpa TODO maupun placeholder.
                  </p>
                </div>

                {/* Spec Strip */}
                <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 py-5 border-y border-[#E5E7EB] dark:border-[#1E293B]">
                  <div>
                    <div className="text-2xl font-bold tabular-nums text-[#111827] dark:text-white">
                      {ANDROID_PROJECT_FILES.length}
                    </div>
                    <div className="text-xs text-[#64748B] mt-0.5">Total File Project</div>
                  </div>
                  <div>
                    <div className="text-2xl font-bold tabular-nums text-[#111827] dark:text-white">
                      {kotlinCount} / {xmlCount}
                    </div>
                    <div className="text-xs text-[#64748B] mt-0.5">Kotlin / XML Files</div>
                  </div>
                  <div>
                    <div className="text-2xl font-bold tabular-nums text-[#111827] dark:text-white">
                      {SYSTEM_SETTING_MAP.length}
                    </div>
                    <div className="text-xs text-[#64748B] mt-0.5">System Setting Intents</div>
                  </div>
                  <div>
                    <div className="text-2xl font-bold tabular-nums text-[#111827] dark:text-white">
                      10
                    </div>
                    <div className="text-xs text-[#64748B] mt-0.5">Quick Actions</div>
                  </div>
                </div>

                {/* Key Source Files */}
                <div>
                  <div className="flex items-center justify-between mb-3">
                    <h2 className="text-sm font-bold text-[#111827] dark:text-white">
                      File Utama dalam Project
                    </h2>
                    <button
                      onClick={() => setActiveTab('source')}
                      className="text-xs font-medium text-[#2563EB] hover:underline whitespace-nowrap"
                    >
                      Lihat semua {ANDROID_PROJECT_FILES.length} file
                    </button>
                  </div>

                  <div className="divide-y divide-[#E5E7EB] dark:divide-[#1E293B] bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] rounded-xl overflow-hidden">
                    {KEY_FILES.map((file) => (
                      <button
                        key={file.path}
                        onClick={() => openFileInExplorer(file.path)}
                        className="w-full px-4 py-3.5 flex items-start justify-between gap-4 text-left hover:bg-[#F6F7F9] dark:hover:bg-[#1E293B]/50 transition-colors"
                      >
                        <div className="flex items-start gap-3 min-w-0">
                          <FileCode2 className="w-4 h-4 text-[#2563EB] shrink-0 mt-0.5" />
                          <div className="min-w-0">
                            <div className="text-sm font-semibold font-mono text-[#111827] dark:text-[#F1F5F9] truncate">
                              {file.name}
                            </div>
                            <div className="text-xs text-[#64748B] mt-0.5">
                              {file.desc}
                            </div>
                          </div>
                        </div>
                        <ArrowUpRight className="w-4 h-4 text-[#94A3B8] shrink-0 mt-1" />
                      </button>
                    ))}
                  </div>
                </div>

                {/* Quick feature guide */}
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs text-[#475569] dark:text-[#94A3B8]">
                  <div className="p-4 rounded-xl bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B]">
                    <div className="font-semibold text-[#111827] dark:text-white mb-1">
                      Coba Unified Search di Preview
                    </div>
                    Ketuk bilah pencarian di atas layar ponsel lalu ketik <span className="font-mono text-[#2563EB]">wifi</span>,{' '}
                    <span className="font-mono text-[#2563EB]">senter</span>, <span className="font-mono text-[#2563EB]">pdf</span>, atau
                    kata kunci acak untuk melihat fallback <em>Cari di Google</em>.
                  </div>
                  <div className="p-4 rounded-xl bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B]">
                    <div className="font-semibold text-[#111827] dark:text-white mb-1">
                      Export &amp; Import Settings Asli
                    </div>
                    Buka tab <strong>Settings</strong> di dalam ponsel untuk mengatur grid, posisi
                    My Apps, kata → ikon kustom, badge hijau, atau mengunduh{' '}
                    <span className="font-mono text-[#2563EB]">harpa-launcher-backup.json</span> langsung.
                  </div>
                </div>
              </div>
            </div>
          </div>
        )}

        {activeTab === 'source' && (
          <SourceExplorer
            initialPath={selectedSourcePath}
            onDownloadZip={handleDownloadZip}
          />
        )}

        {activeTab === 'system-map' && <SystemMapView />}

        {activeTab === 'guide' && <SetupGuideView onDownloadZip={handleDownloadZip} />}
      </main>

      {/* Quiet Footer */}
      <footer className="border-t border-[#E5E7EB] dark:border-[#1E293B] py-5">
        <div className="max-w-7xl mx-auto px-6 flex flex-col sm:flex-row items-center justify-between gap-2 text-xs text-[#64748B]">
          <span>Harpa Launcher · v1.0.3 (4) · © 2026 harissabtulibur</span>
          <a
            href="https://github.com/harissabtulibur/Harpa-Launcher"
            target="_blank"
            rel="noreferrer"
            className="hover:text-[#111827] dark:hover:text-white transition-colors"
          >
            github.com/harissabtulibur/Harpa-Launcher
          </a>
        </div>
      </footer>
    </div>
  );
}
