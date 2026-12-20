import React, { useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  ArrowRight,
  Bell,
  Bluetooth,
  Calculator,
  Calendar,
  Camera,
  ChevronRight,
  ChevronUp,
  Clock,
  Code2,
  FileArchive,
  FileAudio,
  FileImage,
  FileSpreadsheet,
  FileText,
  FileVideo,
  Flashlight,
  Folder,
  Globe,
  Grid,
  Image as ImageIcon,
  Layers,
  Lock,
  Mail,
  MapPin,
  MessageCircle,
  MessageSquare,
  Mic,
  MoreVertical,
  Music,
  Phone,
  Radio,
  Search,
  Settings,
  ShoppingBag,
  SlidersHorizontal,
  Smartphone,
  StickyNote,
  Terminal,
  Users,
  Wifi,
  X,
} from 'lucide-react';
import {
  INITIAL_APPS,
  INITIAL_INDEXED_FILES,
  MOCK_WIDGETS,
  NOVA_ACTIONS,
  SEARCH_FILTERS,
  SYSTEM_SETTING_MAP,
  WALLPAPERS,
  type LauncherConfig,
  type MockApp,
  type MockIndexedFile,
  type SearchFilter,
} from '../data/launcherData';

interface NovaPhonePreviewProps {
  config: LauncherConfig;
  onChangeConfig: (next: LauncherConfig) => void;
  onResetConfig: () => void;
}

type ScreenMode = 'home' | 'drawer' | 'search' | 'settings' | 'about';

function renderAppIcon(iconKey: string) {
  const cls = 'w-5 h-5 text-white';
  switch (iconKey) {
    case 'phone': return <Phone className={cls} />;
    case 'message': return <MessageSquare className={cls} />;
    case 'globe': return <Globe className={cls} />;
    case 'camera': return <Camera className={cls} />;
    case 'image': return <ImageIcon className={cls} />;
    case 'folder': return <Folder className={cls} />;
    case 'music': return <Music className={cls} />;
    case 'calendar': return <Calendar className={cls} />;
    case 'clock': return <Clock className={cls} />;
    case 'calculator': return <Calculator className={cls} />;
    case 'note': return <StickyNote className={cls} />;
    case 'map': return <MapPin className={cls} />;
    case 'users': return <Users className={cls} />;
    case 'mail': return <Mail className={cls} />;
    case 'chat': return <MessageCircle className={cls} />;
    case 'code': return <Code2 className={cls} />;
    case 'terminal': return <Terminal className={cls} />;
    case 'settings': return <Settings className={cls} />;
    case 'bag': return <ShoppingBag className={cls} />;
    default: return <Radio className={cls} />;
  }
}

function renderActionIcon(id: string) {
  const cls = 'w-4 h-4 text-[#2563EB]';
  switch (id) {
    case 'app_drawer': return <Grid className={cls} />;
    case 'lock_screen': return <Lock className={cls} />;
    case 'expand_notifications': return <Bell className={cls} />;
    case 'expand_quick_settings': return <SlidersHorizontal className={cls} />;
    case 'recent_apps': return <Layers className={cls} />;
    case 'screenshot': return <Smartphone className={cls} />;
    case 'toggle_wifi': return <Wifi className={cls} />;
    case 'toggle_bluetooth': return <Bluetooth className={cls} />;
    case 'toggle_flashlight': return <Flashlight className={cls} />;
    case 'open_camera': return <Camera className={cls} />;
    default: return <Settings className={cls} />;
  }
}

function renderFileIcon(file: MockIndexedFile) {
  switch (file.category) {
    case 'IMAGE': return <FileImage className="w-4 h-4 text-[#0284C7]" />;
    case 'VIDEO': return <FileVideo className="w-4 h-4 text-[#7C3AED]" />;
    case 'AUDIO': return <FileAudio className="w-4 h-4 text-[#DC2626]" />;
    case 'APK': return <Smartphone className="w-4 h-4 text-[#16A34A]" />;
    case 'ARCHIVE': return <FileArchive className="w-4 h-4 text-[#D97706]" />;
    default:
      if (file.extension === 'xlsx') return <FileSpreadsheet className="w-4 h-4 text-[#15803D]" />;
      return <FileText className="w-4 h-4 text-[#2563EB]" />;
  }
}

export function NovaPhonePreview({
  config,
  onChangeConfig,
  onResetConfig,
}: NovaPhonePreviewProps) {
  const [screen, setScreen] = useState<ScreenMode>('home');
  const [drawerTab, setDrawerTab] = useState<'APPS' | 'WIDGETS' | 'SEARCH'>('APPS');
  const [desktopPage, setDesktopPage] = useState(0);
  const [searchQuery, setSearchQuery] = useState('');
  const [drawerQuery, setDrawerQuery] = useState('');
  const [activeFilter, setActiveFilter] = useState<SearchFilter>('Semua');
  const [files, setFiles] = useState<MockIndexedFile[]>(INITIAL_INDEXED_FILES);
  const [homeOrder, setHomeOrder] = useState<string[]>(INITIAL_APPS.slice(0, 12).map((a) => a.packageName));

  // Simulated device overlays
  const [toast, setToast] = useState<string | null>(null);
  const [flashlightOn, setFlashlightOn] = useState(false);
  const [wifiOn, setWifiOn] = useState(true);
  const [btOn, setBtOn] = useState(false);
  const [lockedOverlay, setLockedOverlay] = useState(false);
  const [screenshotFlash, setScreenshotFlash] = useState(false);

  // Bottom sheets & dialogs
  const [showHomeMenu, setShowHomeMenu] = useState(false);
  const [selectedAppMenu, setSelectedAppMenu] = useState<MockApp | null>(null);
  const [appInfoModal, setAppInfoModal] = useState<MockApp | null>(null);
  const [fileMenu, setFileMenu] = useState<MockIndexedFile | null>(null);
  const [permDialog, setPermDialog] = useState<{ title: string; desc: string } | null>(null);
  const [showWallpaperPicker, setShowWallpaperPicker] = useState(false);

  const [permissions, setPermissions] = useState<Record<string, boolean>>({
    default_home: true,
    all_files: true,
    overlay: false,
    device_admin: false,
    notification_access: true,
  });

  const fileInputRef = useRef<HTMLInputElement>(null);

  const notify = (msg: string) => {
    setToast(msg);
    setTimeout(() => setToast((cur) => (cur === msg ? null : cur)), 2200);
  };

  const currentWallpaper =
    WALLPAPERS.find((w) => w.id === config.wallpaperId) || WALLPAPERS[0];

  const desktopCols = Number(config.desktopGrid.split('x')[0]) || 5;
  const desktopRows = Number(config.desktopGrid.split('x')[1]) || 5;

  const visibleApps = useMemo(
    () => INITIAL_APPS.filter((a) => !config.hiddenApps.includes(a.packageName)),
    [config.hiddenApps]
  );

  const homeApps = useMemo(() => {
    const list = homeOrder
      .map((pkg) => visibleApps.find((a) => a.packageName === pkg))
      .filter((a): a is MockApp => Boolean(a));
    return list;
  }, [homeOrder, visibleApps]);

  const pageSize = Math.min(desktopCols * 3, 15);
  const pageCount = Math.max(1, Math.ceil(homeApps.length / Math.max(8, pageSize)));
  const safePage = Math.min(desktopPage, pageCount - 1);
  const currentPageApps = homeApps.slice(safePage * Math.max(8, pageSize), (safePage + 1) * Math.max(8, pageSize));

  const dockApps = visibleApps.slice(0, config.dockIcons);

  const iconRadiusClass =
    config.iconTheme === 'squircle'
      ? 'rounded-[18px]'
      : config.iconTheme === 'system'
      ? 'rounded-full'
      : 'rounded-xl';

  const scaledPx = Math.round(44 * (config.iconSize / 100));

  const runNovaAction = (id: string) => {
    setScreen('home');
    switch (id) {
      case 'app_drawer':
        setScreen('drawer');
        break;
      case 'lock_screen':
        setLockedOverlay(true);
        break;
      case 'expand_notifications':
        notify('Panel notifikasi diperluas');
        break;
      case 'expand_quick_settings':
        notify(`Quick Settings: WiFi ${wifiOn ? 'ON' : 'OFF'} · BT ${btOn ? 'ON' : 'OFF'}`);
        break;
      case 'recent_apps':
        notify('Menampilkan Recent Apps (Overview)');
        break;
      case 'screenshot':
        setScreenshotFlash(true);
        setTimeout(() => setScreenshotFlash(false), 260);
        notify('Screenshot disimpan ke Pictures/Screenshots');
        break;
      case 'toggle_wifi':
        setWifiOn((v) => {
          notify(`Wi-Fi ${!v ? 'diaktifkan' : 'dimatikan'}`);
          return !v;
        });
        break;
      case 'toggle_bluetooth':
        setBtOn((v) => {
          notify(`Bluetooth ${!v ? 'diaktifkan' : 'dimatikan'}`);
          return !v;
        });
        break;
      case 'toggle_flashlight':
        setFlashlightOn((v) => {
          notify(`Senter ${!v ? 'menyala' : 'dimatikan'}`);
          return !v;
        });
        break;
      case 'open_camera':
        notify('Membuka Kamera...');
        break;
    }
  };

  // Unified search computation
  const searchResults = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    const all = activeFilter === 'Semua';
    const wantApps = all || activeFilter === 'Apps';
    const wantSettings = all || activeFilter === 'Settings';
    const wantFiles =
      config.fileSearchEnabled &&
      (all || ['Files', 'Images', 'Video', 'Docs', 'Audio'].includes(activeFilter));

    const actions =
      all && q
        ? NOVA_ACTIONS.filter(
            (a) =>
              a.title.toLowerCase().includes(q) ||
              a.keywords.some((k) => k.includes(q))
          )
        : [];

    const apps = wantApps
      ? INITIAL_APPS.filter((a) =>
          !q
            ? true
            : a.label.toLowerCase().includes(q) || a.packageName.toLowerCase().includes(q)
        ).slice(0, q ? 12 : 6)
      : [];

    const settings = wantSettings
      ? SYSTEM_SETTING_MAP.filter((s) =>
          !q
            ? true
            : s.title.toLowerCase().includes(q) ||
              s.subtitle.toLowerCase().includes(q) ||
              s.keywords.some((k) => k.includes(q))
        ).slice(0, q ? 12 : 4)
      : [];

    const matchedFiles = wantFiles
      ? files.filter((f) => {
          if (activeFilter === 'Images' && f.category !== 'IMAGE') return false;
          if (activeFilter === 'Video' && f.category !== 'VIDEO') return false;
          if (activeFilter === 'Docs' && f.category !== 'DOCUMENT') return false;
          if (activeFilter === 'Audio' && f.category !== 'AUDIO') return false;
          if (!q) return true;
          return (
            f.name.toLowerCase().includes(q) ||
            f.folder.toLowerCase().includes(q) ||
            f.extension.toLowerCase().includes(q)
          );
        })
      : [];

    const hasAny =
      actions.length > 0 || apps.length > 0 || settings.length > 0 || matchedFiles.length > 0;

    return { actions, apps, settings, files: matchedFiles, hasAny };
  }, [searchQuery, activeFilter, config.fileSearchEnabled, files]);

  const drawerAppsFiltered = useMemo(() => {
    const q = drawerQuery.trim().toLowerCase();
    if (!q) return visibleApps;
    return visibleApps.filter(
      (a) => a.label.toLowerCase().includes(q) || a.packageName.toLowerCase().includes(q)
    );
  }, [drawerQuery, visibleApps]);

  const handleExportJson = () => {
    const blob = new Blob([JSON.stringify(config, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'haris-launcher-backup.json';
    a.click();
    URL.revokeObjectURL(url);
    notify('Diekspor: haris-launcher-backup.json');
  };

  const handleImportFile = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      try {
        const parsed = JSON.parse(String(reader.result));
        if (!parsed.version) throw new Error('Field version tidak ada');
        onChangeConfig({ ...config, ...parsed });
        notify('Settings berhasil di-import');
      } catch {
        notify('Format JSON tidak valid');
      }
    };
    reader.readAsText(file);
    e.target.value = '';
  };

  const drawerBgStyle =
    config.drawerBackground === 'putih'
      ? 'bg-slate-50/95 text-slate-900'
      : config.drawerBackground === 'hitam'
      ? 'bg-[#0B0F17]/98 text-white'
      : config.drawerBackground === 'transparan'
      ? 'bg-[#0F172A]/60 backdrop-blur-sm text-white'
      : 'bg-[#111827]/82 backdrop-blur-xl text-white';

  const dockBgStyle =
    config.dockBackground === 'none'
      ? 'bg-transparent'
      : config.dockBackground === 'rect'
      ? 'bg-black/35 backdrop-blur-md rounded-md'
      : 'bg-black/35 backdrop-blur-md rounded-3xl';

  const timeString = new Date().toLocaleTimeString('id-ID', {
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  });

  return (
    <div className="flex flex-col items-center">
      {/* Compact quick controls above phone */}
      <div className="w-full max-w-[360px] mb-3 flex items-center justify-between gap-2 text-xs">
        <div className="flex items-center gap-1 p-1 rounded-lg bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B]">
          {(['home', 'drawer', 'search', 'settings'] as ScreenMode[]).map((mode) => (
            <button
              key={mode}
              onClick={() => setScreen(mode)}
              className={`px-2.5 py-1 rounded-md font-medium capitalize transition-colors whitespace-nowrap ${
                screen === mode
                  ? 'bg-[#2563EB] text-white'
                  : 'text-[#64748B] hover:text-[#111827] dark:hover:text-white'
              }`}
            >
              {mode}
            </button>
          ))}
        </div>
        <button
          onClick={() => setShowHomeMenu(true)}
          className="px-2.5 py-1.5 rounded-lg bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] text-[#475569] dark:text-[#CBD5E1] hover:text-[#111827] dark:hover:text-white whitespace-nowrap"
          title="Simulasi long-press area kosong Home"
        >
          Opsi Home
        </button>
      </div>

      {/* Smartphone Frame */}
      <div className="relative w-[348px] h-[696px] rounded-[42px] bg-[#0F172A] p-[11px] shadow-2xl shadow-slate-900/25 border border-slate-700/60 select-none">
        {/* Inner screen */}
        <div className="relative w-full h-full rounded-[32px] overflow-hidden bg-slate-900">
          {/* Wallpaper Background */}
          <img
            src={currentWallpaper.url}
            alt={currentWallpaper.label}
            referrerPolicy="no-referrer"
            className="absolute inset-0 w-full h-full object-cover transition-transform duration-300"
            style={{
              transform: config.wallpaperScrolling
                ? `scale(1.06) translateX(${(safePage - 0.5) * -6}px)`
                : 'scale(1)',
            }}
          />
          <div className="absolute inset-0 bg-gradient-to-b from-black/25 via-transparent to-black/35 pointer-events-none" />

          {/* Flashlight simulation glow */}
          {flashlightOn && (
            <div className="absolute inset-0 bg-white/35 pointer-events-none z-40 transition-opacity" />
          )}

          {/* Screenshot flash */}
          {screenshotFlash && (
            <div className="absolute inset-0 bg-white z-50 pointer-events-none" />
          )}

          {/* Camera punch hole */}
          <div className="absolute top-2.5 left-1/2 -translate-x-1/2 w-2.5 h-2.5 rounded-full bg-black/80 z-30" />

          {/* Status bar */}
          <div className="relative z-20 px-5 pt-2.5 pb-1 flex items-center justify-between text-[11px] font-medium text-white/95 drop-shadow">
            <span className="tabular-nums">{timeString}</span>
            <div className="flex items-center gap-2">
              {wifiOn && <Wifi className="w-3 h-3" />}
              {btOn && <Bluetooth className="w-3 h-3" />}
              <span className="tabular-nums">92%</span>
            </div>
          </div>

          {/* HOME SCREEN */}
          {screen === 'home' && (
            <div
              className="relative z-10 h-[calc(100%-32px)] flex flex-col justify-between pt-2 pb-3"
              onContextMenu={(e) => {
                e.preventDefault();
                setShowHomeMenu(true);
              }}
            >
              {/* Search Bar (Nova vs Pixel) */}
              <div className="px-3.5">
                <button
                  onClick={() => setScreen('search')}
                  className={`w-full h-11 px-3.5 flex items-center gap-2.5 text-left shadow-md transition-all ${
                    config.searchBarStyle === 'pixel'
                      ? 'bg-white/85 rounded-xl border border-black/10 text-slate-800'
                      : 'bg-white/92 rounded-full text-slate-700'
                  }`}
                >
                  <Search className="w-4 h-4 text-[#2563EB] shrink-0" />
                  <span className="text-[12.5px] text-slate-500 flex-1 truncate">
                    Cari apps, file, aksi, setelan...
                  </span>
                  <Mic className="w-4 h-4 text-slate-500 shrink-0" />
                  <span
                    onClick={(e) => {
                      e.stopPropagation();
                      setScreen('settings');
                    }}
                    className="p-1 rounded-full hover:bg-slate-200/70"
                    title="Pengaturan"
                  >
                    <Settings className="w-4 h-4 text-slate-600" />
                  </span>
                </button>
              </div>

              {/* Minimal Clock */}
              <div className="px-5 pt-4 pb-2">
                <div className="text-[46px] leading-none font-light text-white tracking-tight tabular-nums icon-label-shadow">
                  {timeString}
                </div>
                <div className="text-[12.5px] text-white/90 mt-1 icon-label-shadow">
                  Sabtu, 19 Desember · {config.desktopGrid}
                </div>
              </div>

              {/* Desktop App Grid */}
              <div
                className="flex-1 px-3 py-2 grid content-start gap-y-3"
                style={{
                  gridTemplateColumns: `repeat(${desktopCols}, minmax(0, 1fr))`,
                }}
              >
                {currentPageApps.map((app) => (
                  <button
                    key={app.packageName}
                    onClick={() => notify(`Membuka ${app.label}...`)}
                    onContextMenu={(e) => {
                      e.preventDefault();
                      setSelectedAppMenu(app);
                    }}
                    className="group flex flex-col items-center justify-start gap-1 focus:outline-none"
                    title="Klik untuk buka, klik kanan untuk menu"
                  >
                    <div
                      className={`${iconRadiusClass} flex items-center justify-center shadow-md group-active:scale-95 transition-transform`}
                      style={{
                        backgroundColor: app.color,
                        width: Math.min(scaledPx, 52),
                        height: Math.min(scaledPx, 52),
                      }}
                    >
                      {renderAppIcon(app.iconKey)}
                    </div>
                    {config.showLabels && (
                      <span
                        className={`text-[10.5px] leading-tight truncate max-w-full px-0.5 ${
                          currentWallpaper.isDark
                            ? 'text-white icon-label-shadow'
                            : 'text-slate-900 font-medium icon-label-light-shadow'
                        }`}
                      >
                        {app.label}
                      </span>
                    )}
                  </button>
                ))}
              </div>

              {/* Page Indicators + Drawer Chevron */}
              <div className="flex flex-col items-center gap-1 pb-1">
                <div className="flex items-center gap-1.5">
                  {Array.from({ length: pageCount }).map((_, i) => (
                    <button
                      key={i}
                      onClick={() => setDesktopPage(i)}
                      aria-label={`Halaman ${i + 1}`}
                      className={`h-1.5 rounded-full transition-all ${
                        i === safePage ? 'w-4 bg-white' : 'w-1.5 bg-white/45'
                      }`}
                    />
                  ))}
                </div>
                <button
                  onClick={() => {
                    setDrawerTab('APPS');
                    setScreen('drawer');
                  }}
                  className="p-1 text-white/85 hover:text-white transition-colors"
                  title="Buka App Drawer"
                >
                  <ChevronUp className="w-4 h-4" />
                </button>
              </div>

              {/* Transparent Scrollable Dock */}
              {config.dockEnabled && (
                <div className="px-3">
                  <div className={`px-2 py-2.5 flex items-center justify-around gap-1 overflow-x-auto no-scrollbar ${dockBgStyle}`}>
                    {dockApps.map((app) => (
                      <button
                        key={app.packageName}
                        onClick={() => notify(`Membuka ${app.label}...`)}
                        onContextMenu={(e) => {
                          e.preventDefault();
                          setSelectedAppMenu(app);
                        }}
                        className="shrink-0 flex items-center justify-center active:scale-95 transition-transform"
                        title={app.label}
                      >
                        <div
                          className={`${iconRadiusClass} flex items-center justify-center shadow`}
                          style={{
                            backgroundColor: app.color,
                            width: Math.min(42, Math.max(32, scaledPx - 4)),
                            height: Math.min(42, Math.max(32, scaledPx - 4)),
                          }}
                        >
                          {renderAppIcon(app.iconKey)}
                        </div>
                      </button>
                    ))}
                  </div>
                </div>
              )}
            </div>
          )}

          {/* APP DRAWER */}
          {screen === 'drawer' && (
            <div className={`absolute inset-0 z-20 pt-8 flex flex-col ${drawerBgStyle}`}>
              <button
                onClick={() => setScreen('home')}
                className="mx-auto w-10 h-1 rounded-full bg-current/30 mb-3"
                aria-label="Tutup App Drawer"
              />

              {config.drawerSearchBar && (
                <div className="px-3.5 mb-2">
                  <div className="flex items-center gap-2 bg-white/95 text-slate-900 rounded-full h-10 px-3.5 shadow">
                    <Search className="w-4 h-4 text-slate-500" />
                    <input
                      type="text"
                      value={drawerQuery}
                      onChange={(e) => setDrawerQuery(e.target.value)}
                      placeholder="Cari aplikasi..."
                      className="flex-1 text-xs bg-transparent focus:outline-none"
                    />
                    {drawerQuery && (
                      <button onClick={() => setDrawerQuery('')}>
                        <X className="w-3.5 h-3.5 text-slate-500" />
                      </button>
                    )}
                  </div>
                </div>
              )}

              {config.drawerTabBar && (
                <div className="px-4 flex items-center border-b border-current/15 mb-2">
                  {(['APPS', 'WIDGETS', 'SEARCH'] as const).map((tab) => (
                    <button
                      key={tab}
                      onClick={() => {
                        if (tab === 'SEARCH') {
                          setSearchQuery(drawerQuery);
                          setScreen('search');
                        } else {
                          setDrawerTab(tab);
                        }
                      }}
                      className={`flex-1 py-2 text-[11px] font-bold tracking-wide transition-opacity ${
                        drawerTab === tab
                          ? 'opacity-100 border-b-2 border-[#2563EB]'
                          : 'opacity-55 hover:opacity-80'
                      }`}
                    >
                      {tab}
                    </button>
                  ))}
                </div>
              )}

              <div className="flex-1 overflow-y-auto thin-scroll px-3 py-2">
                {drawerTab === 'APPS' ? (
                  config.drawerStyle === 'list' ? (
                    <div className="space-y-1">
                      {drawerAppsFiltered.map((app) => (
                        <div
                          key={app.packageName}
                          className="flex items-center gap-3 px-2 py-2 rounded-lg hover:bg-current/10"
                        >
                          <button
                            onClick={() => notify(`Membuka ${app.label}...`)}
                            className="flex items-center gap-3 flex-1 min-w-0 text-left"
                          >
                            <div
                              className={`w-9 h-9 ${iconRadiusClass} flex items-center justify-center shrink-0`}
                              style={{ backgroundColor: app.color }}
                            >
                              {renderAppIcon(app.iconKey)}
                            </div>
                            <div className="min-w-0">
                              <div className="text-xs font-medium truncate">{app.label}</div>
                              <div className="text-[10px] opacity-60 truncate">{app.packageName}</div>
                            </div>
                          </button>
                          <button
                            onClick={() => setAppInfoModal(app)}
                            className="p-1.5 rounded-full hover:bg-current/15"
                            title="App Info Shortcut"
                          >
                            <ArrowRight className="w-3.5 h-3.5" />
                          </button>
                        </div>
                      ))}
                    </div>
                  ) : (
                    <div
                      className={
                        config.drawerStyle === 'horizontal'
                          ? 'grid grid-flow-col auto-cols-[72px] gap-3 overflow-x-auto pb-4'
                          : 'grid gap-y-4'
                      }
                      style={
                        config.drawerStyle === 'vertical'
                          ? { gridTemplateColumns: `repeat(${config.drawerGrid}, minmax(0, 1fr))` }
                          : { gridTemplateRows: `repeat(4, auto)` }
                      }
                    >
                      {drawerAppsFiltered.map((app) => (
                        <button
                          key={app.packageName}
                          onClick={() => notify(`Membuka ${app.label}...`)}
                          onContextMenu={(e) => {
                            e.preventDefault();
                            setSelectedAppMenu(app);
                          }}
                          className="flex flex-col items-center gap-1 active:scale-95 transition-transform"
                        >
                          <div
                            className={`w-10 h-10 ${iconRadiusClass} flex items-center justify-center shadow`}
                            style={{ backgroundColor: app.color }}
                          >
                            {renderAppIcon(app.iconKey)}
                          </div>
                          {config.showLabels && (
                            <span className="text-[10px] leading-tight truncate max-w-full px-0.5">
                              {app.label}
                            </span>
                          )}
                        </button>
                      ))}
                    </div>
                  )
                ) : (
                  <div className="space-y-2">
                    {MOCK_WIDGETS.map((w) => (
                      <button
                        key={w.title}
                        onClick={() => {
                          notify(`Widget ${w.title} siap ditempatkan`);
                          setScreen('home');
                        }}
                        className="w-full p-3 rounded-xl bg-current/10 text-left flex items-center justify-between hover:bg-current/15"
                      >
                        <div>
                          <div className="text-xs font-semibold">{w.title}</div>
                          <div className="text-[10px] opacity-65 mt-0.5">
                            {w.size} · {w.source}
                          </div>
                        </div>
                        <ChevronRight className="w-4 h-4 opacity-60" />
                      </button>
                    ))}
                  </div>
                )}
              </div>

              <div className="py-2 text-center text-[10.5px] opacity-65 border-t border-current/10 tabular-nums">
                Haris Launcher · v1.0.0 (1)
              </div>
            </div>
          )}

          {/* UNIFIED SEARCH OVERLAY */}
          {screen === 'search' && (
            <div className="absolute inset-0 z-20 pt-8 bg-[#F6F7F9] dark:bg-[#0B0F17] text-[#111827] dark:text-[#F1F5F9] flex flex-col">
              <div className="px-3">
                <div className="flex items-center gap-1.5 h-11 px-2 bg-white dark:bg-[#111827] rounded-full shadow-sm border border-[#E5E7EB] dark:border-[#1E293B]">
                  <button
                    onClick={() => setScreen('home')}
                    className="p-1.5 rounded-full hover:bg-slate-100 dark:hover:bg-slate-800"
                  >
                    <ArrowLeft className="w-4 h-4" />
                  </button>
                  <input
                    autoFocus
                    type="text"
                    value={searchQuery}
                    onChange={(e) => setSearchQuery(e.target.value)}
                    placeholder="Ketik: wifi, pdf, senter, chrome..."
                    className="flex-1 text-xs bg-transparent focus:outline-none"
                  />
                  {searchQuery && (
                    <button
                      onClick={() => setSearchQuery('')}
                      className="p-1 rounded-full hover:bg-slate-100 dark:hover:bg-slate-800"
                    >
                      <X className="w-3.5 h-3.5" />
                    </button>
                  )}
                </div>
              </div>

              {/* Filter Chips */}
              <div className="px-3 py-2.5 flex items-center gap-1.5 overflow-x-auto no-scrollbar">
                {SEARCH_FILTERS.map((chip) => (
                  <button
                    key={chip}
                    onClick={() => setActiveFilter(chip)}
                    className={`px-2.5 py-1 text-[11px] font-medium rounded-full whitespace-nowrap shrink-0 transition-colors ${
                      activeFilter === chip
                        ? 'bg-[#2563EB] text-white'
                        : 'bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] text-[#475569] dark:text-[#94A3B8]'
                    }`}
                  >
                    {chip}
                  </button>
                ))}
              </div>

              {/* Search Results */}
              <div className="flex-1 overflow-y-auto thin-scroll px-3 pb-4 space-y-3">
                {searchResults.actions.length > 0 && (
                  <section>
                    <div className="text-[11px] font-bold text-[#2563EB] mb-1 px-1">
                      Nova Actions ({searchResults.actions.length})
                    </div>
                    <div className="bg-white dark:bg-[#111827] rounded-xl border border-[#E5E7EB] dark:border-[#1E293B] divide-y divide-[#E5E7EB] dark:divide-[#1E293B]">
                      {searchResults.actions.map((action) => (
                        <button
                          key={action.id}
                          onClick={() => runNovaAction(action.id)}
                          className="w-full px-3 py-2.5 flex items-center gap-2.5 text-left hover:bg-slate-50 dark:hover:bg-slate-800/50"
                        >
                          <div className="w-8 h-8 rounded-lg bg-[#2563EB]/10 flex items-center justify-center shrink-0">
                            {renderActionIcon(action.id)}
                          </div>
                          <div className="min-w-0 flex-1">
                            <div className="text-xs font-semibold truncate">{action.title}</div>
                            <div className="text-[10.5px] text-[#64748B] truncate">{action.subtitle}</div>
                          </div>
                        </button>
                      ))}
                    </div>
                  </section>
                )}

                {searchResults.apps.length > 0 && (
                  <section>
                    <div className="text-[11px] font-bold text-[#2563EB] mb-1 px-1">
                      Aplikasi Terpasang ({searchResults.apps.length})
                    </div>
                    <div className="bg-white dark:bg-[#111827] rounded-xl border border-[#E5E7EB] dark:border-[#1E293B] divide-y divide-[#E5E7EB] dark:divide-[#1E293B]">
                      {searchResults.apps.map((app) => (
                        <div key={app.packageName} className="px-3 py-2 flex items-center gap-2.5">
                          <button
                            onClick={() => {
                              notify(`Membuka ${app.label}...`);
                              setScreen('home');
                            }}
                            className="flex items-center gap-2.5 flex-1 min-w-0 text-left"
                          >
                            <div
                              className={`w-8 h-8 ${iconRadiusClass} flex items-center justify-center shrink-0`}
                              style={{ backgroundColor: app.color }}
                            >
                              {renderAppIcon(app.iconKey)}
                            </div>
                            <div className="min-w-0">
                              <div className="text-xs font-semibold truncate">{app.label}</div>
                              <div className="text-[10px] text-[#64748B] truncate">{app.packageName}</div>
                            </div>
                          </button>
                          <button
                            onClick={() => setAppInfoModal(app)}
                            className="p-1.5 rounded-lg hover:bg-slate-100 dark:hover:bg-slate-800"
                            title="App Info Shortcut"
                          >
                            <ArrowRight className="w-3.5 h-3.5 text-[#64748B]" />
                          </button>
                        </div>
                      ))}
                    </div>
                  </section>
                )}

                {searchResults.settings.length > 0 && (
                  <section>
                    <div className="text-[11px] font-bold text-[#2563EB] mb-1 px-1">
                      Setelan Sistem ({searchResults.settings.length})
                    </div>
                    <div className="bg-white dark:bg-[#111827] rounded-xl border border-[#E5E7EB] dark:border-[#1E293B] divide-y divide-[#E5E7EB] dark:divide-[#1E293B]">
                      {searchResults.settings.map((s) => (
                        <button
                          key={s.id}
                          onClick={() => notify(`Intent: ${s.action}`)}
                          className="w-full px-3 py-2 flex items-center gap-2.5 text-left hover:bg-slate-50 dark:hover:bg-slate-800/50"
                        >
                          <div className="w-8 h-8 rounded-lg bg-slate-100 dark:bg-slate-800 flex items-center justify-center shrink-0">
                            <Settings className="w-4 h-4 text-[#64748B]" />
                          </div>
                          <div className="min-w-0 flex-1">
                            <div className="text-xs font-semibold truncate">{s.title}</div>
                            <div className="text-[10px] text-[#64748B] truncate font-mono">{s.action}</div>
                          </div>
                        </button>
                      ))}
                    </div>
                  </section>
                )}

                {searchResults.files.length > 0 && (
                  <section>
                    <div className="text-[11px] font-bold text-[#2563EB] mb-1 px-1">
                      File Lokal ({searchResults.files.length})
                    </div>
                    <div className="bg-white dark:bg-[#111827] rounded-xl border border-[#E5E7EB] dark:border-[#1E293B] divide-y divide-[#E5E7EB] dark:divide-[#1E293B]">
                      {searchResults.files.map((file) => (
                        <div key={file.id} className="px-3 py-2 flex items-center gap-2.5">
                          <button
                            onClick={() => notify(`ACTION_VIEW: ${file.name}`)}
                            className="flex items-center gap-2.5 flex-1 min-w-0 text-left"
                          >
                            <div className="w-8 h-8 rounded-lg bg-slate-100 dark:bg-slate-800 flex items-center justify-center shrink-0">
                              {renderFileIcon(file)}
                            </div>
                            <div className="min-w-0">
                              <div className="text-xs font-semibold truncate">{file.name}</div>
                              <div className="text-[10px] text-[#64748B] truncate tabular-nums">
                                {file.size} · {file.folder} · .{file.extension}
                              </div>
                            </div>
                          </button>
                          <button
                            onClick={() => setFileMenu(file)}
                            className="p-1.5 rounded-lg hover:bg-slate-100 dark:hover:bg-slate-800"
                            title="Aksi File"
                          >
                            <MoreVertical className="w-3.5 h-3.5 text-[#64748B]" />
                          </button>
                        </div>
                      ))}
                    </div>
                  </section>
                )}

                {!searchResults.hasAny && searchQuery.trim() && (
                  <a
                    href={`https://www.google.com/search?q=${encodeURIComponent(searchQuery)}`}
                    target="_blank"
                    rel="noreferrer"
                    className="w-full p-3.5 rounded-xl bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] flex items-center gap-3 text-left"
                  >
                    <Search className="w-4 h-4 text-[#2563EB] shrink-0" />
                    <div className="min-w-0">
                      <div className="text-xs font-semibold truncate">
                        Cari di Google: {searchQuery}
                      </div>
                      <div className="text-[10.5px] text-[#64748B]">Tidak ada hasil lokal yang cocok</div>
                    </div>
                  </a>
                )}
              </div>
            </div>
          )}

          {/* SETTINGS SCREEN */}
          {screen === 'settings' && (
            <div className="absolute inset-0 z-20 pt-8 bg-[#F6F7F9] dark:bg-[#0B0F17] text-[#111827] dark:text-[#F1F5F9] flex flex-col">
              <div className="px-3 py-2 bg-white dark:bg-[#111827] border-b border-[#E5E7EB] dark:border-[#1E293B] flex items-center gap-2">
                <button
                  onClick={() => setScreen('home')}
                  className="p-1 rounded-full hover:bg-slate-100 dark:hover:bg-slate-800"
                >
                  <ArrowLeft className="w-4 h-4" />
                </button>
                <span className="text-sm font-bold">Pengaturan Haris Launcher</span>
              </div>

              <div className="flex-1 overflow-y-auto thin-scroll p-3 space-y-4 text-xs">
                {/* Desktop */}
                <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-2.5">
                  <div className="font-bold text-[#2563EB]">Desktop</div>
                  <label className="flex items-center justify-between">
                    <span>Desktop Grid</span>
                    <select
                      value={config.desktopGrid}
                      onChange={(e) => onChangeConfig({ ...config, desktopGrid: e.target.value as LauncherConfig['desktopGrid'] })}
                      className="text-xs px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B] bg-transparent"
                    >
                      <option value="4x4">4x4</option>
                      <option value="5x5">5x5</option>
                      <option value="6x5">6x5</option>
                      <option value="6x6">6x6</option>
                    </select>
                  </label>
                  <div>
                    <div className="flex justify-between mb-1">
                      <span>Icon Size</span>
                      <span className="tabular-nums font-mono">{config.iconSize}%</span>
                    </div>
                    <input
                      type="range"
                      min={80}
                      max={140}
                      value={config.iconSize}
                      onChange={(e) => onChangeConfig({ ...config, iconSize: Number(e.target.value) })}
                      className="w-full accent-[#2563EB]"
                    />
                  </div>
                  <label className="flex items-center justify-between">
                    <span>Tampilkan Label</span>
                    <input
                      type="checkbox"
                      checked={config.showLabels}
                      onChange={(e) => onChangeConfig({ ...config, showLabels: e.target.checked })}
                      className="accent-[#2563EB]"
                    />
                  </label>
                  <label className="flex items-center justify-between">
                    <span>Wallpaper Scrolling</span>
                    <input
                      type="checkbox"
                      checked={config.wallpaperScrolling}
                      onChange={(e) => onChangeConfig({ ...config, wallpaperScrolling: e.target.checked })}
                      className="accent-[#2563EB]"
                    />
                  </label>
                </section>

                {/* Drawer */}
                <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-2.5">
                  <div className="font-bold text-[#2563EB]">App Drawer</div>
                  <label className="flex items-center justify-between">
                    <span>Drawer Style</span>
                    <select
                      value={config.drawerStyle}
                      onChange={(e) => onChangeConfig({ ...config, drawerStyle: e.target.value as LauncherConfig['drawerStyle'] })}
                      className="text-xs px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B] bg-transparent"
                    >
                      <option value="vertical">Vertical</option>
                      <option value="horizontal">Horizontal</option>
                      <option value="list">List</option>
                    </select>
                  </label>
                  <label className="flex items-center justify-between">
                    <span>Drawer Grid</span>
                    <select
                      value={config.drawerGrid}
                      onChange={(e) => onChangeConfig({ ...config, drawerGrid: Number(e.target.value) as 4 | 5 | 6 })}
                      className="text-xs px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B] bg-transparent"
                    >
                      <option value={4}>4 kolom</option>
                      <option value={5}>5 kolom</option>
                      <option value={6}>6 kolom</option>
                    </select>
                  </label>
                  <label className="flex items-center justify-between">
                    <span>Drawer Background</span>
                    <select
                      value={config.drawerBackground}
                      onChange={(e) => onChangeConfig({ ...config, drawerBackground: e.target.value as LauncherConfig['drawerBackground'] })}
                      className="text-xs px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B] bg-transparent"
                    >
                      <option value="blur">Blur</option>
                      <option value="transparan">Transparan</option>
                      <option value="putih">Putih</option>
                      <option value="hitam">Hitam</option>
                    </select>
                  </label>
                </section>

                {/* Dock & Look */}
                <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-2.5">
                  <div className="font-bold text-[#2563EB]">Dock &amp; Look &amp; Feel</div>
                  <label className="flex items-center justify-between">
                    <span>Aktifkan Dock</span>
                    <input
                      type="checkbox"
                      checked={config.dockEnabled}
                      onChange={(e) => onChangeConfig({ ...config, dockEnabled: e.target.checked })}
                      className="accent-[#2563EB]"
                    />
                  </label>
                  <label className="flex items-center justify-between">
                    <span>Dock Icons</span>
                    <select
                      value={config.dockIcons}
                      onChange={(e) => onChangeConfig({ ...config, dockIcons: Number(e.target.value) })}
                      className="text-xs px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B] bg-transparent"
                    >
                      {[1, 2, 3, 4, 5, 6, 7].map((n) => (
                        <option key={n} value={n}>{n} ikon</option>
                      ))}
                    </select>
                  </label>
                  <label className="flex items-center justify-between">
                    <span>Dock Background</span>
                    <select
                      value={config.dockBackground}
                      onChange={(e) => onChangeConfig({ ...config, dockBackground: e.target.value as LauncherConfig['dockBackground'] })}
                      className="text-xs px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B] bg-transparent"
                    >
                      <option value="rounded">Rounded</option>
                      <option value="rect">Rect</option>
                      <option value="none">None</option>
                    </select>
                  </label>
                  <label className="flex items-center justify-between">
                    <span>Icon Theme</span>
                    <select
                      value={config.iconTheme}
                      onChange={(e) => onChangeConfig({ ...config, iconTheme: e.target.value as LauncherConfig['iconTheme'] })}
                      className="text-xs px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B] bg-transparent"
                    >
                      <option value="rounded">Rounded</option>
                      <option value="squircle">Squircle</option>
                      <option value="system">System</option>
                    </select>
                  </label>
                  <label className="flex items-center justify-between">
                    <span>Search Bar Style</span>
                    <select
                      value={config.searchBarStyle}
                      onChange={(e) => onChangeConfig({ ...config, searchBarStyle: e.target.value as LauncherConfig['searchBarStyle'] })}
                      className="text-xs px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B] bg-transparent"
                    >
                      <option value="nova">Nova</option>
                      <option value="pixel">Pixel</option>
                    </select>
                  </label>
                </section>

                {/* File Search */}
                <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-2">
                  <div className="font-bold text-[#2563EB]">File Search</div>
                  <label className="flex items-center justify-between">
                    <span>Enable File Search</span>
                    <input
                      type="checkbox"
                      checked={config.fileSearchEnabled}
                      onChange={(e) => onChangeConfig({ ...config, fileSearchEnabled: e.target.checked })}
                      className="accent-[#2563EB]"
                    />
                  </label>
                  <div className="flex gap-2">
                    <button
                      onClick={() => {
                        setFiles(INITIAL_INDEXED_FILES);
                        notify(`Index dibangun ulang: ${INITIAL_INDEXED_FILES.length} file`);
                      }}
                      className="flex-1 py-1.5 rounded-lg bg-[#2563EB]/10 text-[#2563EB] font-medium"
                    >
                      Rebuild Index
                    </button>
                    <button
                      onClick={() => {
                        setFiles([]);
                        notify('Index file dibersihkan');
                      }}
                      className="flex-1 py-1.5 rounded-lg border border-[#E5E7EB] dark:border-[#1E293B] font-medium"
                    >
                      Clear Index
                    </button>
                  </div>
                </section>

                {/* Permissions */}
                <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-2">
                  <div className="font-bold text-[#2563EB]">Permissions</div>
                  {[
                    { id: 'default_home', title: 'Set Default Launcher', desc: 'Settings.ACTION_HOME_SETTINGS' },
                    { id: 'all_files', title: 'All Files Access', desc: 'MANAGE_APP_ALL_FILES_ACCESS' },
                    { id: 'overlay', title: 'Overlay', desc: 'ACTION_MANAGE_OVERLAY_PERMISSION' },
                    { id: 'device_admin', title: 'Device Admin', desc: 'ACTION_ADD_DEVICE_ADMIN' },
                    { id: 'notification_access', title: 'Notification Access', desc: 'NOTIFICATION_LISTENER_SETTINGS' },
                  ].map((p) => (
                    <button
                      key={p.id}
                      onClick={() => {
                        if (!permissions[p.id]) {
                          setPermDialog({ title: p.title, desc: `Buka setelan sistem (${p.desc}) untuk mengaktifkan izin ini.` });
                        } else {
                          notify(`${p.title} sudah aktif`);
                        }
                      }}
                      className="w-full flex items-center justify-between py-1 text-left"
                    >
                      <div>
                        <div className="font-medium">{p.title}</div>
                        <div className="text-[10px] text-[#64748B] font-mono">{p.desc}</div>
                      </div>
                      <span
                        className={`text-[10.5px] font-semibold ${
                          permissions[p.id] ? 'text-[#16A34A]' : 'text-[#D97706]'
                        }`}
                      >
                        {permissions[p.id] ? 'Sudah' : 'Belum'}
                      </span>
                    </button>
                  ))}
                </section>

                {/* Export / Import */}
                <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-2">
                  <div className="font-bold text-[#2563EB]">Backup &amp; Restore</div>
                  <div className="flex gap-2">
                    <button
                      onClick={handleExportJson}
                      className="flex-1 py-1.5 rounded-lg bg-[#2563EB] text-white font-medium"
                    >
                      Export Settings
                    </button>
                    <button
                      onClick={() => fileInputRef.current?.click()}
                      className="flex-1 py-1.5 rounded-lg bg-[#2563EB]/10 text-[#2563EB] font-medium"
                    >
                      Import Settings
                    </button>
                    <input
                      ref={fileInputRef}
                      type="file"
                      accept="application/json,.json"
                      onChange={handleImportFile}
                      className="hidden"
                    />
                  </div>
                  <button
                    onClick={() => {
                      onResetConfig();
                      notify('Pengaturan direset ke default');
                    }}
                    className="w-full py-1.5 rounded-lg border border-[#E5E7EB] dark:border-[#1E293B] font-medium"
                  >
                    Reset ke Default
                  </button>
                </section>

                {/* About entry */}
                <button
                  onClick={() => setScreen('about')}
                  className="w-full bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] flex items-center justify-between text-left"
                >
                  <div>
                    <div className="font-bold">Tentang</div>
                    <div className="text-[10.5px] text-[#64748B]">Haris Launcher · v1.0.0 (1)</div>
                  </div>
                  <ChevronRight className="w-4 h-4 text-[#64748B]" />
                </button>
              </div>
            </div>
          )}

          {/* ABOUT SCREEN */}
          {screen === 'about' && (
            <div className="absolute inset-0 z-20 pt-8 bg-[#F6F7F9] dark:bg-[#0B0F17] text-[#111827] dark:text-[#F1F5F9] flex flex-col">
              <div className="px-3 py-2 bg-white dark:bg-[#111827] border-b border-[#E5E7EB] dark:border-[#1E293B] flex items-center gap-2">
                <button
                  onClick={() => setScreen('settings')}
                  className="p-1 rounded-full hover:bg-slate-100 dark:hover:bg-slate-800"
                >
                  <ArrowLeft className="w-4 h-4" />
                </button>
                <span className="text-sm font-bold">Tentang</span>
              </div>
              <div className="flex-1 overflow-y-auto p-5 text-xs space-y-2.5">
                <div className="w-14 h-14 mx-auto rounded-2xl bg-[#2563EB] text-white font-extrabold text-2xl flex items-center justify-center shadow mb-4">
                  H
                </div>
                <div><strong>Nama Aplikasi:</strong> Haris Launcher</div>
                <div><strong>Versi:</strong> 1.0.0 (1)</div>
                <div><strong>Author:</strong> harissabtulibur</div>
                <div className="leading-relaxed text-[#64748B]">
                  <strong>Deskripsi:</strong> Launcher ringan mirip Nova Launcher dengan integrasi File Search, System Setting Activity, dan Installed App Activity. Dibuat untuk kebutuhan pribadi.
                </div>
                <div className="pt-1 text-[#64748B]"><strong>Copyright:</strong> © 2026 harissabtulibur</div>
                <div className="pt-4 space-y-2">
                  <button
                    onClick={() => notify('Versi terbaru sudah terpasang (1.0.0)')}
                    className="w-full py-2 rounded-lg bg-[#2563EB] text-white font-medium"
                  >
                    Cek Update
                  </button>
                  <button
                    onClick={() => notify('Tautan aplikasi disalin untuk dibagikan')}
                    className="w-full py-2 rounded-lg bg-[#2563EB]/10 text-[#2563EB] font-medium"
                  >
                    Bagikan Aplikasi
                  </button>
                  <a
                    href="https://github.com/harissabtulibur/haris-launcher"
                    target="_blank"
                    rel="noreferrer"
                    className="block w-full py-2 rounded-lg border border-[#E5E7EB] dark:border-[#1E293B] text-center font-medium"
                  >
                    Buka GitHub
                  </a>
                </div>
              </div>
            </div>
          )}

          {/* HOME OPTIONS BOTTOM SHEET */}
          {showHomeMenu && (
            <div className="absolute inset-0 z-30 bg-black/50 flex items-end" onClick={() => setShowHomeMenu(false)}>
              <div
                className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-t-3xl p-4 space-y-3"
                onClick={(e) => e.stopPropagation()}
              >
                <div className="text-xs font-bold">Opsi Beranda</div>
                <div className="grid grid-cols-2 gap-2 text-xs font-semibold">
                  <button
                    onClick={() => {
                      setShowHomeMenu(false);
                      setShowWallpaperPicker(true);
                    }}
                    className="py-3 rounded-xl bg-[#F6F7F9] dark:bg-[#1E293B]"
                  >
                    Wallpaper
                  </button>
                  <button
                    onClick={() => {
                      setShowHomeMenu(false);
                      setDrawerTab('WIDGETS');
                      setScreen('drawer');
                    }}
                    className="py-3 rounded-xl bg-[#F6F7F9] dark:bg-[#1E293B]"
                  >
                    Widgets
                  </button>
                  <button
                    onClick={() => {
                      setShowHomeMenu(false);
                      setScreen('settings');
                    }}
                    className="py-3 rounded-xl bg-[#F6F7F9] dark:bg-[#1E293B]"
                  >
                    Settings
                  </button>
                  <button
                    onClick={() => {
                      setShowHomeMenu(false);
                      setSearchQuery('toggle');
                      setScreen('search');
                    }}
                    className="py-3 rounded-xl bg-[#F6F7F9] dark:bg-[#1E293B]"
                  >
                    Nova Actions
                  </button>
                </div>
              </div>
            </div>
          )}

          {/* WALLPAPER PICKER */}
          {showWallpaperPicker && (
            <div className="absolute inset-0 z-30 bg-black/50 flex items-end" onClick={() => setShowWallpaperPicker(false)}>
              <div
                className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-t-3xl p-4"
                onClick={(e) => e.stopPropagation()}
              >
                <div className="text-xs font-bold mb-3">Pilih Wallpaper</div>
                <div className="grid grid-cols-3 gap-2">
                  {WALLPAPERS.map((wp) => (
                    <button
                      key={wp.id}
                      onClick={() => {
                        onChangeConfig({ ...config, wallpaperId: wp.id });
                        setShowWallpaperPicker(false);
                        notify(`Wallpaper: ${wp.label}`);
                      }}
                      className={`rounded-xl overflow-hidden border-2 transition-colors ${
                        config.wallpaperId === wp.id ? 'border-[#2563EB]' : 'border-transparent'
                      }`}
                    >
                      <img src={wp.url} alt={wp.label} referrerPolicy="no-referrer" className="w-full h-24 object-cover" />
                      <div className="text-[10px] py-1 font-medium truncate px-1">{wp.label}</div>
                    </button>
                  ))}
                </div>
              </div>
            </div>
          )}

          {/* APP CONTEXT MENU */}
          {selectedAppMenu && (
            <div className="absolute inset-0 z-30 bg-black/50 flex items-end" onClick={() => setSelectedAppMenu(null)}>
              <div
                className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-t-3xl p-4 text-xs"
                onClick={(e) => e.stopPropagation()}
              >
                <div className="flex items-center gap-3 pb-3 border-b border-[#E5E7EB] dark:border-[#1E293B]">
                  <div className={`w-9 h-9 ${iconRadiusClass} flex items-center justify-center`} style={{ backgroundColor: selectedAppMenu.color }}>
                    {renderAppIcon(selectedAppMenu.iconKey)}
                  </div>
                  <div>
                    <div className="font-bold">{selectedAppMenu.label}</div>
                    <div className="text-[10.5px] text-[#64748B]">{selectedAppMenu.packageName}</div>
                  </div>
                </div>
                <div className="divide-y divide-[#E5E7EB] dark:divide-[#1E293B]">
                  <button onClick={() => { notify(`Membuka ${selectedAppMenu.label}`); setSelectedAppMenu(null); }} className="w-full py-2.5 text-left">Buka</button>
                  <button onClick={() => { setAppInfoModal(selectedAppMenu); setSelectedAppMenu(null); }} className="w-full py-2.5 text-left">Info Aplikasi</button>
                  <button onClick={() => { notify(`Permintaan uninstall ${selectedAppMenu.label}`); setSelectedAppMenu(null); }} className="w-full py-2.5 text-left text-[#DC2626]">Uninstall</button>
                  <button
                    onClick={() => {
                      if (!homeOrder.includes(selectedAppMenu.packageName)) {
                        setHomeOrder((prev) => [...prev, selectedAppMenu.packageName]);
                      }
                      notify(`${selectedAppMenu.label} ditambahkan ke Home`);
                      setSelectedAppMenu(null);
                    }}
                    className="w-full py-2.5 text-left"
                  >
                    Tambah ke Home
                  </button>
                  <button
                    onClick={() => {
                      onChangeConfig({
                        ...config,
                        hiddenApps: [...config.hiddenApps, selectedAppMenu.packageName],
                      });
                      notify(`${selectedAppMenu.label} disembunyikan`);
                      setSelectedAppMenu(null);
                    }}
                    className="w-full py-2.5 text-left"
                  >
                    Sembunyikan
                  </button>
                </div>
              </div>
            </div>
          )}

          {/* APP INFO SHORTCUT DIALOG */}
          {appInfoModal && (
            <div className="absolute inset-0 z-30 bg-black/50 flex items-center justify-center p-4" onClick={() => setAppInfoModal(null)}>
              <div
                className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-2xl p-4 text-xs space-y-3"
                onClick={(e) => e.stopPropagation()}
              >
                <div className="flex items-center gap-3">
                  <div className={`w-10 h-10 ${iconRadiusClass} flex items-center justify-center`} style={{ backgroundColor: appInfoModal.color }}>
                    {renderAppIcon(appInfoModal.iconKey)}
                  </div>
                  <div className="min-w-0">
                    <div className="font-bold truncate">{appInfoModal.label}</div>
                    <div className="text-[10.5px] text-[#64748B] truncate">{appInfoModal.packageName} · v{appInfoModal.versionName}</div>
                  </div>
                </div>
                <div className="grid grid-cols-2 gap-2">
                  <button onClick={() => { notify(`Membuka ${appInfoModal.label}`); setAppInfoModal(null); }} className="py-2 rounded-lg bg-[#2563EB] text-white font-medium">Buka</button>
                  <button onClick={() => { notify(`Uninstall ${appInfoModal.label}`); setAppInfoModal(null); }} className="py-2 rounded-lg border border-[#E5E7EB] dark:border-[#1E293B] font-medium">Uninstall</button>
                  <button onClick={() => { notify(`Force Stop ${appInfoModal.label}`); setAppInfoModal(null); }} className="py-2 rounded-lg bg-[#F6F7F9] dark:bg-[#1E293B] font-medium">Force Stop</button>
                  <button onClick={() => { notify(`Cache ${appInfoModal.label} dibersihkan`); setAppInfoModal(null); }} className="py-2 rounded-lg bg-[#F6F7F9] dark:bg-[#1E293B] font-medium">Clear Cache</button>
                </div>
                <div className="pt-1 border-t border-[#E5E7EB] dark:border-[#1E293B]">
                  <div className="text-[11px] font-bold text-[#2563EB] mb-1">App Shortcuts</div>
                  {appInfoModal.shortcuts.map((sc) => (
                    <button
                      key={sc}
                      onClick={() => {
                        notify(`Shortcut: ${sc}`);
                        setAppInfoModal(null);
                      }}
                      className="block w-full text-left py-1.5 hover:text-[#2563EB]"
                    >
                      • {sc}
                    </button>
                  ))}
                </div>
              </div>
            </div>
          )}

          {/* FILE ACTIONS SHEET */}
          {fileMenu && (
            <div className="absolute inset-0 z-30 bg-black/50 flex items-end" onClick={() => setFileMenu(null)}>
              <div
                className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-t-3xl p-4 text-xs"
                onClick={(e) => e.stopPropagation()}
              >
                <div className="font-bold truncate">{fileMenu.name}</div>
                <div className="text-[10.5px] text-[#64748B] mb-2">{fileMenu.size} · {fileMenu.folder}</div>
                <div className="divide-y divide-[#E5E7EB] dark:divide-[#1E293B]">
                  <button onClick={() => { notify(`Membagikan ${fileMenu.name}`); setFileMenu(null); }} className="w-full py-2.5 text-left">Bagikan</button>
                  <button onClick={() => {
                    const next = `${fileMenu.name.replace(/\.[^.]+$/, '')}_baru.${fileMenu.extension}`;
                    setFiles((prev) => prev.map((f) => (f.id === fileMenu.id ? { ...f, name: next } : f)));
                    notify(`Diganti menjadi ${next}`);
                    setFileMenu(null);
                  }} className="w-full py-2.5 text-left">Ganti Nama</button>
                  <button onClick={() => { notify(`${fileMenu.path} (${fileMenu.date})`); setFileMenu(null); }} className="w-full py-2.5 text-left">Detail</button>
                  <button onClick={() => { notify(`Membuka folder ${fileMenu.folder}`); setFileMenu(null); }} className="w-full py-2.5 text-left">Buka Folder</button>
                  <button onClick={() => {
                    setFiles((prev) => prev.filter((f) => f.id !== fileMenu.id));
                    notify(`${fileMenu.name} dihapus`);
                    setFileMenu(null);
                  }} className="w-full py-2.5 text-left text-[#DC2626]">Hapus</button>
                </div>
              </div>
            </div>
          )}

          {/* PERMISSION DIALOG */}
          {permDialog && (
            <div className="absolute inset-0 z-30 bg-black/55 flex items-center justify-center p-4" onClick={() => setPermDialog(null)}>
              <div
                className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-2xl p-4 text-xs space-y-3"
                onClick={(e) => e.stopPropagation()}
              >
                <div className="font-bold text-sm">{permDialog.title}</div>
                <p className="text-[#64748B] leading-relaxed">{permDialog.desc}</p>
                <div className="flex justify-end gap-2">
                  <button onClick={() => setPermDialog(null)} className="px-3 py-1.5 rounded-lg border border-[#E5E7EB] dark:border-[#1E293B]">Tutup</button>
                  <button
                    onClick={() => {
                      const key = permDialog.title.includes('Overlay') ? 'overlay' : 'device_admin';
                      setPermissions((prev) => ({ ...prev, [key]: true }));
                      notify(`${permDialog.title} diaktifkan`);
                      setPermDialog(null);
                    }}
                    className="px-3 py-1.5 rounded-lg bg-[#2563EB] text-white font-medium"
                  >
                    Buka Setelan
                  </button>
                </div>
              </div>
            </div>
          )}

          {/* LOCK SCREEN OVERLAY */}
          {lockedOverlay && (
            <button
              onClick={() => setLockedOverlay(false)}
              className="absolute inset-0 z-40 bg-black/95 text-white flex flex-col items-center justify-center gap-3"
            >
              <Lock className="w-8 h-8 text-white/80" />
              <div className="text-3xl font-light tabular-nums">{timeString}</div>
              <div className="text-xs text-white/60">Ketuk untuk membuka kunci simulasi</div>
            </button>
          )}

          {/* TOAST */}
          {toast && (
            <div className="absolute bottom-20 left-1/2 -translate-x-1/2 z-50 px-3.5 py-2 rounded-full bg-[#0F172A]/90 text-white text-[11px] font-medium shadow-lg whitespace-nowrap max-w-[290px] truncate">
              {toast}
            </div>
          )}

          {/* Home Gesture Pill */}
          <button
            onClick={() => setScreen('home')}
            className="absolute bottom-1.5 left-1/2 -translate-x-1/2 w-24 h-1 rounded-full bg-white/75 z-30"
            aria-label="Kembali ke Home"
          />
        </div>
      </div>
    </div>
  );
}
