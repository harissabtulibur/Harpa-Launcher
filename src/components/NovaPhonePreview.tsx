import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  ArrowRight,
  BatteryCharging,
  Bell,
  Bluetooth,
  Calculator,
  Calendar,
  Camera,
  Check,
  ChevronRight,
  ChevronUp,
  Clock,
  Code2,
  Copy,
  Cpu,
  Download,
  ExternalLink,
  EyeOff,
  FileArchive,
  FileAudio,
  FileImage,
  FileSpreadsheet,
  FileText,
  FileVideo,
  Flashlight,
  Folder,
  FolderOpen,
  Globe,
  Grid,
  GripHorizontal,
  HardDrive,
  HelpCircle,
  Image as ImageIcon,
  Info,
  Layers,
  LayoutGrid,
  Loader2,
  Lock,
  Mail,
  MapPin,
  MessageCircle,
  MessageSquare,
  MoreVertical,
  Music,
  Phone,
  Play,
  Plus,
  Radio,
  RefreshCw,
  Save,
  Search,
  Settings,
  Shield,
  ShoppingBag,
  SlidersHorizontal,
  Smartphone,
  Sparkles,
  StickyNote,
  Sun,
  Terminal,
  Trash2,
  Unlock,
  User,
  Users,
  Volume2,
  Wifi,
  X,
} from 'lucide-react';
import {
  APP_CATEGORIES,
  detectDirectUrl,
  evaluateQuickCalc,
  evaluateQuickConvert,
  FILE_SUB_FILTERS,
  fuzzyMatch,
  fuzzyScore,
  getAppCategory,
  HELP_ACTIVITIES_GUIDE,
  INITIAL_ACTIVITIES,
  INITIAL_APPS,
  INITIAL_CONTACTS,
  INITIAL_INDEXED_FILES,
  INITIAL_UNREAD_BADGES,
  ACCENT_COLORS,
  getAccentHex,
  LAUNCHER_PRESETS,
  MOCK_WIDGETS,
  NOVA_ACTIONS,
  PRESET_KEYWORDS,
  PRIMARY_SEARCH_FILTERS,
  SYSTEM_SETTING_MAP,
  WALLPAPERS,
  type AccentColorId,
  type AppCategory,
  type CustomSearchKeyword,
  type LauncherConfig,
  type MockActivityEntry,
  type MockApp,
  type MockIndexedFile,
  type SearchFilter,
} from '../data/launcherData';

interface NovaPhonePreviewProps {
  config: LauncherConfig;
  onChangeConfig: (next: LauncherConfig) => void;
  onResetConfig: () => void;
}

type ScreenMode = 'home' | 'drawer' | 'search' | 'settings' | 'about' | 'help';

interface DesktopFolder {
  id: string;
  name: string;
  packageNames: string[];
}

interface PlacedWidget {
  id: string;
  title: string;
  source: string;
  x: number;
  y: number;
  width: number;
  height: number;
}

interface QuickNoteItem {
  id: string;
  title: string;
  content: string;
  updatedAt: number;
}

const DEFAULT_QUICK_NOTES: QuickNoteItem[] = [
  {
    id: 'note_welcome',
    title: 'Daftar Belanja.txt',
    content: 'Kopi gula susu roti gandum telur ayam sayur bayam',
    updatedAt: Date.now() - 86400000,
  },
  {
    id: 'note_ideas',
    title: 'Ide Proyek.md',
    content: 'Tambah shortcut gesture baru perbaiki ikon dan backup otomatis',
    updatedAt: Date.now() - 3600000,
  },
];

function previewWords(text: string, maxWords = 4): string {
  const words = text.trim().split(/\s+/).filter(Boolean);
  if (words.length === 0) return '(kosong)';
  const head = words.slice(0, maxWords).join(' ');
  return words.length > maxWords ? `${head}…` : head;
}

const HUD_WEDGES = [
  { id: 'settings', label: 'Pengaturan', subtitle: 'Setelan Launcher', color: '#38BDF8' },
  { id: 'widgets', label: 'Widget', subtitle: 'Daftar Widget', color: '#A78BFA' },
  { id: 'search', label: 'Search', subtitle: 'Cari Cepat', color: '#34D399' },
  { id: 'my_apps', label: 'My Apps', subtitle: 'Grid Popup', color: '#FBBF24' },
  { id: 'quick_notes', label: 'Notes', subtitle: 'Quick Notes', color: '#2DD4BF' },
  { id: 'wallpaper', label: 'Wallpaper', subtitle: 'Ganti Latar', color: '#F472B6' },
  { id: 'quick_actions', label: 'Quick', subtitle: 'Aksi Cepat', color: '#FB923C' },
] as const;

type CommandPrefix =
  | 'youtube'
  | 'chrome'
  | 'whatsapp'
  | 'google'
  | 'shopee'
  | 'tokopedia'
  | 'gmail'
  | 'chatgpt'
  | 'maps'
  | 'spotify'
  | 'playstore'
  | 'tiktok'
  | 'instagram'
  | 'telegram'
  | 'github'
  | 'lazada'
  | 'blibli'
  | `app:${string}`
  | `custom:${string}`;

function parseCommandPrefix(
  raw: string,
  customKeywords: CustomSearchKeyword[] = [],
  disabledBuiltIn: string[] = [],
  enabledPackages: string[] = []
): { cmd: CommandPrefix; rest: string } | null {
  const lower = raw.toLowerCase();
  const disabledSet = new Set(disabledBuiltIn.map((k) => k.toLowerCase()));
  for (const ck of customKeywords) {
    const kw = ck.keyword.trim().toLowerCase();
    if (!kw) continue;
    const prefix = `${kw} `;
    if (lower.startsWith(prefix)) {
      return { cmd: `custom:${kw}`, rest: raw.slice(prefix.length) };
    }
  }
  const list: [string, CommandPrefix][] = [
    ['youtube ', 'youtube'],
    ['yt ', 'youtube'],
    ['chrome ', 'chrome'],
    ['whatsapp ', 'whatsapp'],
    ['wa ', 'whatsapp'],
    ['google ', 'google'],
    ['shopee ', 'shopee'],
    ['tokopedia ', 'tokopedia'],
    ['tokped ', 'tokopedia'],
    ['gmail ', 'gmail'],
    ['email ', 'gmail'],
    ['mail ', 'gmail'],
    ['chatgpt ', 'chatgpt'],
    ['gpt ', 'chatgpt'],
    ['maps ', 'maps'],
    ['spotify ', 'spotify'],
    ['playstore ', 'playstore'],
    ['tiktok ', 'tiktok'],
    ['tt ', 'tiktok'],
    ['instagram ', 'instagram'],
    ['ig ', 'instagram'],
    ['telegram ', 'telegram'],
    ['tg ', 'telegram'],
    ['github ', 'github'],
    ['gh ', 'github'],
    ['lazada ', 'lazada'],
    ['blibli ', 'blibli'],
  ];
  for (const [prefix, cmd] of list) {
    if (disabledSet.has(cmd)) continue;
    if (lower.startsWith(prefix)) {
      return { cmd, rest: raw.slice(prefix.length) };
    }
  }
  for (const pkg of enabledPackages) {
    const app = INITIAL_APPS.find((a) => a.packageName === pkg);
    if (!app) continue;
    const kw = app.label.toLowerCase().replace(/\s+/g, '');
    if (kw && lower.startsWith(`${kw} `)) {
      return { cmd: `app:${pkg}`, rest: raw.slice(kw.length + 1) };
    }
  }
  return null;
}

function renderCommandBadge(cmd: CommandPrefix, customKeywords: CustomSearchKeyword[] = []) {
  if (cmd.startsWith('custom:')) {
    const kw = cmd.slice(7);
    const found = customKeywords.find((c) => c.keyword.toLowerCase() === kw);
    const app = found ? INITIAL_APPS.find((a) => a.packageName === found.packageName) : null;
    if (app) {
      return (
        <span
          className="w-6 h-6 rounded-md text-white flex items-center justify-center shrink-0"
          style={{ backgroundColor: app.color }}
        >
          {renderAppIcon(app.iconKey, 'w-3.5 h-3.5')}
        </span>
      );
    }
    return (
      <span className="w-6 h-6 rounded-md bg-[#2563EB] text-white flex items-center justify-center shrink-0 font-bold text-[10px]">
        {kw.slice(0, 2).toUpperCase()}
      </span>
    );
  }
  if (cmd.startsWith('app:')) {
    const pkg = cmd.slice(4);
    const app = INITIAL_APPS.find((a) => a.packageName === pkg);
    if (app) {
      return (
        <span
          className="w-6 h-6 rounded-md text-white flex items-center justify-center shrink-0"
          style={{ backgroundColor: app.color }}
        >
          {renderAppIcon(app.iconKey, 'w-3.5 h-3.5')}
        </span>
      );
    }
  }
  switch (cmd) {
    case 'youtube':
      return <span className="w-6 h-6 rounded-md bg-red-600 text-white flex items-center justify-center shrink-0"><Play className="w-3.5 h-3.5 fill-current" /></span>;
    case 'chrome':
      return <span className="w-6 h-6 rounded-md bg-sky-600 text-white flex items-center justify-center shrink-0"><Globe className="w-3.5 h-3.5" /></span>;
    case 'whatsapp':
      return <span className="w-6 h-6 rounded-md bg-green-600 text-white flex items-center justify-center shrink-0"><MessageCircle className="w-3.5 h-3.5" /></span>;
    case 'google':
      return <span className="w-6 h-6 rounded-md bg-[#2563EB] text-white flex items-center justify-center shrink-0 font-bold text-[11px]">G</span>;
    case 'shopee':
      return <span className="w-6 h-6 rounded-md bg-[#EE4D2D] text-white flex items-center justify-center shrink-0"><ShoppingBag className="w-3.5 h-3.5" /></span>;
    case 'tokopedia':
      return <span className="w-6 h-6 rounded-md bg-[#03AC0E] text-white flex items-center justify-center shrink-0"><ShoppingBag className="w-3.5 h-3.5" /></span>;
    case 'gmail':
      return <span className="w-6 h-6 rounded-md bg-amber-500 text-white flex items-center justify-center shrink-0"><Mail className="w-3.5 h-3.5" /></span>;
    case 'chatgpt':
      return <span className="w-6 h-6 rounded-md bg-[#10A37F] text-white flex items-center justify-center shrink-0"><Sparkles className="w-3.5 h-3.5" /></span>;
    case 'maps':
      return <span className="w-6 h-6 rounded-md bg-sky-600 text-white flex items-center justify-center shrink-0"><MapPin className="w-3.5 h-3.5" /></span>;
    case 'spotify':
      return <span className="w-6 h-6 rounded-md bg-emerald-600 text-white flex items-center justify-center shrink-0"><Music className="w-3.5 h-3.5" /></span>;
    case 'playstore':
      return <span className="w-6 h-6 rounded-md bg-indigo-600 text-white flex items-center justify-center shrink-0"><ShoppingBag className="w-3.5 h-3.5" /></span>;
    case 'tiktok':
      return <span className="w-6 h-6 rounded-md bg-slate-900 text-white flex items-center justify-center shrink-0 font-bold text-[10px]">TT</span>;
    case 'instagram':
      return <span className="w-6 h-6 rounded-md bg-pink-600 text-white flex items-center justify-center shrink-0 font-bold text-[10px]">IG</span>;
    case 'telegram':
      return <span className="w-6 h-6 rounded-md bg-sky-500 text-white flex items-center justify-center shrink-0 font-bold text-[10px]">TG</span>;
    case 'github':
      return <span className="w-6 h-6 rounded-md bg-slate-800 text-white flex items-center justify-center shrink-0"><Code2 className="w-3.5 h-3.5" /></span>;
    case 'lazada':
      return <span className="w-6 h-6 rounded-md bg-blue-700 text-white flex items-center justify-center shrink-0 font-bold text-[10px]">LZ</span>;
    case 'blibli':
      return <span className="w-6 h-6 rounded-md bg-sky-600 text-white flex items-center justify-center shrink-0 font-bold text-[10px]">BL</span>;
    default:
      return <span className="w-6 h-6 rounded-md bg-[#2563EB] text-white flex items-center justify-center shrink-0"><Search className="w-3.5 h-3.5" /></span>;
  }
}

function getShortClass(pkg: string, full: string): string {
  if (full.startsWith(pkg)) return full.slice(pkg.length);
  const last = full.split('.').pop() || full;
  return `.${last}`;
}

function renderAppIcon(iconKey: string, sizeCls = 'w-5 h-5') {
  const cls = `${sizeCls} text-white`;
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

function parseYouTubeQuery(raw: string): string | null {
  const t = raw.trim();
  const l = t.toLowerCase();
  if (l.startsWith('youtube ')) return t.slice(8).trim() || null;
  if (l.startsWith('yt ')) return t.slice(3).trim() || null;
  return null;
}

function parseWhatsAppQuery(raw: string): string | null {
  const t = raw.trim();
  const l = t.toLowerCase();
  if (l.startsWith('whatsapp ')) return t.slice(9).trim() || null;
  if (l.startsWith('wa ')) return t.slice(3).trim() || null;
  return null;
}

function parseGmailQuery(raw: string): string | null {
  const t = raw.trim();
  const l = t.toLowerCase();
  if (l.startsWith('gmail ')) return t.slice(6).trim() || null;
  if (l.startsWith('email ')) return t.slice(6).trim() || null;
  if (l.startsWith('mail ')) return t.slice(5).trim() || null;
  return null;
}

function polarToCartesian(cx: number, cy: number, r: number, angleDeg: number) {
  const rad = ((angleDeg - 90) * Math.PI) / 180;
  return { x: cx + r * Math.cos(rad), y: cy + r * Math.sin(rad) };
}

function describeArcSlice(
  cx: number,
  cy: number,
  innerR: number,
  outerR: number,
  startAngle: number,
  endAngle: number
) {
  const p1 = polarToCartesian(cx, cy, outerR, startAngle);
  const p2 = polarToCartesian(cx, cy, outerR, endAngle);
  const p3 = polarToCartesian(cx, cy, innerR, endAngle);
  const p4 = polarToCartesian(cx, cy, innerR, startAngle);
  const large = endAngle - startAngle <= 180 ? 0 : 1;
  return [
    `M ${p1.x} ${p1.y}`,
    `A ${outerR} ${outerR} 0 ${large} 1 ${p2.x} ${p2.y}`,
    `L ${p3.x} ${p3.y}`,
    `A ${innerR} ${innerR} 0 ${large} 0 ${p4.x} ${p4.y}`,
    'Z',
  ].join(' ');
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
  // Start with a CLEAN (empty) home screen as requested; user adds apps via HUD or Drawer!
  const [homePlacements, setHomePlacements] = useState<Record<string, number>>({});
  const [folders, setFolders] = useState<DesktopFolder[]>([]);
  const [launchCounts, setLaunchCounts] = useState<Record<string, number>>({
    'com.whatsapp': 18,
    'com.android.chrome': 14,
    'com.google.android.apps.youtube.music': 11,
    'com.android.camera2': 8,
    'com.google.android.gm': 7,
  });

  // Drag-and-drop snap-to-grid + folder merging
  const [draggedPkg, setDraggedPkg] = useState<string | null>(null);
  const [dragOverTarget, setDragOverTarget] = useState<string | null>(null);
  const drawerScrollRef = useRef<HTMLDivElement>(null);
  const drawerSwipeStartY = useRef<number | null>(null);

  // Live telemetry & real-time system clock sync
  const [netSpeed, setNetSpeed] = useState('420 KB/s');
  const [batteryPct] = useState(92);
  const [nowDate, setNowDate] = useState(() => new Date());

  useEffect(() => {
    const speeds = ['128 KB/s', '420 KB/s', '1.4 MB/s', '84 KB/s', '2.1 MB/s', '610 KB/s'];
    let idx = 0;
    const timer = setInterval(() => {
      idx = (idx + 1) % speeds.length;
      setNetSpeed(speeds[idx]);
    }, 1800);
    const clockTimer = setInterval(() => setNowDate(new Date()), 5000);
    return () => {
      clearInterval(timer);
      clearInterval(clockTimer);
    };
  }, []);

  // Device & HUD overlays
  const [toast, setToast] = useState<string | null>(null);
  const [flashlightOn, setFlashlightOn] = useState(false);
  const [wifiOn, setWifiOn] = useState(true);
  const [btOn, setBtOn] = useState(false);
  const [locationOn, setLocationOn] = useState(true);
  const [deviceAdminGranted, setDeviceAdminGranted] = useState(false);
  const [showDeviceAdminPopup, setShowDeviceAdminPopup] = useState(false);
  const [lockedOverlay, setLockedOverlay] = useState(false);
  const [screenshotFlash, setScreenshotFlash] = useState(false);
  const [showRadialHud, setShowRadialHud] = useState(false);
  const [hudAnchor, setHudAnchor] = useState<{ x: number; y: number } | null>(null);
  const [activeHudWedge, setActiveHudWedge] = useState<string | null>(null);
  const [hudActionApp, setHudActionApp] = useState<MockApp | null>(null);
  const [hudBrightness, setHudBrightness] = useState(72);
  const [hudVolume, setHudVolume] = useState(60);
  const [viewerFile, setViewerFile] = useState<MockIndexedFile | null>(null);
  const [viewerPdfPage, setViewerPdfPage] = useState(1);
  const [viewerZoom, setViewerZoom] = useState(1);
  const [showViewerLocationModal, setShowViewerLocationModal] = useState(false);
  const [activeDrawerBubble, setActiveDrawerBubble] = useState<string | null>(null);
  const drawerBubbleTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const hudSlidersCardRef = useRef<HTMLDivElement | null>(null);
  const [clockEditMode, setClockEditMode] = useState(false);
  const clockHoldTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const clockResizeRef = useRef<{ startX: number; startY: number; origClock: number; origDate: number } | null>(null);
  const [showNotesModal, setShowNotesModal] = useState(false);
  const [quickNotesList, setQuickNotesList] = useState<QuickNoteItem[]>(() => {
    try {
      const raw = localStorage.getItem('harpa_quick_notes');
      const parsed = raw ? JSON.parse(raw) : null;
      return Array.isArray(parsed) ? parsed : DEFAULT_QUICK_NOTES;
    } catch {
      return DEFAULT_QUICK_NOTES;
    }
  });
  const [editingNote, setEditingNote] = useState<QuickNoteItem | null>(null);
  const [noteTitleDraft, setNoteTitleDraft] = useState('');
  const [noteContentDraft, setNoteContentDraft] = useState('');
  const phoneScreenRef = useRef<HTMLDivElement>(null);

  // Command prefix chip & loading progress bar in Search
  const [activeCommand, setActiveCommand] = useState<CommandPrefix | null>(null);
  const [isSearching, setIsSearching] = useState(false);

  // Dock pin/unpin (max 7) & My Apps floating grid popup
  const [dockPkgs, setDockPkgs] = useState<string[]>(() =>
    INITIAL_APPS.slice(0, 4).map((a) => a.packageName)
  );
  const [myAppsPkgs, setMyAppsPkgs] = useState<string[]>([
    'com.whatsapp',
    'com.android.chrome',
    'com.google.android.gm',
    'com.android.camera2',
  ]);
  const [myAppsCols, setMyAppsCols] = useState<3 | 4 | 5>(4);
  const [showMyAppsModal, setShowMyAppsModal] = useState(false);
  const [showAddMyAppsPicker, setShowAddMyAppsPicker] = useState(false);
  const [showPinDockPicker, setShowPinDockPicker] = useState(false);
  const [launchModeApp, setLaunchModeApp] = useState<MockApp | null>(null);
  const [selectedActivity, setSelectedActivity] = useState<MockActivityEntry | null>(null);
  const [pinnedShortcuts, setPinnedShortcuts] = useState<{ id: string; label: string; packageName: string; activityName: string }[]>([]);

  // Individual Clock & Date resize + draggable offset
  const [clockSizePx, setClockSizePx] = useState(config.homeClockSize ?? 26);
  const [dateSizePx, setDateSizePx] = useState(config.homeDateSize ?? 11);
  const [resizingTarget, setResizingTarget] = useState<'clock' | 'date' | null>(null);
  const clockDragRef = useRef<{ startX: number; startY: number; origX: number; origY: number; moved: boolean } | null>(null);
  const accentHex = getAccentHex(config.accentColor);
  const getInitialLetter = (label: string) => {
    const ch = (label || '?').trim().charAt(0).toUpperCase();
    return ch || '?';
  };
  const renderMonogramBox = (
    label: string,
    sizePx: number,
    options?: { isFolder?: boolean; className?: string; badge?: React.ReactNode }
  ) => (
    <div
      className={`relative rounded-[22%] flex items-center justify-center shadow-md select-none shrink-0 border ${options?.className || ''}`}
      style={{
        width: sizePx,
        height: sizePx,
        background: `linear-gradient(145deg, ${accentHex}42, rgba(15, 23, 42, 0.88))`,
        borderColor: `${accentHex}CC`,
      }}
    >
      {options?.isFolder && (
        <span
          className="absolute top-[11%] left-[22%] right-[22%] h-[2.5px] rounded-full"
          style={{ backgroundColor: accentHex }}
        />
      )}
      <span
        className="font-bold text-white leading-none"
        style={{ fontSize: Math.max(11, Math.round(sizePx * 0.44)) }}
      >
        {getInitialLetter(label)}
      </span>
      {options?.badge}
    </div>
  );

  // Green unread notification badges
  const [unreadBadges, setUnreadBadges] = useState<Record<string, number>>(INITIAL_UNREAD_BADGES);

  // Dock drag-to-reorder
  const [draggedDockPkg, setDraggedDockPkg] = useState<string | null>(null);

  // Custom keyword -> app icon manager + checklist + mandatory export update check modal
  const [showCustomKwModal, setShowCustomKwModal] = useState(false);
  const [showKeywordChecklistModal, setShowKeywordChecklistModal] = useState(false);
  const [settingsCategory, setSettingsCategory] = useState<string | null>(null);
  const [settingsQuery, setSettingsQuery] = useState('');
  const [showAdvancedSettings, setShowAdvancedSettings] = useState(false);
  const [showOnboardingModal, setShowOnboardingModal] = useState(false);
  const [showQuickEditSheet, setShowQuickEditSheet] = useState(false);
  const [showQuickNoteModal, setShowQuickNoteModal] = useState(false);
  const [showCategoryEditorModal, setShowCategoryEditorModal] = useState(false);
  const [showHiddenVaultModal, setShowHiddenVaultModal] = useState(false);
  const [placedWidgets, setPlacedWidgets] = useState<PlacedWidget[]>(() => {
    try {
      const saved = localStorage.getItem('harpa_placed_widgets');
      return saved ? JSON.parse(saved) : [];
    } catch {
      return [];
    }
  });
  const widgetDragRef = useRef<{
    id: string;
    mode: 'move' | 'resize';
    startX: number;
    startY: number;
    origX: number;
    origY: number;
    origW: number;
    origH: number;
  } | null>(null);
  const directUrlAnchorRef = useRef<HTMLAnchorElement>(null);
  const [vaultUnlocked, setVaultUnlocked] = useState(false);
  const [vaultPinInput, setVaultPinInput] = useState('');
  const [vaultPinDraft, setVaultPinDraft] = useState('');
  const [quickNote, setQuickNote] = useState<string>(() => {
    try {
      return localStorage.getItem('harpa_quick_note') || '';
    } catch {
      return '';
    }
  });
  const [timerSecondsLeft, setTimerSecondsLeft] = useState<number>(0);
  const [drawerCategory, setDrawerCategory] = useState<AppCategory>('Semua');
  const [recentSearches, setRecentSearches] = useState<string[]>(() => {
    try {
      const saved = localStorage.getItem('harpa_recent_searches');
      return saved ? JSON.parse(saved) : ['wifi', 'panduan'];
    } catch {
      return ['wifi', 'panduan'];
    }
  });
  const [loadingPopupMsg, setLoadingPopupMsg] = useState<string | null>(null);
  const [newKwText, setNewKwText] = useState('');
  const [newKwPkg, setNewKwPkg] = useState('com.android.chrome');
  const [newKwUrl, setNewKwUrl] = useState('');
  const [showUpdateExportModal, setShowUpdateExportModal] = useState(false);
  const searchInputRef = useRef<HTMLInputElement>(null);
  const searchFilterScrollRef = useRef<HTMLDivElement>(null);
  const searchSwipeStart = useRef<{ x: number; y: number } | null>(null);

  // Dialogs & sheets
  const [openFolderId, setOpenFolderId] = useState<string | null>(null);
  const [folderMenuId, setFolderMenuId] = useState<string | null>(null);
  const [folderNameDraft, setFolderNameDraft] = useState('');
  const [selectedAppMenu, setSelectedAppMenu] = useState<MockApp | null>(null);
  const [appInfoModal, setAppInfoModal] = useState<MockApp | null>(null);
  const [fileMenu, setFileMenu] = useState<MockIndexedFile | null>(null);
  const [permDialog, setPermDialog] = useState<{ title: string; desc: string } | null>(null);
  const [showWallpaperPicker, setShowWallpaperPicker] = useState(false);
  const hudAnchorRef = useRef<{ x: number; y: number } | null>(null);
  const hudOpenRef = useRef(false);
  const hudActiveWedgeRef = useRef<string | null>(null);

  useEffect(() => {
    try {
      localStorage.setItem('harpa_recent_searches', JSON.stringify(recentSearches.slice(0, 6)));
    } catch {
      // ignore storage errors
    }
  }, [recentSearches]);

  useEffect(() => {
    try {
      localStorage.setItem('harpa_quick_notes', JSON.stringify(quickNotesList));
    } catch {
      // ignore storage errors
    }
  }, [quickNotesList]);

  useEffect(() => {
    try {
      localStorage.setItem('harpa_quick_note', quickNote);
    } catch {
      // ignore storage errors
    }
  }, [quickNote]);

  useEffect(() => {
    try {
      localStorage.setItem('harpa_placed_widgets', JSON.stringify(placedWidgets));
    } catch {
      // ignore storage errors
    }
  }, [placedWidgets]);

  const scrollDrawerToLetter = (letter: string) => {
    setActiveDrawerBubble(letter);
    if (drawerBubbleTimerRef.current) clearTimeout(drawerBubbleTimerRef.current);
    drawerBubbleTimerRef.current = setTimeout(() => {
      setActiveDrawerBubble(null);
    }, 620);
    const container = drawerScrollRef.current;
    if (!container) return;
    const target = container.querySelector(`[data-letter="${letter}"]`) as HTMLElement | null;
    if (target) {
      target.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }
  };

  const toggleModeTextWithLoader = (next: boolean) => {
    setLoadingPopupMsg(
      next
        ? 'Mengaktifkan Mode Teks — mengubah ikon ke rounded square & list teks hemat RAM...'
        : 'Mengaktifkan Mode Normal — memuat ulang ikon asli...'
    );
    setTimeout(() => {
      onChangeConfig({ ...config, ultraMinimalMode: next });
      setActiveDrawerBubble(null);
      setTimeout(() => {
        setLoadingPopupMsg(null);
        notify(
          next
            ? 'Mode Teks aktif: tanpa ikon asli & hemat RAM'
            : 'Mode Normal aktif: ikon asli dipulihkan'
        );
      }, 220);
    }, 260);
  };

  const handleQuickSysToggle = (type: 'wifi' | 'bluetooth' | 'location') => {
    if (!deviceAdminGranted) {
      setShowDeviceAdminPopup(true);
      return;
    }
    if (type === 'wifi') {
      setWifiOn((v) => {
        notify(`Wi-Fi ${!v ? 'ON' : 'OFF'}`);
        return !v;
      });
    } else if (type === 'bluetooth') {
      setBtOn((v) => {
        notify(`Bluetooth ${!v ? 'ON' : 'OFF'}`);
        return !v;
      });
    } else {
      setLocationOn((v) => {
        notify(`Lokasi ${!v ? 'ON' : 'OFF'}`);
        return !v;
      });
    }
  };

  const organizeHomeIntoCategoryFolders = () => {
    const catOrder: Exclude<AppCategory, 'Semua'>[] = ['Komunikasi', 'Media', 'Produktivitas', 'Sistem'];
    const customFolders = folders.filter((f) => !f.id.startsWith('folder_cat_'));
    const customFolderedPkgs = new Set(customFolders.flatMap((f) => f.packageNames));

    const pool = visibleApps.filter((a) => !customFolderedPkgs.has(a.packageName));
    const groups: Record<Exclude<AppCategory, 'Semua'>, string[]> = {
      Komunikasi: [],
      Media: [],
      Produktivitas: [],
      Sistem: [],
    };
    pool.forEach((a) => {
      const cat = getAppCategory(a.packageName, config.customAppCategories);
      groups[cat].push(a.packageName);
    });

    const newCatFolders: DesktopFolder[] = [];
    const nextPlacements: Record<string, number> = {};
    let slot = 0;

    customFolders.forEach((f) => {
      nextPlacements[f.id] = slot++;
    });
    pinnedShortcuts.forEach((sc) => {
      nextPlacements[sc.id] = slot++;
    });
    catOrder.forEach((cat) => {
      const pkgs = groups[cat];
      if (pkgs.length > 0) {
        const fid = `folder_cat_${cat.toLowerCase()}`;
        newCatFolders.push({ id: fid, name: cat, packageNames: pkgs });
        nextPlacements[fid] = slot++;
      }
    });

    setFolders([...customFolders, ...newCatFolders]);
    setHomePlacements(nextPlacements);
    setDesktopPage(0);
    notify(`${newCatFolders.length} folder kategori dirapikan di Home`);
  };

  const ungroupCategoryFolders = () => {
    const catFolders = folders.filter((f) => f.id.startsWith('folder_cat_'));
    if (catFolders.length === 0) {
      notify('Belum ada folder kategori untuk dibongkar');
      return;
    }
    const remaining = folders.filter((f) => !f.id.startsWith('folder_cat_'));
    const nextPlacements: Record<string, number> = { ...homePlacements };
    catFolders.forEach((f) => {
      delete nextPlacements[f.id];
    });
    let nextSlot = Math.max(-1, ...Object.values(nextPlacements)) + 1;
    catFolders.forEach((f) => {
      f.packageNames.forEach((pkg) => {
        if (nextPlacements[pkg] === undefined) {
          nextPlacements[pkg] = nextSlot++;
        }
      });
    });
    setFolders(remaining);
    setHomePlacements(nextPlacements);
    notify('Folder kategori dibongkar ke Home');
  };

  useEffect(() => {
    if (timerSecondsLeft <= 0) return;
    const id = setInterval(() => {
      setTimerSecondsLeft((prev) => {
        if (prev <= 1) {
          notify('Timer Fokus selesai!');
          return 0;
        }
        return prev - 1;
      });
    }, 1000);
    return () => clearInterval(id);
  }, [timerSecondsLeft > 0]);

  useEffect(() => {
    if (screen !== 'search') return;
    setIsSearching(true);
    const t = setTimeout(() => setIsSearching(false), 180);
    return () => clearTimeout(t);
  }, [searchQuery, activeFilter, activeCommand, screen]);

  useEffect(() => {
    if (screen !== 'search' || !searchFilterScrollRef.current) return;
    const displayFilter: SearchFilter = ['Images', 'Video', 'Docs', 'Audio'].includes(activeFilter)
      ? 'Files'
      : activeFilter;
    const idx = PRIMARY_SEARCH_FILTERS.indexOf(displayFilter);
    const btn = searchFilterScrollRef.current.children[idx] as HTMLElement | undefined;
    btn?.scrollIntoView({ behavior: 'smooth', inline: 'center', block: 'nearest' });
  }, [activeFilter, screen]);

  const resetToHomeScreen = () => {
    setShowRadialHud(false);
    hudOpenRef.current = false;
    setShowMyAppsModal(false);
    setShowAddMyAppsPicker(false);
    setShowPinDockPicker(false);
    setShowCustomKwModal(false);
    setShowKeywordChecklistModal(false);
    setShowUpdateExportModal(false);
    setShowOnboardingModal(false);
    setShowQuickEditSheet(false);
    setShowQuickNoteModal(false);
    setShowHiddenVaultModal(false);
    setVaultUnlocked(false);
    setVaultPinInput('');
    setOpenFolderId(null);
    setFolderMenuId(null);
    setSelectedAppMenu(null);
    setAppInfoModal(null);
    setLaunchModeApp(null);
    setSelectedActivity(null);
    setFileMenu(null);
    setPermDialog(null);
    setShowWallpaperPicker(false);
    setResizingTarget(null);
    setActiveCommand(null);
    setSettingsCategory(null);
    setDesktopPage(0);
    setScreen('home');
    searchInputRef.current?.blur();
  };

  const simulateLoadingPopup = (msg: string, durationMs = 700, onDone?: () => void) => {
    setLoadingPopupMsg(msg);
    setTimeout(() => {
      setLoadingPopupMsg(null);
      onDone?.();
    }, durationMs);
  };

  const [permissions, setPermissions] = useState<Record<string, boolean>>({
    default_home: true,
    all_files: true,
    overlay: false,
    device_admin: false,
    notification_access: true,
  });

  const fileInputRef = useRef<HTMLInputElement>(null);
  const gestureStartY = useRef<number | null>(null);
  const gestureStartX = useRef<number | null>(null);
  const longPressTimer = useRef<ReturnType<typeof setTimeout> | null>(null);

  const notify = (msg: string) => {
    setToast(msg);
    setTimeout(() => setToast((cur) => (cur === msg ? null : cur)), 2200);
  };

  const renderGreenBadge = (count: number) => {
    if (!config.notificationBadgesEnabled || config.focusMode || count <= 0) return null;
    return (
      <span className="absolute -top-1 -right-1 min-w-[16px] h-4 px-1 rounded-full bg-[#16A34A] text-white text-[9px] font-bold flex items-center justify-center border border-white leading-none shadow-sm pointer-events-none tabular-nums">
        {count > 99 ? '99+' : count}
      </span>
    );
  };

  const formatTimer = (sec: number) => {
    const m = Math.floor(sec / 60);
    const s = sec % 60;
    return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
  };

  const trackAndOpenApp = (app: MockApp, mode: 'Normal' | 'Split Screen' = 'Normal') => {
    setLaunchCounts((prev) => ({
      ...prev,
      [app.packageName]: (prev[app.packageName] || 0) + 1,
    }));
    setUnreadBadges((prev) => {
      if (!prev[app.packageName]) return prev;
      const next = { ...prev };
      delete next[app.packageName];
      return next;
    });
    notify(mode === 'Normal' ? `Membuka ${app.label}...` : `Membuka ${app.label} (${mode})`);
  };

  const openHudAtClient = (clientX?: number, clientY?: number) => {
    let anchor: { x: number; y: number } | null = null;
    if (clientX !== undefined && clientY !== undefined && phoneScreenRef.current) {
      const rect = phoneScreenRef.current.getBoundingClientRect();
      anchor = { x: clientX - rect.left, y: clientY - rect.top };
    }
    setHudActionApp(null);
    hudAnchorRef.current = anchor;
    hudOpenRef.current = true;
    hudActiveWedgeRef.current = null;
    setHudAnchor(anchor);
    setActiveHudWedge(null);
    setShowRadialHud(true);
  };

  const openAppHud = (app: MockApp, clientX?: number, clientY?: number) => {
    let anchor: { x: number; y: number } | null = null;
    if (clientX !== undefined && clientY !== undefined && phoneScreenRef.current) {
      const rect = phoneScreenRef.current.getBoundingClientRect();
      anchor = { x: clientX - rect.left, y: clientY - rect.top };
    }
    setHudActionApp(app);
    hudAnchorRef.current = anchor;
    hudOpenRef.current = true;
    hudActiveWedgeRef.current = null;
    setHudAnchor(anchor);
    setActiveHudWedge(null);
    setShowRadialHud(true);
  };

  const getActiveHudWedges = () => {
    if (!hudActionApp) return HUD_WEDGES;
    const isPinned = dockPkgs.includes(hudActionApp.packageName);
    return [
      { id: 'app_open', label: 'Buka', subtitle: 'Mode Normal', color: '#34D399' },
      { id: 'app_split', label: 'Split', subtitle: 'Split Screen', color: '#38BDF8' },
      { id: 'app_dock', label: isPinned ? 'Unpin' : 'Dock', subtitle: isPinned ? 'Lepas Dock' : 'Pin Dock', color: '#FBBF24' },
      { id: 'app_home', label: 'Home', subtitle: 'Tambah Home', color: '#A78BFA' },
      { id: 'app_info', label: 'Info', subtitle: 'Info Aplikasi', color: '#94A3B8' },
      { id: 'app_hide', label: 'Sembunyi', subtitle: 'Sembunyikan', color: '#FB923C' },
      { id: 'app_uninstall', label: 'Hapus', subtitle: 'Uninstall', color: '#F87171' },
    ];
  };

  const closeHud = () => {
    hudOpenRef.current = false;
    hudActiveWedgeRef.current = null;
    setShowRadialHud(false);
    setHudActionApp(null);
    setActiveHudWedge(null);
  };

  const hitTestHudClient = (clientX: number, clientY: number): string | null => {
    if (!phoneScreenRef.current) return null;
    const rect = phoneScreenRef.current.getBoundingClientRect();
    const x = clientX - rect.left;
    const y = clientY - rect.top;
    const hudScale = Math.min(1.3, Math.max(0.7, (config.hudSize ?? 100) / 100));
    const wheelSize = Math.round(236 * hudScale);
    const half = wheelSize / 2;
    const cx = hudAnchorRef.current
      ? Math.min(Math.max(hudAnchorRef.current.x, half + 10), 326 - half - 10)
      : 163;
    const cy = hudAnchorRef.current
      ? Math.min(Math.max(hudAnchorRef.current.y, half + 32), 674 - half - 32)
      : 337;
    const dx = x - cx;
    const dy = y - cy;
    const dist = Math.hypot(dx, dy);
    if (dist < Math.round(wheelSize * 0.17) || dist > half * 1.25) return null;
    const wedges = getActiveHudWedges();
    let deg = (Math.atan2(dy, dx) * 180) / Math.PI + 90 + 360 / wedges.length / 2;
    while (deg < 0) deg += 360;
    while (deg >= 360) deg -= 360;
    const idx = Math.min(wedges.length - 1, Math.floor(deg / (360 / wedges.length)));
    return wedges[idx].id;
  };

  const dissolveFolder = (folderId: string) => {
    const target = folders.find((f) => f.id === folderId);
    if (!target) return;
    setFolders((prev) => prev.filter((f) => f.id !== folderId));
    setHomePlacements((prev) => {
      const next = { ...prev };
      const start = next[folderId] ?? 0;
      delete next[folderId];
      const used = new Set(Object.values(next));
      target.packageNames.forEach((pkg, idx) => {
        let s = start + idx;
        while (used.has(s)) s++;
        next[pkg] = s;
        used.add(s);
      });
      return next;
    });
    notify(`Folder "${target.name}" dibubarkan`);
  };

  const addAppToFirstFreeSlot = (pkg: string) => {
    setHomePlacements((prev) => {
      if (pkg in prev) return prev;
      const used = new Set(Object.values(prev));
      let slot = 0;
      while (used.has(slot)) slot++;
      return { ...prev, [pkg]: slot };
    });
  };

  const moveItemToSlot = (itemKey: string, targetSlot: number) => {
    setHomePlacements((prev) => {
      const next = { ...prev };
      const oldSlot = next[itemKey];
      const occupant = Object.entries(next).find(([k, v]) => v === targetSlot && k !== itemKey)?.[0];
      next[itemKey] = targetSlot;
      if (occupant && oldSlot !== undefined) next[occupant] = oldSlot;
      return next;
    });
  };

  const mergeAppsIntoFolder = (sourcePkg: string, targetPkg: string) => {
    if (!sourcePkg || !targetPkg || sourcePkg === targetPkg) return;
    if (sourcePkg.startsWith('folder_')) return;
    const existingTargetFolder = folders.find(
      (f) => f.id === targetPkg || f.packageNames.includes(targetPkg)
    );
    if (existingTargetFolder) {
      setFolders((prev) =>
        prev.map((f) =>
          f.id === existingTargetFolder.id
            ? { ...f, packageNames: Array.from(new Set([...f.packageNames, sourcePkg])) }
            : f
        )
      );
      setHomePlacements((prev) => {
        const next = { ...prev };
        delete next[sourcePkg];
        return next;
      });
      notify('Aplikasi ditambahkan ke folder');
      return;
    }
    const newId = `folder_${Date.now()}`;
    setFolders((prev) => [
      ...prev,
      { id: newId, name: `Folder ${prev.length + 1}`, packageNames: [targetPkg, sourcePkg] },
    ]);
    setHomePlacements((prev) => {
      const slot = prev[targetPkg] ?? prev[sourcePkg] ?? 0;
      const next = { ...prev };
      delete next[sourcePkg];
      delete next[targetPkg];
      next[newId] = slot;
      return next;
    });
    notify('Aplikasi digabungkan ke folder');
  };

  const openFolderDialog = (folder: DesktopFolder) => {
    setOpenFolderId(folder.id);
    setFolderNameDraft(folder.name);
  };

  const removeAppFromFolder = (folderId: string, pkg: string) => {
    let restored: string[] = [pkg];
    setFolders((prev) =>
      prev
        .map((f) => {
          if (f.id !== folderId) return f;
          const left = f.packageNames.filter((p) => p !== pkg);
          if (left.length === 1) {
            restored = [...restored, left[0]];
            return null;
          }
          return left.length === 0 ? null : { ...f, packageNames: left };
        })
        .filter((f): f is DesktopFolder => f !== null)
    );
    setHomePlacements((prev) => {
      const next = { ...prev };
      const folderSlot = next[folderId];
      delete next[folderId];
      const used = new Set(Object.values(next));
      restored.forEach((p, idx) => {
        if (idx === 0 && folderSlot !== undefined && !used.has(folderSlot)) {
          next[p] = folderSlot;
          used.add(folderSlot);
        } else {
          let s = 0;
          while (used.has(s)) s++;
          next[p] = s;
          used.add(s);
        }
      });
      return next;
    });
    notify('Aplikasi dikeluarkan dari folder');
  };

  const currentWallpaper =
    WALLPAPERS.find((w) => w.id === config.wallpaperId) || WALLPAPERS[0];

  const desktopCols = Number(config.desktopGrid.split('x')[0]) || 5;
  const desktopRows = Number(config.desktopGrid.split('x')[1]) || 5;

  const visibleApps = useMemo(
    () => INITIAL_APPS.filter((a) => !config.hiddenApps.includes(a.packageName)),
    [config.hiddenApps]
  );

  const folderedSet = useMemo(() => {
    const s = new Set<string>();
    folders.forEach((f) => f.packageNames.forEach((p) => s.add(p)));
    return s;
  }, [folders]);

  const pageSize = Math.min(desktopCols * desktopRows, 25);

  const slottedGrid = useMemo(() => {
    type Cell =
      | { kind: 'empty'; slot: number }
      | { kind: 'folder'; slot: number; folder: DesktopFolder; apps: MockApp[] }
      | { kind: 'shortcut'; slot: number; shortcut: { id: string; label: string; packageName: string; activityName: string } }
      | { kind: 'app'; slot: number; app: MockApp };
    const map = new Map<number, Cell>();
    folders.forEach((folder) => {
      const fApps = folder.packageNames
        .map((p) => visibleApps.find((a) => a.packageName === p))
        .filter((a): a is MockApp => Boolean(a));
      const slot = homePlacements[folder.id];
      if (fApps.length > 0 && slot !== undefined) {
        map.set(slot, { kind: 'folder', slot, folder, apps: fApps });
      }
    });
    pinnedShortcuts.forEach((sc) => {
      const slot = homePlacements[sc.id];
      if (slot !== undefined && !map.has(slot)) {
        map.set(slot, { kind: 'shortcut', slot, shortcut: sc });
      }
    });
    Object.entries(homePlacements).forEach(([key, slot]) => {
      if (key.startsWith('folder_') || key.startsWith('act_') || folderedSet.has(key)) return;
      const app = visibleApps.find((a) => a.packageName === key);
      if (app && !map.has(slot)) {
        map.set(slot, { kind: 'app', slot, app });
      }
    });
    const maxSlot = Math.max(0, ...Array.from(map.keys()));
    const totalPages = Math.max(1, Math.floor(maxSlot / pageSize) + 1);
    return { map, totalPages };
  }, [folders, homePlacements, visibleApps, folderedSet, pageSize, pinnedShortcuts]);

  const pageCount = slottedGrid.totalPages;
  const safePage = Math.min(desktopPage, pageCount - 1);
  const currentPageCells = useMemo(() => {
    const base = safePage * pageSize;
    return Array.from({ length: pageSize }, (_, i) => {
      const slot = base + i;
      return slottedGrid.map.get(slot) || { kind: 'empty' as const, slot };
    });
  }, [safePage, pageSize, slottedGrid]);

  const dockApps = dockPkgs
    .map((pkg) => visibleApps.find((a) => a.packageName === pkg))
    .filter((a): a is MockApp => Boolean(a))
    .slice(0, 7);

  const dockSlotCount = Math.min(7, dockApps.length + (dockApps.length < 7 ? 1 : 0));
  const dockAutoIconSize =
    dockSlotCount <= 3 ? 46 : dockSlotCount <= 5 ? 40 : dockSlotCount === 6 ? 34 : 30;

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
      case 'app_drawer': setScreen('drawer'); break;
      case 'lock_screen': setLockedOverlay(true); break;
      case 'expand_notifications': notify('Panel notifikasi diperluas'); break;
      case 'expand_quick_settings': notify(`Quick Settings: WiFi ${wifiOn ? 'ON' : 'OFF'} · BT ${btOn ? 'ON' : 'OFF'}`); break;
      case 'recent_apps': notify('Menampilkan Recent Apps (Overview)'); break;
      case 'screenshot':
        setScreenshotFlash(true);
        setTimeout(() => setScreenshotFlash(false), 260);
        notify('Screenshot disimpan ke Pictures/Screenshots');
        break;
      case 'toggle_wifi':
        setWifiOn((v) => { notify(`Wi-Fi ${!v ? 'diaktifkan' : 'dimatikan'}`); return !v; });
        break;
      case 'toggle_bluetooth':
        setBtOn((v) => { notify(`Bluetooth ${!v ? 'diaktifkan' : 'dimatikan'}`); return !v; });
        break;
      case 'toggle_flashlight':
        setFlashlightOn((v) => { notify(`Senter ${!v ? 'menyala' : 'dimatikan'}`); return !v; });
        break;
      case 'open_camera': notify('Membuka Kamera...'); break;
    }
  };

  const executeHudWedge = (id: string) => {
    const targetApp = hudActionApp;
    closeHud();
    if (targetApp) {
      const pinned = dockPkgs.includes(targetApp.packageName);
      switch (id) {
        case 'app_open':
          trackAndOpenApp(targetApp, 'Normal');
          setScreen('home');
          break;
        case 'app_split':
          trackAndOpenApp(targetApp, 'Split Screen');
          setScreen('home');
          break;
        case 'app_dock':
          if (pinned) {
            setDockPkgs((prev) => prev.filter((p) => p !== targetApp.packageName));
            notify(`${targetApp.label} di-unpin dari Dock`);
          } else if (dockPkgs.length >= 7) {
            notify('Dock sudah penuh (maksimal 7 ikon)');
          } else {
            setDockPkgs((prev) => [...prev, targetApp.packageName]);
            notify(`${targetApp.label} di-pin ke Dock`);
          }
          break;
        case 'app_home':
          addAppToFirstFreeSlot(targetApp.packageName);
          notify(`${targetApp.label} ditambahkan ke Home`);
          break;
        case 'app_info':
          setAppInfoModal(targetApp);
          break;
        case 'app_hide':
          onChangeConfig({ ...config, hiddenApps: [...config.hiddenApps, targetApp.packageName] });
          notify(`${targetApp.label} disembunyikan`);
          break;
        case 'app_uninstall':
          notify(`Permintaan uninstall ${targetApp.label}`);
          break;
      }
      return;
    }
    switch (id) {
      case 'settings': setScreen('settings'); break;
      case 'widgets': setDrawerTab('WIDGETS'); setScreen('drawer'); break;
      case 'search': setActiveCommand(null); setActiveFilter('Semua'); setScreen('search'); break;
      case 'my_apps': setShowMyAppsModal(true); break;
      case 'quick_notes':
        setEditingNote(null);
        setShowNotesModal(true);
        break;
      case 'wallpaper': setShowWallpaperPicker(true); break;
      case 'quick_actions':
        setSearchQuery('toggle');
        setActiveCommand(null);
        setActiveFilter('Semua');
        setScreen('search');
        break;
    }
  };

  const handleSearchSubmit = (raw: string) => {
    const q = raw.trim();
    if (!q && !activeCommand) return;
    if (q) {
      setRecentSearches((prev) => [q, ...prev.filter((item) => item.toLowerCase() !== q.toLowerCase())].slice(0, 6));
    }
    if (!activeCommand && (q.toLowerCase() === 'help' || q.toLowerCase() === 'bantuan')) {
      setScreen('help');
      return;
    }
    if (!activeCommand && (q.toLowerCase() === 'note' || q.toLowerCase() === 'catatan')) {
      setShowQuickNoteModal(true);
      return;
    }
    if (!activeCommand && searchResults.directUrl) {
      notify(`Membuka Chrome: ${searchResults.directUrl.fullUrl}`);
      directUrlAnchorRef.current?.click();
      return;
    }
    if (!activeCommand && searchResults.quickConvert) {
      navigator.clipboard?.writeText(searchResults.quickConvert.result).catch(() => undefined);
      notify(`Hasil disalin: ${searchResults.quickConvert.result}`);
      return;
    }
    if (!activeCommand && searchResults.quickCalc) {
      navigator.clipboard?.writeText(searchResults.quickCalc.result).catch(() => undefined);
      notify(`Hasil disalin: ${searchResults.quickCalc.result}`);
      return;
    }
    if (activeCommand && q) {
      if (activeCommand.startsWith('custom:')) {
        const kw = activeCommand.slice(7);
        const ck = config.customSearchKeywords.find((c) => c.keyword.toLowerCase() === kw);
        const app = ck ? INITIAL_APPS.find((a) => a.packageName === ck.packageName) : null;
        notify(`Buka ${app?.label || kw}: "${q}"`);
      } else if (activeCommand.startsWith('app:')) {
        const pkg = activeCommand.slice(4);
        const app = INITIAL_APPS.find((a) => a.packageName === pkg);
        notify(`Buka ${app?.label || pkg}: "${q}"`);
      } else if (activeCommand === 'youtube') {
        notify(`YouTube Search: "${q}"`);
      } else if (activeCommand === 'whatsapp') {
        notify(`WhatsApp Chat: "${q}"`);
      } else if (activeCommand === 'gmail') {
        notify(`Gmail Search: "${q}"`);
      } else {
        notify(`${activeCommand.toUpperCase()} Search: "${q}"`);
      }
      return;
    }
    const yt = parseYouTubeQuery(q);
    if (yt) {
      notify(`YouTube Search: "${yt}"`);
      return;
    }
    const wa = parseWhatsAppQuery(q);
    if (wa) {
      notify(`WhatsApp Chat: "${wa}"`);
      return;
    }
    const gm = parseGmailQuery(q);
    if (gm) {
      notify(`Gmail Search: "${gm}"`);
      return;
    }
    // Requirement: if results already exist, Enter ONLY hides keyboard (does not open Chrome)
    if (searchResults.hasAny) {
      searchInputRef.current?.blur();
      notify('Keyboard disembunyikan (hasil ditemukan)');
      return;
    }
    notify(`Chrome / Google Search: "${q}"`);
  };

  // Unified search computation (with Fuzzy Search & Direct URL detection)
  const searchResults = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    const all = activeFilter === 'Semua';
    const wantApps = all || activeFilter === 'Apps';
    const wantActivities = activeFilter === 'Activities' || (all && q.length >= 2);
    const wantContacts = activeFilter === 'Kontak' || (all && q.length >= 2);
    const wantSettings = all || activeFilter === 'Settings';
    const wantFiles =
      config.fileSearchEnabled &&
      (all || ['Files', 'Images', 'Video', 'Docs', 'Audio'].includes(activeFilter));

    const directUrl = !activeCommand ? detectDirectUrl(searchQuery) : null;

    const smartIntents: { id: string; title: string; subtitle: string; type: CommandPrefix; query: string }[] = [];
    if (activeCommand && q) {
      if (activeCommand.startsWith('custom:')) {
        const kw = activeCommand.slice(7);
        const ck = config.customSearchKeywords.find((c) => c.keyword.toLowerCase() === kw);
        const app = ck ? INITIAL_APPS.find((a) => a.packageName === ck.packageName) : null;
        smartIntents.push({
          id: `cmd_custom_${kw}`,
          title: `Cari di ${app?.label || kw}: ${searchQuery.trim()}`,
          subtitle: ck?.urlTemplate ? `Template: ${ck.urlTemplate}` : 'Buka aplikasi kustom langsung',
          type: activeCommand,
          query: searchQuery.trim(),
        });
      } else if (activeCommand === 'youtube') {
        smartIntents.push({ id: 'cmd_yt', title: `Cari di YouTube: ${searchQuery.trim()}`, subtitle: 'Tekan Enter untuk langsung buka YouTube & search', type: 'youtube', query: searchQuery.trim() });
      } else if (activeCommand === 'whatsapp') {
        smartIntents.push({ id: 'cmd_wa', title: `Chat / Cari WhatsApp: ${searchQuery.trim()}`, subtitle: 'Buka percakapan langsung di WhatsApp', type: 'whatsapp', query: searchQuery.trim() });
      } else {
        smartIntents.push({ id: 'cmd_ext', title: `Cari di ${activeCommand.toUpperCase()}: ${searchQuery.trim()}`, subtitle: 'Tekan Enter untuk langsung membuka', type: activeCommand, query: searchQuery.trim() });
      }
    } else if (q) {
      const yt = parseYouTubeQuery(searchQuery);
      if (yt) smartIntents.push({ id: 'yt', title: `Cari di YouTube: ${yt}`, subtitle: 'Tekan Enter untuk langsung buka YouTube & search', type: 'youtube', query: yt });
      const wa = parseWhatsAppQuery(searchQuery);
      if (wa) smartIntents.push({ id: 'wa', title: `Chat WhatsApp: ${wa}`, subtitle: 'Buka percakapan langsung di WhatsApp', type: 'whatsapp', query: wa });
      const gm = parseGmailQuery(searchQuery);
      if (gm) smartIntents.push({ id: 'gm', title: `Cari di Gmail: ${gm}`, subtitle: 'Cari email di akun Gmail aktif', type: 'gmail', query: gm });
    }

    const actions =
      all && q
        ? NOVA_ACTIONS.filter(
            (a) =>
              fuzzyMatch(q, a.title) ||
              a.keywords.some((k) => fuzzyMatch(q, k))
          )
        : [];

    const apps = wantApps
      ? (!q
          ? INITIAL_APPS.slice(0, 5)
          : INITIAL_APPS.map((a) => ({
              app: a,
              score: Math.max(fuzzyScore(q, a.label), fuzzyScore(q, a.packageName.split('.').pop() || '')),
            }))
              .filter((x) => x.score > 0 || x.app.packageName.toLowerCase().includes(q))
              .sort((a, b) => b.score - a.score || a.app.label.localeCompare(b.app.label))
              .map((x) => x.app)
              .slice(0, 12))
      : [];

    const activities = wantActivities
      ? INITIAL_ACTIVITIES.filter((act) =>
          !q
            ? true
            : fuzzyMatch(q, act.activityLabel) ||
              fuzzyMatch(q, act.appLabel) ||
              act.packageName.toLowerCase().includes(q) ||
              act.activityName.toLowerCase().includes(q)
        ).slice(0, activeFilter === 'Activities' ? 12 : 6)
      : [];

    const contacts = wantContacts
      ? (() => {
          const waChip = activeCommand === 'whatsapp';
          const scored = INITIAL_CONTACTS.map((c) => {
            if (waChip && !c.isWhatsApp) return null;
            if (!q) return { score: c.isWhatsApp ? 1 : 3, c };
            const n = c.displayName.toLowerCase();
            const words = n.split(/\s+/);
            const score =
              n === q ? 0
              : n.startsWith(q) ? 1
              : words.some((w) => w.startsWith(q)) ? 2
              : n.includes(q) ? 3
              : c.phoneNumber.includes(q) ? 4
              : c.email && c.email.toLowerCase().includes(q) ? 5
              : c.lastSnippet && c.lastSnippet.toLowerCase().includes(q) ? 6
              : (q === 'wa' || q === 'whatsapp') && c.isWhatsApp ? 1
              : fuzzyMatch(q, c.displayName) ? 7
              : null;
            return score === null ? null : { score, c };
          }).filter((x): x is { score: number; c: typeof INITIAL_CONTACTS[number] } => x !== null);
          scored.sort((a, b) => a.score - b.score || Number(b.c.isWhatsApp) - Number(a.c.isWhatsApp) || a.c.displayName.length - b.c.displayName.length);
          return scored.map((s) => s.c);
        })()
      : [];

    const settings = wantSettings
      ? SYSTEM_SETTING_MAP.filter((s) =>
          !q
            ? true
            : fuzzyMatch(q, s.title) ||
              s.subtitle.toLowerCase().includes(q) ||
              s.keywords.some((k) => fuzzyMatch(q, k))
        ).slice(0, q ? 10 : 4)
      : [];

    const matchedFiles = wantFiles
      ? files.filter((f) => {
          if (activeFilter === 'Images' && f.category !== 'IMAGE') return false;
          if (activeFilter === 'Video' && f.category !== 'VIDEO') return false;
          if (activeFilter === 'Docs' && f.category !== 'DOCUMENT') return false;
          if (activeFilter === 'Audio' && f.category !== 'AUDIO') return false;
          if (!q) return true;
          return (
            fuzzyMatch(q, f.name) ||
            f.folder.toLowerCase().includes(q) ||
            f.extension.toLowerCase().includes(q)
          );
        })
      : [];

    const quickCalc = !activeCommand ? evaluateQuickCalc(searchQuery) : null;
    const quickConvert = !activeCommand ? evaluateQuickConvert(searchQuery) : null;
    const matchQuickNote =
      !activeCommand &&
      ['note', 'catatan', 'memo'].some((kw) => q.length >= 2 && kw.includes(q));

    const hasAny =
      Boolean(directUrl) ||
      Boolean(quickCalc) ||
      Boolean(quickConvert) ||
      matchQuickNote ||
      smartIntents.length > 0 ||
      actions.length > 0 ||
      apps.length > 0 ||
      activities.length > 0 ||
      contacts.length > 0 ||
      settings.length > 0 ||
      matchedFiles.length > 0;

    return {
      directUrl,
      quickCalc,
      quickConvert,
      matchQuickNote,
      smartIntents,
      actions,
      apps,
      activities,
      contacts,
      settings,
      files: matchedFiles,
      hasAny,
    };
  }, [searchQuery, activeFilter, activeCommand, config.fileSearchEnabled, config.customSearchKeywords, files]);

  const frequentApps = useMemo(() => {
    return [...INITIAL_APPS]
      .sort((a, b) => (launchCounts[b.packageName] || 0) - (launchCounts[a.packageName] || 0))
      .slice(0, 4);
  }, [launchCounts]);

  const drawerAppsFiltered = useMemo(() => {
    const q = drawerQuery.trim().toLowerCase();
    const filtered = visibleApps.filter((a) => {
      if (drawerCategory !== 'Semua' && getAppCategory(a.packageName, config.customAppCategories) !== drawerCategory) {
        return false;
      }
      if (!q) return true;
      return fuzzyMatch(q, a.label) || a.packageName.toLowerCase().includes(q);
    });
    if (!q) {
      return [...filtered].sort((a, b) => a.label.localeCompare(b.label));
    }
    return [...filtered].sort((a, b) => fuzzyScore(q, b.label) - fuzzyScore(q, a.label));
  }, [drawerQuery, drawerCategory, visibleApps, config.customAppCategories]);

  const handleExportJson = () => {
    const blob = new Blob(
      [JSON.stringify({ ...config, version: 3, quickNotes: quickNotesList }, null, 2)],
      { type: 'application/json' }
    );
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'harpa-launcher-backup.json';
    a.click();
    URL.revokeObjectURL(url);
    notify('Diekspor: harpa-launcher-backup.json (termasuk Notes)');
  };

  const handleImportFile = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      try {
        const parsed = JSON.parse(String(reader.result));
        if (!parsed.version) throw new Error('Field version tidak ada');
        const { quickNotes: importedNotes, ...restConfig } = parsed;
        onChangeConfig({ ...config, ...restConfig });
        if (Array.isArray(importedNotes)) {
          setQuickNotesList(importedNotes);
        }
        notify('Backup & Quick Notes berhasil di-import');
      } catch {
        notify('Format JSON tidak valid');
      }
    };
    reader.readAsText(file);
    e.target.value = '';
  };

  const handleHomePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    if (clockEditMode) {
      setClockEditMode(false);
    }
    if ((e.target as HTMLElement).closest('button')) return;
    const px = e.clientX;
    const py = e.clientY;
    gestureStartY.current = py;
    gestureStartX.current = px;
    if (longPressTimer.current) clearTimeout(longPressTimer.current);
    longPressTimer.current = setTimeout(() => {
      openHudAtClient(px, py);
    }, 520);
  };

  const handleHomePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (hudOpenRef.current) {
      const hit = hitTestHudClient(e.clientX, e.clientY);
      if (hit !== hudActiveWedgeRef.current) {
        hudActiveWedgeRef.current = hit;
        setActiveHudWedge(hit);
      }
      return;
    }
    if (gestureStartY.current === null || gestureStartX.current === null) return;
    if (
      Math.abs(e.clientY - gestureStartY.current) > 12 ||
      Math.abs(e.clientX - gestureStartX.current) > 12
    ) {
      if (longPressTimer.current) {
        clearTimeout(longPressTimer.current);
        longPressTimer.current = null;
      }
    }
  };

  const handleHomePointerUp = (e: React.PointerEvent<HTMLDivElement>) => {
    if (longPressTimer.current) {
      clearTimeout(longPressTimer.current);
      longPressTimer.current = null;
    }
    if (hudOpenRef.current) {
      const sliderRect = hudSlidersCardRef.current?.getBoundingClientRect();
      const overSliders =
        sliderRect != null &&
        e.clientX >= sliderRect.left &&
        e.clientX <= sliderRect.right &&
        e.clientY >= sliderRect.top &&
        e.clientY <= sliderRect.bottom;
      if (overSliders) {
        setActiveHudWedge(null);
        hudActiveWedgeRef.current = null;
        gestureStartY.current = null;
        gestureStartX.current = null;
        return;
      }
      const hit = hitTestHudClient(e.clientX, e.clientY);
      if (hit) executeHudWedge(hit);
      else closeHud();
      gestureStartY.current = null;
      gestureStartX.current = null;
      return;
    }
    if (gestureStartY.current === null || gestureStartX.current === null) return;
    const dy = e.clientY - gestureStartY.current;
    const dx = e.clientX - gestureStartX.current;
    gestureStartY.current = null;
    gestureStartX.current = null;
    if (Math.abs(dy) > Math.abs(dx) * 1.2 && Math.abs(dy) > 55) {
      if (dy < 0) {
        if (config.gestureSwipeUp === 'app_drawer') setScreen('drawer');
        else if (config.gestureSwipeUp === 'search') setScreen('search');
      } else {
        if (config.gestureSwipeDown === 'notifications') notify('Panel notifikasi diperluas (Swipe Down)');
        else if (config.gestureSwipeDown === 'search') setScreen('search');
      }
    }
  };

  const drawerAlpha = Math.max(0, Math.min(1, (100 - (config.drawerTransparency ?? 20)) / 100));
  const drawerBaseRgb =
    config.drawerBackground === 'putih'
      ? '248, 250, 252'
      : config.drawerBackground === 'hitam'
      ? '11, 15, 23'
      : config.drawerBackground === 'transparan'
      ? '15, 23, 42'
      : '17, 24, 39';
  const drawerBgStyle = config.drawerBackground === 'putih' ? 'text-slate-900' : 'text-white';
  const drawerBgInlineStyle: React.CSSProperties = {
    backgroundColor: `rgba(${drawerBaseRgb}, ${drawerAlpha})`,
    backdropFilter: config.drawerBackground === 'blur' ? 'blur(12px)' : undefined,
  };

  const dockBgStyle =
    config.dockBackground === 'none'
      ? 'bg-transparent'
      : config.dockBackground === 'rect'
      ? 'bg-black/40 rounded-md'
      : 'bg-black/40 rounded-3xl';

  const timeString = nowDate.toLocaleTimeString('id-ID', {
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  });
  const dateString = nowDate.toLocaleDateString('id-ID', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
  });

  const renderSearchBarPill = () => (
    <div className="px-3.5">
      <button
        onClick={() => setScreen('search')}
        className={`w-full h-11 px-3.5 flex items-center gap-2.5 text-left shadow-md transition-all ${
          config.searchBarStyle === 'pixel'
            ? 'bg-white/85 rounded-xl border border-black/10 text-slate-800'
            : 'bg-white/92 rounded-full text-slate-700'
        }`}
      >
        <Search className="w-4 h-4 shrink-0" style={{ color: accentHex }} />
        <span className="text-[12px] text-slate-500 flex-1 truncate">
          Cari app, activity, WA, youtube...
        </span>
        <span
          onClick={(e) => {
            e.stopPropagation();
            setSettingsCategory(null);
            setScreen('settings');
          }}
          className="p-1 rounded-full hover:bg-slate-200/70"
          title="Pengaturan"
        >
          <Settings className="w-4 h-4 text-slate-600" />
        </span>
      </button>
    </div>
  );

  const openFolder = folders.find((f) => f.id === openFolderId) || null;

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
          onClick={() => openHudAtClient()}
          className="px-2.5 py-1.5 rounded-lg bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] text-[#475569] dark:text-[#CBD5E1] hover:text-[#111827] dark:hover:text-white whitespace-nowrap flex items-center gap-1"
          title="Buka GTA 5 Radial HUD (long-press area kosong)"
        >
          <Sparkles className="w-3 h-3 text-[#2563EB]" />
          HUD
        </button>
        <button
          onClick={() => setShowQuickEditSheet(true)}
          className="px-2.5 py-1.5 rounded-lg bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] text-[#475569] dark:text-[#CBD5E1] hover:text-[#111827] dark:hover:text-white whitespace-nowrap flex items-center gap-1"
          title="Buka Edit Beranda Cepat (Slider Kecerahan, Volume, Mode Teks, Timer)"
        >
          <SlidersHorizontal className="w-3 h-3 text-[#2563EB]" />
          Cepat
        </button>
      </div>

      {/* Smartphone Frame */}
      <div className="relative w-[348px] h-[696px] rounded-[42px] bg-[#0F172A] p-[11px] shadow-2xl shadow-slate-900/25 border border-slate-700/60 select-none">
        <div ref={phoneScreenRef} className="relative w-full h-full rounded-[32px] overflow-hidden bg-slate-900">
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

          {flashlightOn && <div className="absolute inset-0 bg-white/35 pointer-events-none z-40" />}
          {config.quickBrightness < 100 && (
            <div
              className="absolute inset-0 bg-black pointer-events-none z-[45]"
              style={{ opacity: Math.min(0.65, Math.max(0, (100 - config.quickBrightness) * 0.008)) }}
            />
          )}
          {screenshotFlash && <div className="absolute inset-0 bg-white z-50 pointer-events-none" />}

          {/* Camera punch hole */}
          <div className="absolute top-2.5 left-1/2 -translate-x-1/2 w-2.5 h-2.5 rounded-full bg-black/80 z-30" />

          {/* CUSTOM ANDROID TOP STATUS BAR: Notif icons | Internet Speed | Battery % */}
          {config.showCustomStatusBar && (
            <div className="relative z-20 px-4 pt-2 pb-1 flex items-center justify-between text-[10.5px] font-medium text-white/95 drop-shadow">
              <div className="flex items-center gap-1.5">
                <span className="tabular-nums font-semibold">{timeString}</span>
                <div className="flex items-center gap-1 opacity-90" title="Notifikasi aktif">
                  <MessageCircle className="w-2.5 h-2.5 text-[#4ADE80]" />
                  <Mail className="w-2.5 h-2.5 text-[#F87171]" />
                  <Play className="w-2.5 h-2.5 text-[#FB7185]" />
                </div>
              </div>
              <div className="flex items-center gap-2">
                <span className="font-mono text-[10px] text-white/90 tabular-nums">{netSpeed}</span>
                {wifiOn && <Wifi className="w-3 h-3" />}
                {btOn && <Bluetooth className="w-3 h-3" />}
                <span className="flex items-center gap-0.5 tabular-nums font-semibold">
                  <BatteryCharging className="w-3 h-3 text-[#4ADE80]" />
                  {batteryPct}%
                </span>
              </div>
            </div>
          )}

          {/* HOME SCREEN */}
          {screen === 'home' && (
            <div
              className="relative z-10 h-[calc(100%-30px)] flex flex-col justify-between pt-1.5 pb-3"
              onContextMenu={(e) => {
                e.preventDefault();
                openHudAtClient(e.clientX, e.clientY);
              }}
              onPointerDown={handleHomePointerDown}
              onPointerMove={handleHomePointerMove}
              onPointerUp={handleHomePointerUp}
              onDoubleClick={(e) => {
                if ((e.target as HTMLElement).closest('button')) return;
                if (config.gestureDoubleTap === 'lock_screen') setLockedOverlay(true);
                else if (config.gestureDoubleTap === 'app_drawer') setScreen('drawer');
              }}
            >
              {/* Top Search Bar slot */}
              {config.searchBarPosition === 'top' && renderSearchBarPill()}

              {(config.lockLayout || config.focusMode || timerSecondsLeft > 0) && (
                <div className="mx-3.5 mt-1 flex items-center justify-center gap-1.5 flex-wrap">
                  {config.lockLayout && (
                    <button
                      onClick={() => {
                        onChangeConfig({ ...config, lockLayout: false });
                        notify('Tata letak dibuka kembali');
                      }}
                      className="px-2.5 py-0.5 rounded-full bg-slate-900/65 text-white/95 text-[10px] font-medium flex items-center gap-1 border border-white/25"
                      title="Ketuk untuk membuka kunci tata letak"
                    >
                      <Lock className="w-2.5 h-2.5" />
                      <span>Terkunci</span>
                    </button>
                  )}
                  {config.focusMode && (
                    <button
                      onClick={() => {
                        onChangeConfig({ ...config, focusMode: false });
                        notify('Mode Fokus dimatikan');
                      }}
                      className="px-2.5 py-0.5 rounded-full bg-[#16A34A]/80 text-white text-[10px] font-medium flex items-center gap-1 border border-white/25"
                      title="Ketuk untuk mematikan Mode Fokus"
                    >
                      <Sparkles className="w-2.5 h-2.5" />
                      <span>Mode Fokus</span>
                    </button>
                  )}
                  {timerSecondsLeft > 0 && (
                    <button
                      onClick={() => setShowQuickEditSheet(true)}
                      className="px-2.5 py-0.5 rounded-full bg-[#2563EB]/85 text-white text-[10px] font-semibold flex items-center gap-1 border border-white/25 tabular-nums"
                      title="Ketuk untuk kelola timer"
                    >
                      <Clock className="w-2.5 h-2.5" />
                      <span>{formatTimer(timerSecondsLeft)}</span>
                    </button>
                  )}
                </div>
              )}

              {/* Widget-Style Draggable & Resizable Clock + Date */}
              <div
                className={`relative mx-3.5 mt-1.5 px-3.5 py-2.5 min-h-[56px] rounded-xl flex items-baseline gap-2.5 w-fit max-w-[calc(100%-28px)] touch-none transition-colors ${
                  clockEditMode
                    ? 'bg-slate-950/65 border-2 shadow-xl'
                    : 'bg-transparent border border-transparent hover:border-white/25'
                } ${
                  config.homeClockDraggable && !config.lockLayout ? 'cursor-grab active:cursor-grabbing' : 'cursor-pointer'
                }`}
                style={{
                  transform: `translate(${config.homeClockOffsetX}px, ${config.homeClockOffsetY}px)`,
                  borderColor: clockEditMode ? accentHex : undefined,
                }}
                onPointerDown={(e) => {
                  e.stopPropagation();
                  if (longPressTimer.current) {
                    clearTimeout(longPressTimer.current);
                    longPressTimer.current = null;
                  }
                  if (clockHoldTimerRef.current) {
                    clearTimeout(clockHoldTimerRef.current);
                  }
                  clockDragRef.current = {
                    startX: e.clientX,
                    startY: e.clientY,
                    origX: config.homeClockOffsetX,
                    origY: config.homeClockOffsetY,
                    moved: false,
                  };
                  if (config.homeClockDraggable && !config.lockLayout) {
                    clockHoldTimerRef.current = setTimeout(() => {
                      setClockEditMode(true);
                    }, 220);
                  }
                  (e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
                }}
                onPointerMove={(e) => {
                  const st = clockDragRef.current;
                  if (!st || !config.homeClockDraggable || config.lockLayout) return;
                  const dx = e.clientX - st.startX;
                  const dy = e.clientY - st.startY;
                  if (Math.hypot(dx, dy) > 6) {
                    st.moved = true;
                    if (clockHoldTimerRef.current) {
                      clearTimeout(clockHoldTimerRef.current);
                      clockHoldTimerRef.current = null;
                    }
                    if (!clockEditMode) setClockEditMode(true);
                  }
                  if (st.moved) {
                    const nextX = Math.max(-24, Math.min(180, Math.round(st.origX + dx)));
                    const nextY = Math.max(-16, Math.min(360, Math.round(st.origY + dy)));
                    onChangeConfig({ ...config, homeClockOffsetX: nextX, homeClockOffsetY: nextY });
                  }
                }}
                onPointerUp={(e) => {
                  e.stopPropagation();
                  if (clockHoldTimerRef.current) {
                    clearTimeout(clockHoldTimerRef.current);
                    clockHoldTimerRef.current = null;
                  }
                  const wasMoved = clockDragRef.current?.moved ?? false;
                  clockDragRef.current = null;
                  if (!wasMoved && !clockEditMode) {
                    notify('Membuka aplikasi Jam Android...');
                  }
                }}
                onPointerCancel={() => {
                  if (clockHoldTimerRef.current) {
                    clearTimeout(clockHoldTimerRef.current);
                    clockHoldTimerRef.current = null;
                  }
                  clockDragRef.current = null;
                }}
                onContextMenu={(e) => {
                  e.preventDefault();
                  e.stopPropagation();
                  if (config.lockLayout) {
                    notify('Tata letak sedang terkunci');
                    return;
                  }
                  setClockEditMode(true);
                }}
                title="Ketuk untuk buka Jam · Tahan pada tulisan/area jam untuk geser & resize (tidak buka HUD)"
              >
                <span
                  className="leading-none font-light text-white tracking-tight tabular-nums icon-label-shadow select-none"
                  style={{ fontSize: `${clockSizePx}px` }}
                >
                  {timeString}
                </span>
                <span
                  className="text-white/95 truncate icon-label-shadow select-none"
                  style={{ fontSize: `${dateSizePx}px` }}
                >
                  {dateString}
                </span>

                {clockEditMode && !config.lockLayout && (
                  <>
                    <div
                      className="absolute -top-3 left-2 px-1.5 py-0.5 rounded-full text-[8.5px] font-bold text-white shadow select-none"
                      style={{ backgroundColor: accentHex }}
                    >
                      ≡ Geser
                    </div>
                    <button
                      type="button"
                      onPointerDown={(e) => e.stopPropagation()}
                      onClick={(e) => {
                        e.stopPropagation();
                        setClockEditMode(false);
                      }}
                      className="absolute -top-3 right-2 w-5 h-5 rounded-full bg-emerald-600 text-white text-[10px] font-bold flex items-center justify-center shadow"
                      title="Selesai atur jam"
                    >
                      ✓
                    </button>
                    <div
                      onPointerDown={(e) => {
                        e.stopPropagation();
                        clockResizeRef.current = {
                          startX: e.clientX,
                          startY: e.clientY,
                          origClock: clockSizePx,
                          origDate: dateSizePx,
                        };
                        (e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
                      }}
                      onPointerMove={(e) => {
                        e.stopPropagation();
                        const st = clockResizeRef.current;
                        if (!st) return;
                        const delta = Math.round(((e.clientX - st.startX) + (e.clientY - st.startY)) * 0.22);
                        const nextClock = Math.max(18, Math.min(56, st.origClock + delta));
                        const nextDate = Math.max(9, Math.min(22, st.origDate + Math.round(delta * 0.35)));
                        setClockSizePx(nextClock);
                        setDateSizePx(nextDate);
                        onChangeConfig({ ...config, homeClockSize: nextClock, homeDateSize: nextDate });
                      }}
                      onPointerUp={(e) => {
                        e.stopPropagation();
                        clockResizeRef.current = null;
                      }}
                      className="absolute -bottom-2 -right-2 w-5 h-5 rounded-md text-white text-[10px] font-bold flex items-center justify-center shadow cursor-nwse-resize"
                      style={{ backgroundColor: accentHex }}
                      title="Tarik untuk resize jam & tanggal"
                    >
                      ◢
                    </div>
                  </>
                )}
              </div>

              {/* Desktop App & Folder Snap-to-Grid */}
              <div
                className="flex-1 px-3 py-1 grid content-start gap-1"
                style={{
                  gridTemplateColumns: `repeat(${desktopCols}, minmax(0, 1fr))`,
                }}
              >
                {currentPageCells.map((item) => {
                  if (item.kind === 'empty') {
                    const isOver = dragOverTarget === `slot_${item.slot}`;
                    return (
                      <div
                        key={`slot_${item.slot}`}
                        onDragOver={(e) => {
                          e.preventDefault();
                          if (config.snapToGrid && draggedPkg) setDragOverTarget(`slot_${item.slot}`);
                        }}
                        onDragLeave={() => setDragOverTarget(null)}
                        onDrop={(e) => {
                          e.preventDefault();
                          const src = e.dataTransfer.getData('text/plain') || draggedPkg;
                          if (src && config.snapToGrid) {
                            moveItemToSlot(src, item.slot);
                            notify(`Snap ke grid #${item.slot + 1}`);
                          }
                          setDraggedPkg(null);
                          setDragOverTarget(null);
                        }}
                        className={`h-[64px] rounded-xl transition-colors ${
                          isOver ? 'bg-white/20 border border-dashed border-[#38BDF8]' : ''
                        }`}
                      />
                    );
                  }

                  if (item.kind === 'folder') {
                    const isOver = dragOverTarget === item.folder.id;
                    return (
                      <button
                        key={item.folder.id}
                        draggable={!config.lockLayout}
                        onDragStart={(e) => {
                          if (config.lockLayout) return;
                          setDraggedPkg(item.folder.id);
                          e.dataTransfer.setData('text/plain', item.folder.id);
                        }}
                        onDragEnd={() => {
                          setDraggedPkg(null);
                          setDragOverTarget(null);
                        }}
                        onClick={() => openFolderDialog(item.folder)}
                        onContextMenu={(e) => {
                          e.preventDefault();
                          e.stopPropagation();
                          setFolderNameDraft(item.folder.name);
                          setFolderMenuId(item.folder.id);
                        }}
                        onDragOver={(e) => {
                          e.preventDefault();
                          setDragOverTarget(item.folder.id);
                        }}
                        onDragLeave={() => setDragOverTarget(null)}
                        onDrop={(e) => {
                          e.preventDefault();
                          const src = e.dataTransfer.getData('text/plain') || draggedPkg;
                          if (src) mergeAppsIntoFolder(src, item.folder.id);
                          setDraggedPkg(null);
                          setDragOverTarget(null);
                        }}
                        className="group h-[68px] flex flex-col items-center justify-center gap-1 focus:outline-none"
                        title="Ketuk untuk buka, klik kanan untuk edit/ubah nama folder"
                      >
                        {config.ultraMinimalMode ? (
                          renderMonogramBox(item.folder.name, Math.min(scaledPx, 48), {
                            isFolder: true,
                            className: isOver ? 'ring-2 ring-[#38BDF8]' : '',
                            badge: renderGreenBadge(
                              item.apps.reduce((sum, fa) => sum + (unreadBadges[fa.packageName] || 0), 0)
                            ),
                          })
                        ) : (
                          <div
                            className={`relative grid grid-cols-2 gap-1 p-1.5 rounded-2xl bg-slate-900/65 border border-white/35 ${
                              isOver ? 'ring-2 ring-[#38BDF8]' : ''
                            }`}
                            style={{
                              width: Math.min(scaledPx, 48),
                              height: Math.min(scaledPx, 48),
                            }}
                          >
                            {item.apps.slice(0, 4).map((fa) => (
                              <div
                                key={fa.packageName}
                                className="rounded-md flex items-center justify-center"
                                style={{ backgroundColor: fa.color }}
                              >
                                {renderAppIcon(fa.iconKey, 'w-2.5 h-2.5')}
                              </div>
                            ))}
                            {renderGreenBadge(
                              item.apps.reduce((sum, fa) => sum + (unreadBadges[fa.packageName] || 0), 0)
                            )}
                          </div>
                        )}
                        {config.showLabels && (
                          <span
                            className={`text-[10px] leading-tight truncate max-w-full px-0.5 ${
                              currentWallpaper.isDark
                                ? 'text-white icon-label-shadow'
                                : 'text-slate-900 font-medium icon-label-light-shadow'
                            }`}
                          >
                            {item.folder.name}
                          </span>
                        )}
                      </button>
                    );
                  }

                  if (item.kind === 'shortcut') {
                    const sc = item.shortcut;
                    return (
                      <button
                        key={sc.id}
                        onClick={() => notify(`Meluncurkan ${sc.label} (${getShortClass(sc.packageName, sc.activityName)})`)}
                        onContextMenu={(e) => {
                          e.preventDefault();
                          e.stopPropagation();
                          setPinnedShortcuts((prev) => prev.filter((x) => x.id !== sc.id));
                          setHomePlacements((prev) => { const n = { ...prev }; delete n[sc.id]; return n; });
                          notify(`Pintasan ${sc.label} dihapus`);
                        }}
                        className="group h-[64px] flex flex-col items-center justify-center gap-1 focus:outline-none"
                        title={`${sc.packageName} · klik kanan hapus`}
                      >
                        {config.ultraMinimalMode ? (
                          renderMonogramBox(sc.label, Math.min(scaledPx, 48), {
                            className: 'group-active:scale-95 transition-transform',
                          })
                        ) : (
                          <div
                            className={`${iconRadiusClass} bg-[#4F46E5] flex items-center justify-center shadow-md group-active:scale-95 transition-transform`}
                            style={{ width: Math.min(scaledPx, 48), height: Math.min(scaledPx, 48) }}
                          >
                            <Layers className="w-5 h-5 text-white" />
                          </div>
                        )}
                        {config.showLabels && (
                          <span className={`text-[10px] leading-tight truncate max-w-full px-0.5 ${currentWallpaper.isDark ? 'text-white icon-label-shadow' : 'text-slate-900 font-medium icon-label-light-shadow'}`}>
                            {sc.label}
                          </span>
                        )}
                      </button>
                    );
                  }

                  const app = item.app;
                  const isOver = dragOverTarget === app.packageName;
                  return (
                    <button
                      key={app.packageName}
                      draggable={!config.lockLayout}
                      onDragStart={(e) => {
                        if (config.lockLayout) return;
                        setDraggedPkg(app.packageName);
                        e.dataTransfer.setData('text/plain', app.packageName);
                      }}
                      onDragEnd={() => {
                        setDraggedPkg(null);
                        setDragOverTarget(null);
                      }}
                      onDragOver={(e) => {
                        if (config.lockLayout) return;
                        e.preventDefault();
                        if (draggedPkg !== app.packageName) setDragOverTarget(app.packageName);
                      }}
                      onDragLeave={() => setDragOverTarget(null)}
                      onDrop={(e) => {
                        e.preventDefault();
                        if (config.lockLayout) {
                          notify('Tata letak sedang terkunci');
                          return;
                        }
                        const src = e.dataTransfer.getData('text/plain') || draggedPkg;
                        if (src && src !== app.packageName) {
                          mergeAppsIntoFolder(src, app.packageName);
                        }
                        setDraggedPkg(null);
                        setDragOverTarget(null);
                      }}
                      onClick={() => trackAndOpenApp(app)}
                      onContextMenu={(e) => {
                        e.preventDefault();
                        e.stopPropagation();
                        openAppHud(app, e.clientX, e.clientY);
                      }}
                      className="group h-[64px] flex flex-col items-center justify-center gap-1 focus:outline-none cursor-grab active:cursor-grabbing"
                      title="Drag ke kotak kosong (Snap) atau ke ikon lain (Folder) · Klik kanan: Menu HUD"
                    >
                      {config.ultraMinimalMode ? (
                        renderMonogramBox(app.label, Math.min(scaledPx, 48), {
                          className: isOver ? 'ring-2 ring-[#38BDF8]' : '',
                          badge: renderGreenBadge(unreadBadges[app.packageName] || 0),
                        })
                      ) : (
                        <div
                          className={`relative ${iconRadiusClass} flex items-center justify-center shadow-md ${
                            isOver ? 'ring-2 ring-[#38BDF8]' : ''
                          }`}
                          style={{
                            backgroundColor: app.color,
                            width: Math.min(scaledPx, 48),
                            height: Math.min(scaledPx, 48),
                          }}
                        >
                          {renderAppIcon(app.iconKey)}
                          {renderGreenBadge(unreadBadges[app.packageName] || 0)}
                        </div>
                      )}
                      {config.showLabels && (
                        <span
                          className={`text-[10px] leading-tight truncate max-w-full px-0.5 ${
                            currentWallpaper.isDark
                              ? 'text-white icon-label-shadow'
                              : 'text-slate-900 font-medium icon-label-light-shadow'
                          }`}
                        >
                          {app.label}
                        </span>
                      )}
                    </button>
                  );
                })}
              </div>

              {/* Draggable & Resizable Placed Widgets on Home */}
              {placedWidgets.map((w) => (
                <div
                  key={w.id}
                  onPointerDown={(e) => {
                    e.stopPropagation();
                    if ((e.target as HTMLElement).closest('button')) return;
                    if (config.lockLayout) {
                      notify('Tata letak terkunci — widget tidak bisa dipindah');
                      return;
                    }
                    widgetDragRef.current = {
                      id: w.id,
                      mode: 'move',
                      startX: e.clientX,
                      startY: e.clientY,
                      origX: w.x,
                      origY: w.y,
                      origW: w.width,
                      origH: w.height,
                    };
                    (e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
                  }}
                  onPointerMove={(e) => {
                    const st = widgetDragRef.current;
                    if (!st || st.id !== w.id) return;
                    e.stopPropagation();
                    const dx = e.clientX - st.startX;
                    const dy = e.clientY - st.startY;
                    if (st.mode === 'move') {
                      const nextX = Math.max(8, Math.min(318 - st.origW, Math.round(st.origX + dx)));
                      const nextY = Math.max(46, Math.min(545 - st.origH, Math.round(st.origY + dy)));
                      setPlacedWidgets((prev) =>
                        prev.map((item) => (item.id === w.id ? { ...item, x: nextX, y: nextY } : item))
                      );
                    } else {
                      const nextW = Math.max(115, Math.min(318 - st.origX, Math.round(st.origW + dx)));
                      const nextH = Math.max(58, Math.min(260, Math.round(st.origH + dy)));
                      setPlacedWidgets((prev) =>
                        prev.map((item) => (item.id === w.id ? { ...item, width: nextW, height: nextH } : item))
                      );
                    }
                  }}
                  onPointerUp={(e) => {
                    if (widgetDragRef.current?.id === w.id) {
                      e.stopPropagation();
                      widgetDragRef.current = null;
                    }
                  }}
                  onPointerCancel={() => {
                    if (widgetDragRef.current?.id === w.id) widgetDragRef.current = null;
                  }}
                  onLostPointerCapture={() => {
                    if (widgetDragRef.current?.id === w.id) widgetDragRef.current = null;
                  }}
                  style={{
                    left: `${w.x}px`,
                    top: `${w.y}px`,
                    width: `${w.width}px`,
                    height: `${w.height}px`,
                  }}
                  className={`absolute z-20 rounded-2xl bg-slate-900/65 backdrop-blur-md border border-white/25 text-white p-2.5 shadow-lg flex flex-col justify-between overflow-hidden select-none touch-none ${
                    config.lockLayout ? 'cursor-default' : 'cursor-move'
                  }`}
                  title={config.lockLayout ? 'Terkunci' : 'Geser untuk pindah · Tarik sudut kanan bawah untuk resize'}
                >
                  <div className="flex items-center justify-between gap-1">
                    <span className="text-[10px] font-semibold tracking-wide text-white/80 truncate flex items-center gap-1">
                      <GripHorizontal className="w-3 h-3 text-white/55 shrink-0" />
                      {w.title}
                    </span>
                    <button
                      onClick={(e) => {
                        e.stopPropagation();
                        if (config.lockLayout) {
                          notify('Buka kunci tata letak untuk menghapus widget');
                          return;
                        }
                        setPlacedWidgets((prev) => prev.filter((item) => item.id !== w.id));
                        notify(`Widget ${w.title} dihapus`);
                      }}
                      className="p-0.5 rounded-full hover:bg-white/20 text-white/75"
                      title="Hapus widget"
                    >
                      <X className="w-3 h-3" />
                    </button>
                  </div>

                  <div className="flex-1 flex flex-col justify-center min-h-0">
                    {w.title.toLowerCase().includes('jam') || w.title.toLowerCase().includes('clock') ? (
                      <div className="leading-tight">
                        <div className="text-xl font-light tabular-nums">{timeString}</div>
                        <div className="text-[9.5px] text-white/75 truncate">{dateString}</div>
                      </div>
                    ) : w.title.toLowerCase().includes('catatan') || w.title.toLowerCase().includes('note') ? (
                      <div className="text-[10px] text-white/85 line-clamp-3 leading-snug">
                        {quickNote.trim() || 'Belum ada catatan. Buka Edit Cepat untuk menulis.'}
                      </div>
                    ) : w.title.toLowerCase().includes('musik') || w.title.toLowerCase().includes('music') ? (
                      <div className="flex items-center gap-2">
                        <div className="w-7 h-7 rounded-lg bg-[#E11D48] flex items-center justify-center shrink-0">
                          <Music className="w-3.5 h-3.5 text-white" />
                        </div>
                        <div className="min-w-0">
                          <div className="text-[10.5px] font-semibold truncate">Putar Musik</div>
                          <div className="text-[9px] text-white/65 truncate">{w.source}</div>
                        </div>
                      </div>
                    ) : (
                      <div className="text-[10px] text-white/85 leading-snug line-clamp-2">
                        {w.source} · {Math.round(w.width)}×{Math.round(w.height)}px
                      </div>
                    )}
                  </div>

                  {!config.lockLayout && (
                    <div
                      onPointerDown={(e) => {
                        e.stopPropagation();
                        widgetDragRef.current = {
                          id: w.id,
                          mode: 'resize',
                          startX: e.clientX,
                          startY: e.clientY,
                          origX: w.x,
                          origY: w.y,
                          origW: w.width,
                          origH: w.height,
                        };
                        (e.currentTarget.parentElement as HTMLElement)?.setPointerCapture(e.pointerId);
                      }}
                      className="absolute bottom-0 right-0 w-6 h-6 cursor-se-resize flex items-end justify-end p-1 touch-none"
                      title="Tarik untuk mengubah ukuran widget"
                    >
                      <span className="block w-2.5 h-2.5 border-r-2 border-b-2 border-white/85 rounded-br-sm" />
                    </div>
                  )}
                </div>
              ))}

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
                  className="p-0.5 text-white/85 hover:text-white transition-colors"
                  title="Buka App Drawer (atau swipe up)"
                >
                  <ChevronUp className="w-4 h-4" />
                </button>
              </div>

              {/* Bottom Search Bar slot (above Dock) */}
              {config.searchBarPosition === 'bottom' && (
                <div className="mb-1.5">{renderSearchBarPill()}</div>
              )}

              {/* Transparent Dock (max 7 icons with auto-scaling size!) */}
              {config.dockEnabled && (
                <div className="px-3">
                  <div className={`px-2 py-2 flex items-center justify-around gap-1 overflow-hidden ${dockBgStyle}`}>
                    {dockApps.map((app) => {
                      const modeTextSize = Math.min(26, Math.max(12, config.textModeFontSize ?? 17));
                      const dockLabelSize = Math.min(12, Math.max(8, modeTextSize * 0.56));
                      const monoSize = config.ultraMinimalMode
                        ? Math.max(28, Math.round(dockAutoIconSize * 0.86))
                        : dockAutoIconSize;
                      return (
                        <button
                          key={app.packageName}
                          draggable={config.dockDraggable && !config.lockLayout}
                          onDragStart={(e) => {
                            if (!config.dockDraggable || config.lockLayout) return;
                            setDraggedDockPkg(app.packageName);
                            e.dataTransfer.setData('text/dock', app.packageName);
                          }}
                          onDragOver={(e) => {
                            if (config.dockDraggable && !config.lockLayout && draggedDockPkg) e.preventDefault();
                          }}
                          onDrop={(e) => {
                            e.preventDefault();
                            const src = e.dataTransfer.getData('text/dock') || draggedDockPkg;
                            if (src && src !== app.packageName && config.dockDraggable && !config.lockLayout) {
                              setDockPkgs((prev) => {
                                const next = [...prev];
                                const fromIdx = next.indexOf(src);
                                const toIdx = next.indexOf(app.packageName);
                                if (fromIdx === -1 || toIdx === -1) return prev;
                                next.splice(fromIdx, 1);
                                next.splice(toIdx, 0, src);
                                return next;
                              });
                              notify('Urutan Dock diperbarui');
                            }
                            setDraggedDockPkg(null);
                          }}
                          onDragEnd={() => setDraggedDockPkg(null)}
                          onClick={() => trackAndOpenApp(app)}
                          onContextMenu={(e) => {
                            e.preventDefault();
                            e.stopPropagation();
                            openAppHud(app, e.clientX, e.clientY);
                          }}
                          className={`${
                            config.ultraMinimalMode
                              ? 'flex-1 min-w-0 flex flex-col items-center justify-center gap-0.5'
                              : 'shrink-0 flex items-center justify-center'
                          } ${
                            config.dockDraggable && !config.lockLayout ? 'cursor-grab active:cursor-grabbing' : ''
                          }`}
                          title={`${app.label} (${dockApps.length}/7)${config.lockLayout ? ' · Terkunci' : config.dockDraggable ? ' · Drag untuk urutkan' : ''}`}
                        >
                          {config.ultraMinimalMode ? (
                            <>
                              {renderMonogramBox(app.label, monoSize, {
                                badge: renderGreenBadge(unreadBadges[app.packageName] || 0),
                              })}
                              <span
                                className="w-full text-center text-white font-medium truncate leading-tight drop-shadow"
                                style={{ fontSize: `${dockLabelSize}px` }}
                              >
                                {app.label}
                              </span>
                            </>
                          ) : (
                            <div
                              className={`relative ${iconRadiusClass} flex items-center justify-center shadow`}
                              style={{
                                backgroundColor: app.color,
                                width: dockAutoIconSize,
                                height: dockAutoIconSize,
                              }}
                            >
                              {renderAppIcon(app.iconKey, dockSlotCount >= 7 ? 'w-4 h-4' : 'w-5 h-5')}
                              {renderGreenBadge(unreadBadges[app.packageName] || 0)}
                            </div>
                          )}
                        </button>
                      );
                    })}
                    {dockApps.length < 7 && (
                      <button
                        onClick={() => setShowPinDockPicker(true)}
                        className={`${
                          config.ultraMinimalMode
                            ? 'flex-1 min-w-0 flex flex-col items-center justify-center gap-0.5'
                            : 'shrink-0 flex items-center justify-center'
                        } text-white transition-colors`}
                        title={`Pin aplikasi ke Dock (${dockApps.length}/7)`}
                      >
                        <div
                          className="rounded-xl bg-white/15 hover:bg-white/25 flex items-center justify-center"
                          style={{
                            width: Math.max(26, Math.round(dockAutoIconSize * (config.ultraMinimalMode ? 0.86 : 1)) - 4),
                            height: Math.max(26, Math.round(dockAutoIconSize * (config.ultraMinimalMode ? 0.86 : 1)) - 4),
                          }}
                        >
                          <Plus className="w-4 h-4" />
                        </div>
                        {config.ultraMinimalMode && (
                          <span
                            className="w-full text-center text-white/75 font-medium truncate leading-tight"
                            style={{ fontSize: `${Math.min(12, Math.max(8, (config.textModeFontSize ?? 17) * 0.56))}px` }}
                          >
                            Tambah
                          </span>
                        )}
                      </button>
                    )}
                  </div>
                </div>
              )}
            </div>
          )}

          {/* GTA 5-STYLE RADIAL HUD (Home + App Long-Press + Contextual Brightness/Volume Sliders) */}
          {showRadialHud && (() => {
            const activeWedges = getActiveHudWedges();
            const hudScale = Math.min(1.3, Math.max(0.7, (config.hudSize ?? 100) / 100));
            const useAccentHud = (config.hudColorMode || 'random') === 'accent';
            const wheelSize = Math.round(236 * hudScale);
            const half = wheelSize / 2;
            const clampedX = hudAnchor ? Math.min(Math.max(hudAnchor.x, half + 10), 326 - half - 10) : 163;
            const clampedY = hudAnchor ? Math.min(Math.max(hudAnchor.y, half + 32), 674 - half - 32) : 337;
            const showSlidersAbove = clampedY >= 337;
            const sliderTop = showSlidersAbove
              ? Math.max(30, clampedY - half - 134)
              : Math.min(502, clampedY + half + 12);
            return (
              <div
                className="absolute inset-0 z-40 bg-[#070B14]/78 backdrop-blur-sm"
                onClick={closeHud}
              >
                {!hudActionApp && (
                  <div
                    ref={hudSlidersCardRef}
                    style={{ top: sliderTop }}
                    className="absolute left-5 right-5 rounded-2xl bg-[#0F172A]/95 border border-white/20 px-3.5 py-2.5 shadow-2xl space-y-2 text-white"
                    onClick={(e) => e.stopPropagation()}
                    onPointerDown={(e) => e.stopPropagation()}
                  >
                    <div className="flex items-center gap-2 text-[10.5px]">
                      <Sun className="w-3.5 h-3.5 text-[#FBBF24] shrink-0" />
                      <input
                        type="range"
                        min={10}
                        max={100}
                        value={hudBrightness}
                        onChange={(e) => setHudBrightness(Number(e.target.value))}
                        className="flex-1 h-1.5"
                        style={{ accentColor: accentHex }}
                      />
                      <span className="w-8 text-right tabular-nums text-slate-300">{hudBrightness}%</span>
                    </div>
                    <div className="flex items-center gap-2 text-[10.5px]">
                      <Volume2 className="w-3.5 h-3.5 shrink-0" style={{ color: accentHex }} />
                      <input
                        type="range"
                        min={0}
                        max={100}
                        value={hudVolume}
                        onChange={(e) => setHudVolume(Number(e.target.value))}
                        className="flex-1 h-1.5"
                        style={{ accentColor: accentHex }}
                      />
                      <span className="w-8 text-right tabular-nums text-slate-300">{hudVolume}%</span>
                    </div>
                    <div className="grid grid-cols-3 gap-1.5 pt-0.5">
                      <button
                        type="button"
                        onClick={() => handleQuickSysToggle('wifi')}
                        className="py-1.5 rounded-lg text-[10px] font-semibold flex items-center justify-center gap-1 border transition-colors"
                        style={{
                          backgroundColor: wifiOn ? `${accentHex}CC` : 'rgba(30,41,59,0.75)',
                          borderColor: wifiOn ? accentHex : 'rgba(255,255,255,0.2)',
                          color: wifiOn ? '#FFFFFF' : '#CBD5E1',
                        }}
                      >
                        <Wifi className="w-3 h-3" />
                        <span>{wifiOn ? 'ON' : 'OFF'}</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => handleQuickSysToggle('bluetooth')}
                        className="py-1.5 rounded-lg text-[10px] font-semibold flex items-center justify-center gap-1 border transition-colors"
                        style={{
                          backgroundColor: btOn ? `${accentHex}CC` : 'rgba(30,41,59,0.75)',
                          borderColor: btOn ? accentHex : 'rgba(255,255,255,0.2)',
                          color: btOn ? '#FFFFFF' : '#CBD5E1',
                        }}
                      >
                        <Bluetooth className="w-3 h-3" />
                        <span>{btOn ? 'ON' : 'OFF'}</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => handleQuickSysToggle('location')}
                        className="py-1.5 rounded-lg text-[10px] font-semibold flex items-center justify-center gap-1 border transition-colors"
                        style={{
                          backgroundColor: locationOn ? `${accentHex}CC` : 'rgba(30,41,59,0.75)',
                          borderColor: locationOn ? accentHex : 'rgba(255,255,255,0.2)',
                          color: locationOn ? '#FFFFFF' : '#CBD5E1',
                        }}
                      >
                        <MapPin className="w-3 h-3" />
                        <span>{locationOn ? 'ON' : 'OFF'}</span>
                      </button>
                    </div>
                  </div>
                )}
                <div
                  style={{ left: clampedX - half, top: clampedY - half, width: wheelSize, height: wheelSize }}
                  className="absolute"
                  onClick={(e) => e.stopPropagation()}
                >
                  <svg viewBox="0 0 300 300" className="w-full h-full drop-shadow-2xl">
                    {activeWedges.map((wedge, idx) => {
                      const sweep = 360 / activeWedges.length;
                      const start = idx * sweep - sweep / 2;
                      const end = start + sweep - 2;
                      const mid = (start + end) / 2;
                      const labelPos = polarToCartesian(150, 150, 96, mid);
                      const isActive = activeHudWedge === wedge.id;
                      return (
                        <g
                          key={wedge.id}
                          className="cursor-pointer transition-opacity"
                          onMouseEnter={() => setActiveHudWedge(wedge.id)}
                          onPointerEnter={() => setActiveHudWedge(wedge.id)}
                          onClick={() => executeHudWedge(wedge.id)}
                        >
                          <path
                            d={describeArcSlice(150, 150, 56, 134, start, end)}
                            fill={
                              isActive
                                ? useAccentHud
                                  ? accentHex
                                  : wedge.color
                                : useAccentHud
                                  ? `${accentHex}2A`
                                  : 'rgba(30, 41, 59, 0.9)'
                            }
                            stroke={useAccentHud ? `${accentHex}99` : 'rgba(255,255,255,0.24)'}
                            strokeWidth={isActive ? 2.2 : 1.5}
                          />
                          <text
                            x={labelPos.x}
                            y={labelPos.y}
                            textAnchor="middle"
                            dominantBaseline="middle"
                            fill={isActive ? '#0B0F17' : '#FFFFFF'}
                            fontSize={10.5}
                            fontWeight={700}
                          >
                            {wedge.label}
                          </text>
                        </g>
                      );
                    })}
                    <circle
                      cx={150}
                      cy={150}
                      r={52}
                      fill="rgba(15, 23, 42, 0.96)"
                      stroke={useAccentHud ? `${accentHex}B3` : 'rgba(255,255,255,0.26)'}
                      strokeWidth={1.8}
                      className="cursor-pointer"
                      onClick={closeHud}
                    />
                    <text x={150} y={144} textAnchor="middle" fill="#FFFFFF" fontSize={11.5} fontWeight={800}>
                      {activeWedges.find((w) => w.id === activeHudWedge)?.label || (hudActionApp ? hudActionApp.label.slice(0, 11) : 'HUD MENU')}
                    </text>
                    <text x={150} y={162} textAnchor="middle" fill="#94A3B8" fontSize={9}>
                      {activeWedges.find((w) => w.id === activeHudWedge)?.subtitle || (hudActionApp ? 'Pilih Aksi' : 'Pilih Opsi')}
                    </text>
                  </svg>
                </div>
                <div
                  className="absolute bottom-6 inset-x-0 flex flex-col items-center gap-2"
                  onClick={(e) => e.stopPropagation()}
                >
                  {!hudActionApp && (
                    <button
                      onClick={() => {
                        closeHud();
                        setShowQuickEditSheet(true);
                      }}
                      className="px-3.5 py-1.5 rounded-full bg-white/95 text-[#0F172A] text-[11px] font-semibold shadow-lg flex items-center gap-1.5 hover:bg-white transition-colors"
                    >
                      <SlidersHorizontal className="w-3.5 h-3.5" style={{ color: accentHex }} />
                      <span>Edit Beranda Cepat</span>
                    </button>
                  )}
                  <div className="text-[10.5px] text-slate-300 pointer-events-none text-center px-3">
                    {hudActionApp ? `Menu HUD · ${hudActionApp.label}` : 'Lepas di opsi/slider • Ketuk luar untuk tutup'}
                  </div>
                </div>
              </div>
            );
          })()}

          {/* APP DRAWER (hides Home icons while open, swipe down returns to Home) */}
          {screen === 'drawer' && (
            <div
              className={`absolute inset-0 z-20 pt-9 pb-7 flex flex-col ${drawerBgStyle}`}
              style={drawerBgInlineStyle}
              onPointerDown={(e) => {
                const atTop = !drawerScrollRef.current || drawerScrollRef.current.scrollTop <= 0;
                if (atTop) drawerSwipeStartY.current = e.clientY;
                else drawerSwipeStartY.current = null;
              }}
              onPointerUp={(e) => {
                if (drawerSwipeStartY.current !== null && e.clientY - drawerSwipeStartY.current > 70) {
                  setScreen('home');
                }
                drawerSwipeStartY.current = null;
              }}
            >
              <button
                onClick={() => setScreen('home')}
                className="mx-auto w-10 h-1 rounded-full bg-current/30 mb-3"
                aria-label="Tutup App Drawer (atau swipe ke bawah)"
                title="Ketuk atau swipe ke bawah untuk kembali ke Home"
              />

              {config.drawerSearchBar && config.drawerSearchBarPosition === 'top' && (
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

              {drawerTab === 'APPS' && config.autoOrganizeFolders && !config.ultraMinimalMode && (
                <div className="px-3 pb-1.5 flex items-center gap-1.5 overflow-x-auto no-scrollbar">
                  {APP_CATEGORIES.map((cat) => (
                    <button
                      key={cat}
                      onClick={() => setDrawerCategory(cat)}
                      className={`px-2.5 py-1 text-[10.5px] font-medium rounded-full whitespace-nowrap shrink-0 transition-colors ${
                        drawerCategory === cat
                          ? 'bg-[#2563EB] text-white'
                          : 'bg-current/10 opacity-80 hover:opacity-100'
                      }`}
                    >
                      {cat}
                    </button>
                  ))}
                  <button
                    onClick={() => setShowCategoryEditorModal(true)}
                    className="px-2 py-1 text-[10px] font-semibold rounded-full border border-current/25 whitespace-nowrap shrink-0 opacity-80 hover:opacity-100"
                  >
                    Edit
                  </button>
                </div>
              )}

              <div className="relative flex-1 min-h-0 flex">
                <div
                  ref={drawerScrollRef}
                  className={`flex-1 overflow-y-auto thin-scroll px-3 py-2 ${
                    drawerTab === 'APPS' && config.drawerStyle !== 'horizontal' ? 'pr-6' : ''
                  }`}
                >
                  {drawerTab === 'APPS' ? (
                    config.ultraMinimalMode ? (
                      <div className="divide-y divide-current/10">
                        {drawerAppsFiltered.map((app) => {
                          const firstLetter = app.label.charAt(0).toUpperCase();
                          return (
                            <button
                              key={app.packageName}
                              data-letter={firstLetter}
                              onClick={() => trackAndOpenApp(app)}
                              onContextMenu={(e) => {
                                e.preventDefault();
                                openAppHud(app, e.clientX, e.clientY);
                              }}
                              className="w-full px-2 py-2.5 text-left hover:bg-current/10 rounded-md"
                            >
                              <span
                                className="font-medium tracking-tight truncate block leading-tight"
                                style={{ fontSize: `${Math.min(100, Math.max(10, config.textModeFontSize ?? 17))}px` }}
                              >
                                {app.label}
                              </span>
                            </button>
                          );
                        })}
                      </div>
                    ) : config.drawerStyle === 'list' ? (
                      <div className="space-y-1">
                        {drawerAppsFiltered.map((app) => (
                          <div
                            key={app.packageName}
                            data-letter={app.label.charAt(0).toUpperCase()}
                            className="flex items-center gap-3 px-2 py-2 rounded-lg hover:bg-current/10"
                          >
                            <button
                              onClick={() => trackAndOpenApp(app)}
                              className="flex items-center gap-3 flex-1 min-w-0 text-left"
                            >
                              <div className={`w-9 h-9 ${iconRadiusClass} flex items-center justify-center shrink-0`} style={{ backgroundColor: app.color }}>
                                {renderAppIcon(app.iconKey)}
                              </div>
                              <div className="min-w-0">
                                <div
                                  className="font-medium truncate leading-tight"
                                  style={{ fontSize: `${Math.min(100, Math.max(8, config.drawerTextSize ?? 12))}px` }}
                                >
                                  {app.label}
                                </div>
                                <div className="text-[10px] opacity-60 truncate">{app.packageName}</div>
                              </div>
                            </button>
                            <button onClick={() => setAppInfoModal(app)} className="p-1.5 rounded-full hover:bg-current/15" title="App Info">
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
                            : { gridTemplateRows: 'repeat(4, auto)' }
                        }
                      >
                        {drawerAppsFiltered.map((app) => (
                          <button
                            key={app.packageName}
                            data-letter={app.label.charAt(0).toUpperCase()}
                            onClick={() => trackAndOpenApp(app)}
                            onContextMenu={(e) => {
                              e.preventDefault();
                              openAppHud(app, e.clientX, e.clientY);
                            }}
                            className="flex flex-col items-center gap-1"
                          >
                            <div className={`relative w-10 h-10 ${iconRadiusClass} flex items-center justify-center shadow`} style={{ backgroundColor: app.color }}>
                              {renderAppIcon(app.iconKey)}
                              {renderGreenBadge(unreadBadges[app.packageName] || 0)}
                            </div>
                            {config.showLabels && (
                              <span
                                className="leading-tight truncate max-w-full px-0.5"
                                style={{ fontSize: `${Math.min(100, Math.max(8, config.drawerTextSize ?? 12))}px` }}
                              >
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
                            const offset = (placedWidgets.length % 4) * 18;
                            const nextWidget: PlacedWidget = {
                              id: `widget_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
                              title: w.title,
                              source: w.source,
                              x: Math.min(90, 20 + offset),
                              y: Math.min(340, 140 + offset),
                              width: 210,
                              height: 82,
                            };
                            setPlacedWidgets((prev) => [...prev, nextWidget]);
                            notify(`Widget ${w.title} ditambahkan (drag & resize di Home)`);
                            setScreen('home');
                          }}
                          className="w-full p-3 rounded-xl bg-current/10 text-left flex items-center justify-between hover:bg-current/15"
                        >
                          <div>
                            <div className="text-xs font-semibold">{w.title}</div>
                            <div className="text-[10px] opacity-65 mt-0.5">{w.size} · {w.source}</div>
                          </div>
                          <Plus className="w-4 h-4 opacity-70" />
                        </button>
                      ))}
                    </div>
                  )}
                </div>

                {/* A–Z Quick Scroll Index Rail with adjustable animation size (10–100sp) */}
                {drawerTab === 'APPS' && config.drawerStyle !== 'horizontal' && !drawerQuery.trim() && (() => {
                  const railLetters = Array.from(new Set(drawerAppsFiltered.map((a) => a.label.charAt(0).toUpperCase()))).sort();
                  const animSize = Math.min(100, Math.max(10, config.drawerSliderAnimSize ?? 18));
                  const useFloatingBubble = animSize > 24 && activeDrawerBubble !== null;
                  return (
                    <>
                      {useFloatingBubble && (
                        <div
                          className="absolute right-9 top-1/2 -translate-y-1/2 z-20 pointer-events-none px-4 py-2 rounded-2xl border-2 font-extrabold text-white shadow-2xl leading-none transition-all duration-100"
                          style={{
                            fontSize: `${animSize}px`,
                            backgroundColor: `${accentHex}D9`,
                            borderColor: '#FFFFFFB3',
                          }}
                        >
                          {activeDrawerBubble}
                        </div>
                      )}
                      <div
                        className={`absolute right-0.5 top-2 bottom-2 ${config.ultraMinimalMode ? 'w-7' : 'w-4'} flex flex-col items-center justify-center gap-px z-10 select-none`}
                        onPointerMove={(e) => {
                          if (e.buttons !== 1) return;
                          const el = document.elementFromPoint(e.clientX, e.clientY) as HTMLElement | null;
                          const letter = el?.getAttribute('data-rail-letter');
                          if (letter) scrollDrawerToLetter(letter);
                        }}
                        onPointerLeave={() => {
                          setActiveDrawerBubble(null);
                        }}
                      >
                        {railLetters.map((letter) => {
                          const isActive = activeDrawerBubble === letter;
                          return (
                            <button
                              key={letter}
                              data-rail-letter={letter}
                              onClick={() => scrollDrawerToLetter(letter)}
                              className="w-full h-3.5 font-bold flex items-center justify-center leading-none transition-all duration-150 ease-out"
                              style={{
                                fontSize: isActive && animSize <= 24 ? `${animSize}px` : '8.5px',
                                opacity: isActive ? 1 : 0.65,
                                color: isActive ? accentHex : undefined,
                              }}
                              title={`Loncat ke ${letter}`}
                            >
                              {letter}
                            </button>
                          );
                        })}
                      </div>
                    </>
                  );
                })()}
              </div>

              {config.drawerSearchBar && config.drawerSearchBarPosition === 'bottom' && (
                <div className="px-3.5 pt-2 pb-1.5">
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

              <div className="py-2 text-center text-[10.5px] opacity-65 border-t border-current/10 tabular-nums">
                Harpa Launcher · v1.0.3 (4)
              </div>
            </div>
          )}

          {/* UNIFIED SEARCH OVERLAY */}
          {screen === 'search' && (
            <div className="absolute inset-0 z-20 pt-8 bg-[#F6F7F9] dark:bg-[#0B0F17] text-[#111827] dark:text-[#F1F5F9] flex flex-col">
              <div className="px-3">
                <div className="flex items-center gap-1.5 h-11 px-2 bg-white dark:bg-[#111827] rounded-full shadow-sm border border-[#E5E7EB] dark:border-[#1E293B]">
                  <button
                    onClick={() => {
                      setActiveCommand(null);
                      setScreen('home');
                    }}
                    className="p-1.5 rounded-full hover:bg-slate-100 dark:hover:bg-slate-800"
                  >
                    <ArrowLeft className="w-4 h-4" />
                  </button>
                  {activeCommand && (
                    <button
                      onClick={() => setActiveCommand(null)}
                      title="Hapus ikon perintah"
                      className="shrink-0"
                    >
                      {renderCommandBadge(activeCommand, config.customSearchKeywords)}
                    </button>
                  )}
                  <input
                    ref={searchInputRef}
                    autoFocus
                    type="text"
                    value={searchQuery}
                    onChange={(e) => {
                      const val = e.target.value;
                      if (!activeCommand) {
                        const parsed = parseCommandPrefix(
                          val,
                          config.customSearchKeywords,
                          config.disabledBuiltInKeywords,
                          config.enabledKeywordPackages
                        );
                        if (parsed) {
                          setActiveCommand(parsed.cmd);
                          setSearchQuery(parsed.rest);
                          return;
                        }
                      }
                      setSearchQuery(val);
                    }}
                    onKeyDown={(e) => {
                      if (e.key === 'Backspace' && !searchQuery && activeCommand) {
                        setActiveCommand(null);
                        return;
                      }
                      if (e.key === 'Enter') handleSearchSubmit(searchQuery);
                    }}
                    placeholder={activeCommand ? `Cari di ${activeCommand}...` : 'Coba: youtube ..., chatgpt ..., wa, help...'}
                    className="flex-1 text-xs bg-transparent focus:outline-none min-w-0"
                  />
                  {(searchQuery || activeCommand) && (
                    <button
                      onClick={() => {
                        setActiveCommand(null);
                        setSearchQuery('');
                      }}
                      className="p-1 rounded-full hover:bg-slate-100 dark:hover:bg-slate-800"
                    >
                      <X className="w-3.5 h-3.5" />
                    </button>
                  )}
                  <button
                    onClick={() => setScreen('help')}
                    className="p-1 rounded-full hover:bg-slate-100 dark:hover:bg-slate-800 text-[#2563EB]"
                    title="Bantuan & Panduan"
                  >
                    <HelpCircle className="w-4 h-4" />
                  </button>
                </div>
                {/* Loading Progress Bar under Search Bar (when mode = bar) */}
                <div className="h-[3px] mx-3 mt-1 rounded-full overflow-hidden bg-transparent">
                  {isSearching && config.loadingIndicatorMode === 'bar' && (
                    <div className="h-full w-full bg-[#2563EB]/25 relative overflow-hidden">
                      <div className="absolute inset-y-0 left-0 w-1/2 bg-[#2563EB] rounded-full animate-pulse" />
                    </div>
                  )}
                </div>
              </div>

              {/* Simplified Primary Filter Chips + Contextual File Sub-Filters */}
              <div
                ref={searchFilterScrollRef}
                className="px-3 pt-2.5 pb-1.5 flex items-center gap-1.5 overflow-x-auto no-scrollbar"
              >
                {PRIMARY_SEARCH_FILTERS.map((chip) => {
                  const isFileSubActive =
                    chip === 'Files' &&
                    ['Files', 'Images', 'Video', 'Docs', 'Audio'].includes(activeFilter);
                  const isSelected = activeFilter === chip || isFileSubActive;
                  return (
                    <button
                      key={chip}
                      onClick={() => setActiveFilter(chip)}
                      className={`px-2.5 py-1 text-[11px] font-medium rounded-full whitespace-nowrap shrink-0 transition-colors ${
                        isSelected
                          ? 'bg-[#2563EB] text-white'
                          : 'bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] text-[#475569] dark:text-[#94A3B8]'
                      }`}
                    >
                      {chip}
                    </button>
                  );
                })}
              </div>

              {['Files', 'Images', 'Video', 'Docs', 'Audio'].includes(activeFilter) && (
                <div className="px-3 pb-2 flex items-center gap-1.5 overflow-x-auto no-scrollbar">
                  {FILE_SUB_FILTERS.map((sub) => (
                    <button
                      key={sub.id}
                      onClick={() => setActiveFilter(sub.id)}
                      className={`px-2 py-0.5 text-[10px] font-medium rounded-md whitespace-nowrap shrink-0 transition-colors ${
                        activeFilter === sub.id
                          ? 'bg-[#2563EB]/15 text-[#2563EB] border border-[#2563EB]/30'
                          : 'bg-transparent text-[#64748B] border border-[#E5E7EB] dark:border-[#1E293B]'
                      }`}
                    >
                      {sub.label}
                    </button>
                  ))}
                </div>
              )}

              {/* Search Results (swipe left/right to switch tabs) */}
              <div
                className="relative flex-1 overflow-y-auto thin-scroll px-3 pb-4 pt-1 space-y-3"
                onPointerDown={(e) => {
                  searchSwipeStart.current = { x: e.clientX, y: e.clientY };
                }}
                onPointerUp={(e) => {
                  const st = searchSwipeStart.current;
                  searchSwipeStart.current = null;
                  if (!st) return;
                  const dx = e.clientX - st.x;
                  const dy = e.clientY - st.y;
                  if (Math.abs(dx) > 52 && Math.abs(dx) > Math.abs(dy) * 1.4) {
                    const displayFilter: SearchFilter = ['Images', 'Video', 'Docs', 'Audio'].includes(activeFilter)
                      ? 'Files'
                      : activeFilter;
                    const idx = PRIMARY_SEARCH_FILTERS.indexOf(displayFilter);
                    const nextIdx = dx < 0
                      ? Math.min(PRIMARY_SEARCH_FILTERS.length - 1, idx + 1)
                      : Math.max(0, idx - 1);
                    if (nextIdx !== idx) {
                      setActiveFilter(PRIMARY_SEARCH_FILTERS[nextIdx]);
                    }
                  }
                }}
              >
                {isSearching && config.loadingIndicatorMode === 'popup' && (
                  <div className="sticky top-1 z-10 mx-auto w-fit px-3 py-1.5 rounded-full bg-[#111827]/90 text-white text-[11px] flex items-center gap-2 shadow-lg">
                    <Loader2 className="w-3.5 h-3.5 animate-spin text-[#60A5FA]" />
                    <span>Memuat hasil...</span>
                  </div>
                )}

                {/* Direct URL Website Launcher (e.g. xxx.xxxxx.xx -> Chrome) */}
                {searchResults.directUrl && (
                  <a
                    ref={directUrlAnchorRef}
                    href={searchResults.directUrl.fullUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    onClick={() => notify(`Membuka Chrome: ${searchResults.directUrl!.fullUrl}`)}
                    className="w-full p-3 rounded-xl bg-white dark:bg-[#111827] border border-[#2563EB]/45 flex items-center gap-3 text-left hover:bg-slate-50 dark:hover:bg-slate-800/50"
                  >
                    <div className="w-9 h-9 rounded-lg bg-[#2563EB]/10 flex items-center justify-center shrink-0">
                      <Globe className="w-4 h-4 text-[#2563EB]" />
                    </div>
                    <div className="min-w-0 flex-1">
                      <div className="text-[10px] text-[#2563EB] font-semibold">Buka di Chrome (Enter)</div>
                      <div className="text-xs font-mono font-bold truncate">
                        {searchResults.directUrl.fullUrl}
                      </div>
                    </div>
                    <ExternalLink className="w-3.5 h-3.5 text-[#2563EB] shrink-0" />
                  </a>
                )}

                {/* Quick Calculator Result */}
                {searchResults.quickCalc && (
                  <button
                    onClick={() => {
                      navigator.clipboard?.writeText(searchResults.quickCalc!.result).catch(() => undefined);
                      notify(`Hasil disalin: ${searchResults.quickCalc!.result}`);
                    }}
                    className="w-full p-3 rounded-xl bg-white dark:bg-[#111827] border border-[#0F766E]/35 flex items-center gap-3 text-left hover:bg-slate-50 dark:hover:bg-slate-800/50"
                  >
                    <div className="w-9 h-9 rounded-lg bg-[#0F766E]/10 flex items-center justify-center shrink-0">
                      <Calculator className="w-4 h-4 text-[#0F766E]" />
                    </div>
                    <div className="min-w-0 flex-1">
                      <div className="text-[10px] text-[#64748B] font-mono truncate">
                        {searchResults.quickCalc.expression} =
                      </div>
                      <div className="text-lg font-bold tabular-nums leading-tight text-[#0F766E]">
                        {searchResults.quickCalc.result}
                      </div>
                    </div>
                    <Copy className="w-3.5 h-3.5 text-[#64748B] shrink-0" />
                  </button>
                )}

                {/* Quick Unit & Currency Converter Result */}
                {searchResults.quickConvert && (
                  <button
                    onClick={() => {
                      navigator.clipboard?.writeText(searchResults.quickConvert!.result).catch(() => undefined);
                      notify(`Hasil disalin: ${searchResults.quickConvert!.result}`);
                    }}
                    className="w-full p-3 rounded-xl bg-white dark:bg-[#111827] border border-[#2563EB]/35 flex items-center gap-3 text-left hover:bg-slate-50 dark:hover:bg-slate-800/50"
                  >
                    <div className="w-9 h-9 rounded-lg bg-[#2563EB]/10 flex items-center justify-center shrink-0">
                      <RefreshCw className="w-4 h-4 text-[#2563EB]" />
                    </div>
                    <div className="min-w-0 flex-1">
                      <div className="text-[10px] text-[#64748B] font-mono truncate">
                        {searchResults.quickConvert.expression}{searchResults.quickConvert.note ? ` · ${searchResults.quickConvert.note}` : ''}
                      </div>
                      <div className="text-base font-bold tabular-nums leading-tight text-[#2563EB]">
                        {searchResults.quickConvert.result}
                      </div>
                    </div>
                    <Copy className="w-3.5 h-3.5 text-[#64748B] shrink-0" />
                  </button>
                )}

                {/* Quick Note Shortcut Card */}
                {searchResults.matchQuickNote && (
                  <button
                    onClick={() => setShowQuickNoteModal(true)}
                    className="w-full p-2.5 rounded-xl bg-white dark:bg-[#111827] border border-[#CA8A04]/35 flex items-center gap-2.5 text-left hover:bg-slate-50 dark:hover:bg-slate-800/50"
                  >
                    <div className="w-8 h-8 rounded-lg bg-[#CA8A04]/15 flex items-center justify-center shrink-0">
                      <StickyNote className="w-4 h-4 text-[#CA8A04]" />
                    </div>
                    <div className="min-w-0 flex-1">
                      <div className="text-xs font-semibold">Buka Catatan Cepat</div>
                      <div className="text-[10px] text-[#64748B] truncate">
                        {quickNote.trim() ? quickNote.trim() : 'Belum ada catatan tersimpan'}
                      </div>
                    </div>
                    <ChevronRight className="w-3.5 h-3.5 text-[#64748B]" />
                  </button>
                )}

                {/* Recent & Frequent strip (when query empty) */}
                {!searchQuery.trim() && !activeCommand && activeFilter === 'Semua' && (
                  <section className="space-y-2">
                    <div className="bg-white dark:bg-[#111827] rounded-xl p-2.5 border border-[#E5E7EB] dark:border-[#1E293B]">
                      <div className="text-[10.5px] font-semibold text-[#64748B] mb-2">
                        Sering Dibuka
                      </div>
                      <div className="grid grid-cols-4 gap-2">
                        {frequentApps.map((app) => (
                          <button
                            key={app.packageName}
                            onClick={() => trackAndOpenApp(app)}
                            className="flex flex-col items-center gap-1"
                          >
                            {config.ultraMinimalMode ? (
                              renderMonogramBox(app.label, 36, {
                                badge: renderGreenBadge(unreadBadges[app.packageName] || 0),
                              })
                            ) : (
                              <div
                                className={`relative w-9 h-9 ${iconRadiusClass} flex items-center justify-center shadow-sm`}
                                style={{ backgroundColor: app.color }}
                              >
                                {renderAppIcon(app.iconKey, 'w-4 h-4')}
                                {renderGreenBadge(unreadBadges[app.packageName] || 0)}
                              </div>
                            )}
                            <span className="text-[10px] truncate max-w-full">{app.label}</span>
                          </button>
                        ))}
                      </div>
                    </div>

                    {recentSearches.length > 0 && (
                      <div className="flex items-center gap-1.5 flex-wrap">
                        <span className="text-[10px] text-[#64748B] mr-0.5">Terakhir:</span>
                        {recentSearches.map((item) => (
                          <button
                            key={item}
                            onClick={() => setSearchQuery(item)}
                            className="px-2 py-0.5 rounded-full bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] text-[10px] text-[#475569] dark:text-[#CBD5E1] hover:border-[#2563EB]"
                          >
                            {item}
                          </button>
                        ))}
                        <button
                          onClick={() => setRecentSearches([])}
                          className="text-[10px] text-[#64748B] hover:text-[#DC2626] ml-auto"
                        >
                          Hapus
                        </button>
                      </div>
                    )}
                  </section>
                )}

                {/* Smart Quick Intents (YouTube / WhatsApp / Gmail) */}
                {searchResults.smartIntents.length > 0 && (
                  <div className="space-y-1.5">
                    {searchResults.smartIntents.map((si) => (
                      <button
                        key={si.id}
                        onClick={() => handleSearchSubmit(searchQuery)}
                        className="w-full p-2.5 rounded-xl bg-white dark:bg-[#111827] border border-[#2563EB]/30 flex items-center gap-2.5 text-left hover:bg-slate-50 dark:hover:bg-slate-800/50"
                      >
                        <div className="shrink-0 flex items-center justify-center">
                          {config.ultraMinimalMode
                            ? renderMonogramBox(si.title, 32)
                            : renderCommandBadge(si.type, config.customSearchKeywords)}
                        </div>
                        <div className="min-w-0 flex-1">
                          <div className="text-xs font-bold truncate">{si.title}</div>
                          <div className="text-[10px] text-[#64748B] truncate">{si.subtitle}</div>
                        </div>
                        <ArrowRight className="w-3.5 h-3.5 text-[#2563EB]" />
                      </button>
                    ))}
                  </div>
                )}

                {searchResults.actions.length > 0 && (
                  <section>
                    <div className="text-[11px] font-bold text-[#2563EB] mb-1 px-1">
                      Quick Actions ({searchResults.actions.length})
                    </div>
                    <div className="bg-white dark:bg-[#111827] rounded-xl border border-[#E5E7EB] dark:border-[#1E293B] divide-y divide-[#E5E7EB] dark:divide-[#1E293B]">
                      {searchResults.actions.map((action) => (
                        <button
                          key={action.id}
                          onClick={() => runNovaAction(action.id)}
                          className="w-full px-3 py-2.5 flex items-center gap-2.5 text-left hover:bg-slate-50 dark:hover:bg-slate-800/50"
                        >
                          {config.ultraMinimalMode ? (
                            renderMonogramBox(action.title, 32)
                          ) : (
                            <div className="w-8 h-8 rounded-lg bg-[#2563EB]/10 flex items-center justify-center shrink-0">
                              {renderActionIcon(action.id)}
                            </div>
                          )}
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
                        <div
                          key={app.packageName}
                          className="px-3 py-2 flex items-center gap-2.5"
                          onContextMenu={(e) => {
                            e.preventDefault();
                            openAppHud(app, e.clientX, e.clientY);
                          }}
                        >
                          <button
                            onClick={() => {
                              trackAndOpenApp(app, 'Normal');
                              setScreen('home');
                            }}
                            className="flex items-center gap-2.5 flex-1 min-w-0 text-left"
                          >
                            {config.ultraMinimalMode ? (
                              renderMonogramBox(app.label, 32)
                            ) : (
                              <div className={`w-8 h-8 ${iconRadiusClass} flex items-center justify-center shrink-0`} style={{ backgroundColor: app.color }}>
                                {renderAppIcon(app.iconKey)}
                              </div>
                            )}
                            <div className="min-w-0">
                              <div className="text-xs font-semibold truncate">{app.label}</div>
                              <div className="text-[10px] text-[#64748B] truncate">Ketuk: Buka · Tahan: Menu HUD</div>
                            </div>
                          </button>
                          <button
                            onClick={(e) => openAppHud(app, e.clientX, e.clientY)}
                            className="p-1.5 rounded-lg hover:bg-slate-100 dark:hover:bg-slate-800"
                            title="Menu HUD Aplikasi"
                          >
                            <MoreVertical className="w-3.5 h-3.5 text-[#64748B]" />
                          </button>
                        </div>
                      ))}
                    </div>
                  </section>
                )}

                {/* Activity Launcher (label line 1 + .Settings$... line 2 + floating detail modal) */}
                {searchResults.activities.length > 0 && (
                  <section>
                    <div className="text-[11px] font-bold text-[#7C3AED] mb-1 px-1">
                      Activity Launcher ({searchResults.activities.length})
                    </div>
                    <div className="bg-white dark:bg-[#111827] rounded-xl border border-[#E5E7EB] dark:border-[#1E293B] divide-y divide-[#E5E7EB] dark:divide-[#1E293B]">
                      {searchResults.activities.map((act) => (
                        <button
                          key={act.activityName}
                          onClick={() => setSelectedActivity(act)}
                          className="w-full px-3 py-2 flex items-center gap-2.5 text-left hover:bg-slate-50 dark:hover:bg-slate-800/50"
                        >
                          {config.ultraMinimalMode ? (
                            renderMonogramBox(act.activityLabel, 32)
                          ) : (
                            <div className="w-8 h-8 rounded-lg bg-violet-500/10 flex items-center justify-center shrink-0">
                              <Layers className="w-4 h-4 text-[#7C3AED]" />
                            </div>
                          )}
                          <div className="min-w-0 flex-1">
                            <div className="text-xs font-semibold truncate">{act.activityLabel}</div>
                            <div className="text-[10px] text-[#64748B] truncate font-mono">
                              {getShortClass(act.packageName, act.activityName)}
                            </div>
                          </div>
                        </button>
                      ))}
                    </div>
                  </section>
                )}

                {/* Contacts, WhatsApp & Gmail */}
                {searchResults.contacts.length > 0 && (
                  <section>
                    <div className="text-[11px] font-bold text-[#16A34A] mb-1 px-1">
                      Kontak, WhatsApp &amp; Gmail ({searchResults.contacts.length})
                    </div>
                    <div className="bg-white dark:bg-[#111827] rounded-xl border border-[#E5E7EB] dark:border-[#1E293B] divide-y divide-[#E5E7EB] dark:divide-[#1E293B]">
                      {searchResults.contacts.map((c) => (
                        <div key={c.id} className="px-3 py-2 flex items-center gap-2.5">
                          {config.ultraMinimalMode ? (
                            renderMonogramBox(c.displayName, 32)
                          ) : (
                            <div className={`w-8 h-8 rounded-full flex items-center justify-center shrink-0 ${
                              c.isWhatsApp ? 'bg-green-500/15 text-green-600' : 'bg-sky-500/15 text-sky-600'
                            }`}>
                              <User className="w-4 h-4" />
                            </div>
                          )}
                          <div className="min-w-0 flex-1">
                            <div className="text-xs font-semibold truncate">{c.displayName}</div>
                            <div className="text-[10px] text-[#64748B] truncate">
                              {c.lastSnippet || `${c.phoneNumber}${c.email ? ` · ${c.email}` : ''}`}
                            </div>
                          </div>
                          <div className="flex items-center gap-1 shrink-0">
                            {c.isWhatsApp && (
                              <button
                                onClick={() => notify(`Chat WhatsApp: ${c.displayName}`)}
                                className="p-1.5 rounded-lg bg-green-500/10 text-green-600 hover:bg-green-500/20"
                                title="Chat WhatsApp"
                              >
                                <MessageCircle className="w-3.5 h-3.5" />
                              </button>
                            )}
                            {c.email && (
                              <button
                                onClick={() => notify(`Gmail ke ${c.email}`)}
                                className="p-1.5 rounded-lg bg-red-500/10 text-red-500 hover:bg-red-500/20"
                                title="Kirim Gmail"
                              >
                                <Mail className="w-3.5 h-3.5" />
                              </button>
                            )}
                          </div>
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
                          {config.ultraMinimalMode ? (
                            renderMonogramBox(s.title, 32)
                          ) : (
                            <div className="w-8 h-8 rounded-lg bg-slate-100 dark:bg-slate-800 flex items-center justify-center shrink-0">
                              <Settings className="w-4 h-4 text-[#64748B]" />
                            </div>
                          )}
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
                            onClick={() => {
                              setViewerPdfPage(1);
                              setViewerFile(file);
                            }}
                            className="flex items-center gap-2.5 flex-1 min-w-0 text-left"
                          >
                            {config.ultraMinimalMode ? (
                              renderMonogramBox(file.name, 32)
                            ) : (
                              <div className="w-8 h-8 rounded-lg bg-slate-100 dark:bg-slate-800 flex items-center justify-center shrink-0">
                                {renderFileIcon(file)}
                              </div>
                            )}
                            <div className="min-w-0">
                              <div className="text-xs font-semibold truncate">{file.name}</div>
                              <div className="text-[10px] text-[#64748B] truncate tabular-nums">
                                {file.size} · {file.folder} · .{file.extension}
                              </div>
                            </div>
                          </button>
                          <button onClick={() => setFileMenu(file)} className="p-1.5 rounded-lg hover:bg-slate-100 dark:hover:bg-slate-800">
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
                      <div className="text-xs font-semibold truncate">Cari di Google: {searchQuery}</div>
                      <div className="text-[10.5px] text-[#64748B]">Tidak ada hasil lokal yang cocok</div>
                    </div>
                  </a>
                )}
              </div>
            </div>
          )}

          {/* SETTINGS SCREEN — WINDOWS-STYLE 2-COLUMN CATEGORY GRID */}
          {screen === 'settings' && (
            <div className="absolute inset-0 z-20 pt-8 bg-[#F6F7F9] dark:bg-[#0B0F17] text-[#111827] dark:text-[#F1F5F9] flex flex-col">
              <div className="px-3 py-2 bg-white dark:bg-[#111827] border-b border-[#E5E7EB] dark:border-[#1E293B] flex items-center gap-2">
                <button
                  onClick={() => {
                    if (settingsCategory) setSettingsCategory(null);
                    else setScreen('home');
                  }}
                  className="p-1 rounded-full hover:bg-slate-100 dark:hover:bg-slate-800"
                >
                  <ArrowLeft className="w-4 h-4" />
                </button>
                <span className="text-sm font-bold truncate">
                  {settingsCategory === null
                    ? 'Pengaturan Harpa'
                    : {
                        desktop: 'Desktop & Jam',
                        drawer: 'App Drawer',
                        dock: 'Dock & Tampilan',
                        search: 'Search & Ikon',
                        files: 'File & SD/OTG',
                        perf: 'Performa & Loading',
                        perms: 'Gestur & Izin',
                        backup: 'Backup & Update',
                      }[settingsCategory] || 'Pengaturan'}
                </span>
              </div>

              {settingsCategory === null ? (
                <div className="flex-1 p-3 space-y-3 overflow-y-auto thin-scroll">
                  {/* Search inside Settings */}
                  <div className="flex items-center gap-2 h-9 px-2.5 rounded-xl bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B]">
                    <Search className="w-3.5 h-3.5 text-[#64748B]" />
                    <input
                      type="text"
                      value={settingsQuery}
                      onChange={(e) => setSettingsQuery(e.target.value)}
                      placeholder="Cari pengaturan..."
                      className="flex-1 text-xs bg-transparent focus:outline-none"
                    />
                    {settingsQuery && (
                      <button onClick={() => setSettingsQuery('')}>
                        <X className="w-3.5 h-3.5 text-[#64748B]" />
                      </button>
                    )}
                  </div>

                  {/* Quick search jump results */}
                  {settingsQuery.trim() ? (() => {
                    const q = settingsQuery.trim().toLowerCase();
                    const entries = [
                      { cat: 'desktop', title: 'Desktop Grid', keys: 'grid ukuran baris kolom' },
                      { cat: 'desktop', title: 'Kunci Tata Letak (Lock Layout)', keys: 'lock kunci geser aman' },
                      { cat: 'desktop', title: 'Mode Teks (Ultra-Minimalist)', keys: 'minimal ultra teks text polos' },
                      { cat: 'desktop', title: 'Auto-Organize Folder Kategori', keys: 'folder kategori otomatis auto organize edit' },
                      { cat: 'desktop', title: 'Jam & Tanggal Draggable', keys: 'jam clock tanggal posisi' },
                      { cat: 'desktop', title: 'Ukuran & Label Ikon', keys: 'icon size label' },
                      { cat: 'drawer', title: 'Gaya & Grid App Drawer', keys: 'drawer list vertical horizontal kolom' },
                      { cat: 'drawer', title: 'Background & Search Drawer', keys: 'blur transparan putih hitam drawer' },
                      { cat: 'dock', title: 'Dock (Aktif, Jumlah Ikon, Draggable)', keys: 'dock pin slot geser' },
                      { cat: 'dock', title: 'Badge Notifikasi Hijau & Tema Ikon', keys: 'badge notif hijau rounded squircle' },
                      { cat: 'search', title: 'Posisi & Gaya Search Bar', keys: 'search pill pixel atas bawah' },
                      { cat: 'search', title: 'Kata → Ikon Kustom', keys: 'keyword kata custom shortcut' },
                      { cat: 'files', title: 'File Search & SD/OTG (SAF)', keys: 'file sd otg index saf storage' },
                      { cat: 'perf', title: 'Mode Performa RAM & Loading', keys: 'ram ringan normal loading popup bar' },
                      { cat: 'perms', title: 'Gestur & Status Izin', keys: 'izin permission aksesibilitas notif onboarding' },
                      { cat: 'backup', title: 'Export / Import Backup JSON & Update', keys: 'backup export import json reset update' },
                    ].filter((e) => e.title.toLowerCase().includes(q) || e.keys.includes(q));
                    return entries.length > 0 ? (
                      <div className="bg-white dark:bg-[#111827] rounded-xl border border-[#E5E7EB] dark:border-[#1E293B] divide-y divide-[#E5E7EB] dark:divide-[#1E293B]">
                        {entries.map((entry) => (
                          <button
                            key={entry.title}
                            onClick={() => {
                              setSettingsQuery('');
                              setSettingsCategory(entry.cat);
                            }}
                            className="w-full px-3 py-2.5 flex items-center justify-between text-left hover:bg-slate-50 dark:hover:bg-slate-800/50 text-xs"
                          >
                            <span className="font-medium">{entry.title}</span>
                            <ChevronRight className="w-3.5 h-3.5 text-[#94A3B8]" />
                          </button>
                        ))}
                      </div>
                    ) : (
                      <div className="text-center py-6 text-[11px] text-[#64748B]">
                        Pengaturan &ldquo;{settingsQuery}&rdquo; tidak ditemukan.
                      </div>
                    );
                  })() : (
                    <>
                      {/* 1-Click Layout Presets */}
                      <div className="space-y-1.5">
                        <div className="text-[10.5px] font-bold text-[#64748B] px-0.5">
                          Preset 1-Klik
                        </div>
                        <div className="grid grid-cols-3 gap-1.5">
                          {LAUNCHER_PRESETS.map((preset) => (
                            <button
                              key={preset.id}
                              onClick={() => {
                                onChangeConfig({ ...config, ...preset.patch });
                                notify(`Preset "${preset.label}" diterapkan`);
                              }}
                              className="p-2 rounded-xl bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] hover:border-[#2563EB] text-left transition-colors"
                              title={preset.desc}
                            >
                              <div className="text-[11px] font-bold text-[#111827] dark:text-white truncate">
                                {preset.label}
                              </div>
                              <div className="text-[9px] text-[#64748B] line-clamp-2 leading-tight mt-0.5">
                                {preset.desc}
                              </div>
                            </button>
                          ))}
                        </div>
                      </div>

                      {/* Primary Settings */}
                      <div className="space-y-1.5">
                        <div className="text-[10.5px] font-bold text-[#64748B] px-0.5">
                          Utama
                        </div>
                        <div className="grid grid-cols-2 gap-2">
                          {[
                            { id: 'desktop', title: 'Desktop & Jam', sub: `${config.desktopGrid}${config.lockLayout ? ' · Terkunci' : ''}`, icon: <LayoutGrid className="w-4 h-4 text-[#2563EB]" /> },
                            { id: 'drawer', title: 'App Drawer', sub: `${config.drawerStyle} · Search ${config.drawerSearchBarPosition}`, icon: <Grid className="w-4 h-4 text-indigo-600" /> },
                            { id: 'dock', title: 'Dock & Tampilan', sub: `${config.dockIcons} ikon · Badge`, icon: <SlidersHorizontal className="w-4 h-4 text-sky-600" /> },
                            { id: 'search', title: 'Search & Ikon', sub: 'Checklist & Kustom', icon: <Search className="w-4 h-4 text-emerald-600" /> },
                            { id: 'backup', title: 'Backup & Update', sub: 'Export · Import · Reset', icon: <Download className="w-4 h-4 text-teal-600" /> },
                          ].map((tile) => (
                            <button
                              key={tile.id}
                              onClick={() => setSettingsCategory(tile.id)}
                              className="p-2.5 rounded-xl bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] text-left flex flex-col gap-1.5 hover:border-[#2563EB]/50 hover:bg-slate-50 dark:hover:bg-slate-800/60 active:scale-[0.97] active:bg-slate-100 dark:active:bg-slate-800 transition-all"
                            >
                              <div className="w-7 h-7 rounded-lg bg-[#F1F5F9] dark:bg-[#1E293B] flex items-center justify-center">
                                {tile.icon}
                              </div>
                              <div className="text-[11px] font-bold leading-tight">{tile.title}</div>
                              <div className="text-[9.5px] text-[#64748B] truncate">{tile.sub}</div>
                            </button>
                          ))}
                        </div>
                      </div>

                      {/* Collapsible Advanced Settings */}
                      <div className="space-y-1.5">
                        <button
                          onClick={() => setShowAdvancedSettings((v) => !v)}
                          className="w-full px-3 py-2 rounded-xl bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] flex items-center justify-between text-xs font-semibold"
                        >
                          <span>Pengaturan Lanjutan &amp; Izin</span>
                          <ChevronRight className={`w-4 h-4 text-[#64748B] transition-transform ${showAdvancedSettings ? 'rotate-90' : ''}`} />
                        </button>
                        {showAdvancedSettings && (
                          <div className="grid grid-cols-2 gap-2">
                            {[
                              { id: 'files', title: 'File & SD/OTG', sub: `${files.length} file terindeks`, icon: <HardDrive className="w-4 h-4 text-amber-600" /> },
                              { id: 'perf', title: 'Performa & Loading', sub: `${config.performanceMode} · ${config.loadingIndicatorMode}`, icon: <Cpu className="w-4 h-4 text-rose-600" /> },
                              { id: 'perms', title: 'Gestur & Izin', sub: '5 status izin', icon: <Shield className="w-4 h-4 text-purple-600" /> },
                              { id: 'help', title: 'Panduan & Help', sub: 'Perintah & Activity', icon: <HelpCircle className="w-4 h-4 text-[#2563EB]" /> },
                              { id: 'about', title: 'Tentang', sub: 'Harpa Launcher v1.0.3', icon: <Info className="w-4 h-4 text-slate-600" /> },
                            ].map((tile) => (
                              <button
                                key={tile.id}
                                onClick={() => {
                                  if (tile.id === 'help') setScreen('help');
                                  else if (tile.id === 'about') setScreen('about');
                                  else setSettingsCategory(tile.id);
                                }}
                                className="p-2.5 rounded-xl bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] text-left flex flex-col gap-1.5 hover:border-[#2563EB]/50 hover:bg-slate-50 dark:hover:bg-slate-800/60 active:scale-[0.97] active:bg-slate-100 dark:active:bg-slate-800 transition-all"
                              >
                                <div className="w-7 h-7 rounded-lg bg-[#F1F5F9] dark:bg-[#1E293B] flex items-center justify-center">
                                  {tile.icon}
                                </div>
                                <div className="text-[11px] font-bold leading-tight">{tile.title}</div>
                                <div className="text-[9.5px] text-[#64748B] truncate">{tile.sub}</div>
                              </button>
                            ))}
                          </div>
                        )}
                      </div>
                    </>
                  )}
                </div>
              ) : (
                <div className="flex-1 overflow-y-auto thin-scroll p-3 space-y-3 text-xs">
                  {settingsCategory === 'desktop' && (
                    <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-2.5">
                      <label className="flex items-center justify-between py-1 px-2 rounded-lg bg-[#F6F7F9] dark:bg-[#1E293B]/60">
                        <span className="font-semibold flex items-center gap-1.5">
                          <Lock className="w-3.5 h-3.5 text-[#2563EB]" />
                          Kunci Tata Letak (Lock Layout)
                        </span>
                        <input
                          type="checkbox"
                          checked={config.lockLayout}
                          onChange={(e) => {
                            onChangeConfig({ ...config, lockLayout: e.target.checked });
                            notify(e.target.checked ? 'Tata letak dikunci' : 'Tata letak dibuka');
                          }}
                          className="accent-[#2563EB]"
                        />
                      </label>
                      <label className="flex items-center justify-between">
                        <span>Desktop Grid</span>
                        <select
                          value={config.desktopGrid}
                          onChange={(e) => onChangeConfig({ ...config, desktopGrid: e.target.value as LauncherConfig['desktopGrid'] })}
                          className="text-xs px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B] bg-transparent"
                        >
                          <option value="4x4">4x4</option>
                          <option value="4x5">4x5</option>
                          <option value="5x5">5x5</option>
                          <option value="5x6">5x6</option>
                          <option value="6x5">6x5</option>
                          <option value="6x6">6x6</option>
                        </select>
                      </label>
                      <label className="flex items-center justify-between">
                        <span>Snap to Grid</span>
                        <input type="checkbox" checked={config.snapToGrid} onChange={(e) => onChangeConfig({ ...config, snapToGrid: e.target.checked })} className="accent-[#2563EB]" />
                      </label>
                      <div>
                        <div className="flex justify-between mb-1">
                          <span>Icon Size</span>
                          <span className="tabular-nums font-mono">{config.iconSize}%</span>
                        </div>
                        <input type="range" min={80} max={140} value={config.iconSize} onChange={(e) => onChangeConfig({ ...config, iconSize: Number(e.target.value) })} className="w-full accent-[#2563EB]" />
                      </div>
                      <label className="flex items-center justify-between">
                        <span>Tampilkan Label</span>
                        <input type="checkbox" checked={config.showLabels} onChange={(e) => onChangeConfig({ ...config, showLabels: e.target.checked })} className="accent-[#2563EB]" />
                      </label>
                      <label className="flex items-center justify-between">
                        <span>Wallpaper Scrolling</span>
                        <input type="checkbox" checked={config.wallpaperScrolling} onChange={(e) => onChangeConfig({ ...config, wallpaperScrolling: e.target.checked })} className="accent-[#2563EB]" />
                      </label>
                      <label className="flex items-center justify-between">
                        <span>Jam &amp; Tanggal Draggable</span>
                        <input type="checkbox" checked={config.homeClockDraggable} onChange={(e) => onChangeConfig({ ...config, homeClockDraggable: e.target.checked })} className="accent-[#2563EB]" />
                      </label>
                      <div className="flex gap-2">
                        <button onClick={() => setResizingTarget('clock')} className="flex-1 py-1.5 rounded-lg bg-[#2563EB]/10 text-[#2563EB] font-medium">Ukuran Jam ({clockSizePx}sp)</button>
                        <button onClick={() => setResizingTarget('date')} className="flex-1 py-1.5 rounded-lg bg-[#2563EB]/10 text-[#2563EB] font-medium">Tanggal ({dateSizePx}sp)</button>
                      </div>
                      <button
                        onClick={() => {
                          onChangeConfig({ ...config, homeClockOffsetX: 0, homeClockOffsetY: 0 });
                          notify('Posisi jam direset');
                        }}
                        className="w-full py-1.5 rounded-lg border border-[#E5E7EB] dark:border-[#1E293B] text-[11px] font-medium"
                      >
                        Reset Posisi Jam ({config.homeClockOffsetX}, {config.homeClockOffsetY})
                      </button>

                      <div className="pt-2 border-t border-[#E5E7EB] dark:border-[#1E293B] space-y-2">
                        <div className="text-[10px] font-bold uppercase tracking-wider text-[#64748B]">App Drawer</div>
                        <label className="flex items-center justify-between py-1 px-2 rounded-lg bg-[#F6F7F9] dark:bg-[#1E293B]/60">
                          <span className="font-semibold">Mode Teks Ultra-Minimalis</span>
                          <input
                            type="checkbox"
                            checked={config.ultraMinimalMode}
                            onChange={(e) => toggleModeTextWithLoader(e.target.checked)}
                            style={{ accentColor: accentHex }}
                          />
                        </label>
                        <div>
                          <div className="flex justify-between mb-1">
                            <span>Ukuran Huruf (Mode Teks)</span>
                            <span className="tabular-nums font-mono">{config.textModeFontSize ?? 17}sp</span>
                          </div>
                          <input
                            type="range"
                            min={10}
                            max={100}
                            value={config.textModeFontSize ?? 17}
                            onChange={(e) => onChangeConfig({ ...config, textModeFontSize: Number(e.target.value) })}
                            className="w-full"
                            style={{ accentColor: accentHex }}
                          />
                        </div>
                        <div>
                          <div className="flex justify-between mb-1">
                            <span>Transparansi Folder Home</span>
                            <span className="tabular-nums font-mono">{config.folderTransparency ?? 15}%</span>
                          </div>
                          <input
                            type="range"
                            min={0}
                            max={100}
                            value={config.folderTransparency ?? 15}
                            onChange={(e) => onChangeConfig({ ...config, folderTransparency: Number(e.target.value) })}
                            className="w-full"
                            style={{ accentColor: accentHex }}
                          />
                        </div>

                        <label className="flex items-center justify-between py-1 px-2 rounded-lg bg-[#F6F7F9] dark:bg-[#1E293B]/60">
                          <span className="font-semibold">Auto-Organize Kategori Drawer</span>
                          <input
                            type="checkbox"
                            checked={config.autoOrganizeFolders}
                            onChange={(e) => {
                              onChangeConfig({ ...config, autoOrganizeFolders: e.target.checked });
                              notify(e.target.checked ? 'Tab kategori App Drawer aktif' : 'Tab kategori App Drawer disembunyikan');
                            }}
                            className="accent-[#2563EB]"
                          />
                        </label>

                        <button
                          onClick={() => setShowCategoryEditorModal(true)}
                          className="w-full py-1.5 rounded-lg border border-[#E5E7EB] dark:border-[#1E293B] text-[11px] font-medium hover:bg-slate-50 dark:hover:bg-slate-800/60"
                        >
                          Atur Kategori Aplikasi
                        </button>
                      </div>
                    </section>
                  )}

                  {settingsCategory === 'drawer' && (
                    <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-2.5">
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
                      <label className="flex items-center justify-between">
                        <span>Search Bar di Drawer</span>
                        <input type="checkbox" checked={config.drawerSearchBar} onChange={(e) => onChangeConfig({ ...config, drawerSearchBar: e.target.checked })} className="accent-[#2563EB]" />
                      </label>
                      <label className="flex items-center justify-between">
                        <span>Posisi Search Drawer</span>
                        <select
                          value={config.drawerSearchBarPosition}
                          onChange={(e) => onChangeConfig({ ...config, drawerSearchBarPosition: e.target.value as 'top' | 'bottom' })}
                          className="text-xs px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B] bg-transparent"
                        >
                          <option value="top">Atas</option>
                          <option value="bottom">Bawah (Ibu Jari)</option>
                        </select>
                      </label>
                      <div>
                        <div className="flex justify-between mb-1">
                          <span>Transparansi App Drawer</span>
                          <span className="tabular-nums font-mono">{config.drawerTransparency ?? 20}%</span>
                        </div>
                        <input
                          type="range"
                          min={0}
                          max={100}
                          value={config.drawerTransparency ?? 20}
                          onChange={(e) => onChangeConfig({ ...config, drawerTransparency: Number(e.target.value) })}
                          className="w-full"
                          style={{ accentColor: accentHex }}
                        />
                      </div>
                      <div>
                        <div className="flex justify-between mb-1">
                          <span>Ukuran Huruf (Mode Teks)</span>
                          <span className="tabular-nums font-mono">{config.textModeFontSize ?? 17}sp</span>
                        </div>
                        <input
                          type="range"
                          min={10}
                          max={100}
                          value={config.textModeFontSize ?? 17}
                          onChange={(e) => onChangeConfig({ ...config, textModeFontSize: Number(e.target.value) })}
                          className="w-full"
                          style={{ accentColor: accentHex }}
                        />
                      </div>
                      <div>
                        <div className="flex justify-between mb-1">
                          <span>Ukuran Huruf App Drawer</span>
                          <span className="tabular-nums font-mono">{config.drawerTextSize ?? 12}sp</span>
                        </div>
                        <input
                          type="range"
                          min={8}
                          max={100}
                          value={config.drawerTextSize ?? 12}
                          onChange={(e) => onChangeConfig({ ...config, drawerTextSize: Number(e.target.value) })}
                          className="w-full"
                          style={{ accentColor: accentHex }}
                        />
                      </div>
                      <div>
                        <div className="flex justify-between mb-1">
                          <span>Animasi Slider A–Z Drawer</span>
                          <span className="tabular-nums font-mono">{config.drawerSliderAnimSize ?? 18}sp</span>
                        </div>
                        <input
                          type="range"
                          min={10}
                          max={100}
                          value={config.drawerSliderAnimSize ?? 18}
                          onChange={(e) => onChangeConfig({ ...config, drawerSliderAnimSize: Number(e.target.value) })}
                          className="w-full"
                          style={{ accentColor: accentHex }}
                        />
                      </div>
                      <button
                        onClick={() => {
                          setVaultPinInput('');
                          setVaultUnlocked(!config.vaultPin);
                          setShowHiddenVaultModal(true);
                        }}
                        className="w-full py-2 rounded-lg bg-[#2563EB]/10 text-[#2563EB] font-semibold flex items-center justify-center gap-1.5"
                      >
                        <EyeOff className="w-3.5 h-3.5" />
                        <span>Kelola Brankas Tersembunyi ({config.hiddenApps.length})</span>
                      </button>
                      <div className="pt-1 border-t border-[#E5E7EB] dark:border-[#1E293B] space-y-1.5">
                        <div className="text-[10.5px] text-[#64748B]">
                          PIN Brankas (opsional, 4 digit): {config.vaultPin ? 'Aktif' : 'Nonaktif'}
                        </div>
                        <div className="flex gap-1.5">
                          <input
                            type="password"
                            inputMode="numeric"
                            maxLength={4}
                            value={vaultPinDraft}
                            onChange={(e) => setVaultPinDraft(e.target.value.replace(/\D/g, '').slice(0, 4))}
                            placeholder="PIN baru"
                            className="flex-1 min-w-0 px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B] bg-transparent text-xs tabular-nums"
                          />
                          <button
                            onClick={() => {
                              if (vaultPinDraft.length !== 4) {
                                notify('PIN harus 4 digit angka');
                                return;
                              }
                              onChangeConfig({ ...config, vaultPin: vaultPinDraft });
                              setVaultPinDraft('');
                              notify('PIN Brankas diaktifkan');
                            }}
                            className="px-2.5 py-1 rounded bg-[#2563EB] text-white font-semibold"
                          >
                            Simpan
                          </button>
                          {config.vaultPin && (
                            <button
                              onClick={() => {
                                onChangeConfig({ ...config, vaultPin: '' });
                                notify('PIN Brankas dimatikan');
                              }}
                              className="px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B]"
                            >
                              Hapus
                            </button>
                          )}
                        </div>
                      </div>
                    </section>
                  )}

                  {settingsCategory === 'dock' && (
                    <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-2.5">
                      <label className="flex items-center justify-between">
                        <span>Aktifkan Dock</span>
                        <input type="checkbox" checked={config.dockEnabled} onChange={(e) => onChangeConfig({ ...config, dockEnabled: e.target.checked })} className="accent-[#2563EB]" />
                      </label>
                      <label className="flex items-center justify-between">
                        <span>Dock Draggable (Urutkan)</span>
                        <input type="checkbox" checked={config.dockDraggable} onChange={(e) => onChangeConfig({ ...config, dockDraggable: e.target.checked })} className="accent-[#2563EB]" />
                      </label>
                      <label className="flex items-center justify-between">
                        <span>Jumlah Ikon Dock</span>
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
                        <span>Status Bar Kustom (Default OFF)</span>
                        <input type="checkbox" checked={config.showCustomStatusBar} onChange={(e) => onChangeConfig({ ...config, showCustomStatusBar: e.target.checked })} className="accent-[#2563EB]" />
                      </label>
                      <label className="flex items-center justify-between">
                        <span>Notification Badge Hijau</span>
                        <input type="checkbox" checked={config.notificationBadgesEnabled} onChange={(e) => onChangeConfig({ ...config, notificationBadgesEnabled: e.target.checked })} className="accent-[#16A34A]" />
                      </label>
                      <label className="flex items-center justify-between">
                        <span>Posisi Popup My Apps</span>
                        <select
                          value={config.myAppsPopupPosition}
                          onChange={(e) => onChangeConfig({ ...config, myAppsPopupPosition: e.target.value as LauncherConfig['myAppsPopupPosition'] })}
                          className="text-xs px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B] bg-transparent"
                        >
                          <option value="bottom">Bawah (Ibu Jari)</option>
                          <option value="lower">Agak Bawah</option>
                          <option value="center">Tengah</option>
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
                      <div className="pt-2 border-t border-[#E5E7EB] dark:border-[#1E293B] space-y-1.5">
                        <div className="flex items-center justify-between">
                          <span>Warna Aksen</span>
                          <span className="text-[10.5px] font-semibold" style={{ color: accentHex }}>
                            {ACCENT_COLORS.find((c) => c.id === (config.accentColor || 'blue'))?.label || 'Biru'}
                          </span>
                        </div>
                        <div className="flex items-center gap-2">
                          {ACCENT_COLORS.map((opt) => {
                            const selected = (config.accentColor || 'blue') === opt.id;
                            return (
                              <button
                                key={opt.id}
                                type="button"
                                onClick={() => {
                                  onChangeConfig({ ...config, accentColor: opt.id as AccentColorId });
                                  notify(`Warna aksen: ${opt.label}`);
                                }}
                                title={opt.label}
                                className={`w-7 h-7 rounded-full flex items-center justify-center transition-transform ${
                                  selected ? 'scale-110 ring-2 ring-offset-1 ring-slate-400 dark:ring-offset-[#111827]' : 'opacity-85 hover:opacity-100'
                                }`}
                                style={{ backgroundColor: opt.hex }}
                              >
                                {selected && <Check className="w-3.5 h-3.5 text-white" />}
                              </button>
                            );
                          })}
                        </div>
                      </div>
                      <div className="pt-2 border-t border-[#E5E7EB] dark:border-[#1E293B] space-y-2.5">
                        <div className="text-[10px] font-bold uppercase tracking-wider text-[#64748B]">Menu HUD (Radial)</div>
                        <div>
                          <div className="flex justify-between mb-1">
                            <span>Ukuran HUD</span>
                            <span className="tabular-nums font-mono">{config.hudSize ?? 100}%</span>
                          </div>
                          <input
                            type="range"
                            min={70}
                            max={130}
                            value={config.hudSize ?? 100}
                            onChange={(e) => onChangeConfig({ ...config, hudSize: Number(e.target.value) })}
                            className="w-full"
                            style={{ accentColor: accentHex }}
                          />
                        </div>
                        <label className="flex items-center justify-between">
                          <span>Warna Aksen HUD</span>
                          <select
                            value={config.hudColorMode || 'random'}
                            onChange={(e) => onChangeConfig({ ...config, hudColorMode: e.target.value as 'random' | 'accent' })}
                            className="text-xs px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B] bg-transparent"
                          >
                            <option value="random">Random (Warna-warni)</option>
                            <option value="accent">Ikuti Warna Aksen</option>
                          </select>
                        </label>
                      </div>
                    </section>
                  )}

                  {settingsCategory === 'search' && (
                    <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-2.5">
                      <label className="flex items-center justify-between">
                        <span>Posisi Search Bar Home</span>
                        <select
                          value={config.searchBarPosition}
                          onChange={(e) => onChangeConfig({ ...config, searchBarPosition: e.target.value as 'top' | 'bottom' })}
                          className="text-xs px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B] bg-transparent"
                        >
                          <option value="top">Atas</option>
                          <option value="bottom">Bawah (di atas Dock)</option>
                        </select>
                      </label>
                      <label className="flex items-center justify-between">
                        <span>Search Bar Style</span>
                        <select
                          value={config.searchBarStyle}
                          onChange={(e) => onChangeConfig({ ...config, searchBarStyle: e.target.value as LauncherConfig['searchBarStyle'] })}
                          className="text-xs px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B] bg-transparent"
                        >
                          <option value="pill">Pill</option>
                          <option value="pixel">Pixel</option>
                        </select>
                      </label>
                      <div className="pt-1 text-[10.5px] text-[#64748B]">
                        Enter di Search Bar hanya menyembunyikan keyboard jika hasil ditemukan. Geser hasil kiri/kanan untuk pindah tab filter.
                      </div>
                      <button
                        onClick={() => setShowKeywordChecklistModal(true)}
                        className="w-full py-2 rounded-lg bg-[#2563EB] text-white font-semibold"
                      >
                        Checklist Aplikasi Kata → Ikon
                      </button>
                      <button
                        onClick={() => setShowCustomKwModal(true)}
                        className="w-full py-1.5 rounded-lg bg-[#2563EB]/10 text-[#2563EB] font-medium"
                      >
                        Kelola Kata Kustom ({config.customSearchKeywords.length})
                      </button>
                    </section>
                  )}

                  {settingsCategory === 'files' && (
                    <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-2.5">
                      <label className="flex items-center justify-between">
                        <span>Aktifkan File Search</span>
                        <input type="checkbox" checked={config.fileSearchEnabled} onChange={(e) => onChangeConfig({ ...config, fileSearchEnabled: e.target.checked })} className="accent-[#2563EB]" />
                      </label>
                      <div className="p-2.5 rounded-lg bg-[#F1F5F9] dark:bg-[#1E293B] text-[10.5px] space-y-1">
                        <div className="font-semibold">Volume Terdeteksi</div>
                        <div>• Internal Storage (/storage/emulated/0) — Aktif</div>
                        <div>• SD Card / USB OTG — Otomatis dipindai jika terpasang &amp; izin All Files aktif</div>
                      </div>
                      <div className="flex gap-2">
                        <button
                          onClick={() => {
                            if (config.loadingIndicatorMode === 'popup') {
                              simulateLoadingPopup('Memindai Internal, SD Card & OTG...', 750, () => {
                                setFiles(INITIAL_INDEXED_FILES);
                                notify(`Index dibangun ulang: ${INITIAL_INDEXED_FILES.length} file`);
                              });
                            } else {
                              setFiles(INITIAL_INDEXED_FILES);
                              notify(`Index dibangun ulang: ${INITIAL_INDEXED_FILES.length} file`);
                            }
                          }}
                          className="flex-1 py-1.5 rounded-lg bg-[#2563EB]/10 text-[#2563EB] font-medium"
                        >
                          Rebuild Index
                        </button>
                        <button onClick={() => { setFiles([]); notify('Index file dibersihkan'); }} className="flex-1 py-1.5 rounded-lg border border-[#E5E7EB] dark:border-[#1E293B] font-medium">
                          Clear Index
                        </button>
                      </div>
                      <button
                        onClick={() => notify('SAF OpenDocumentTree: pilih folder SD Card / USB OTG')}
                        className="w-full py-1.5 rounded-lg bg-[#2563EB] text-white font-semibold"
                      >
                        Pilih Folder SD Card / USB OTG (SAF)
                      </button>
                    </section>
                  )}

                  {settingsCategory === 'perf' && (
                    <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-2.5">
                      <label className="flex items-center justify-between">
                        <span>Mode Performa RAM</span>
                        <select
                          value={config.performanceMode}
                          onChange={(e) => onChangeConfig({ ...config, performanceMode: e.target.value as 'normal' | 'light' })}
                          className="text-xs px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B] bg-transparent"
                        >
                          <option value="normal">Normal (Cepat, RAM lebih)</option>
                          <option value="light">Ringan (Hemat RAM)</option>
                        </select>
                      </label>
                      <label className="flex items-center justify-between">
                        <span>Tampilan Loading</span>
                        <select
                          value={config.loadingIndicatorMode}
                          onChange={(e) => onChangeConfig({ ...config, loadingIndicatorMode: e.target.value as 'bar' | 'popup' })}
                          className="text-xs px-2 py-1 rounded border border-[#E5E7EB] dark:border-[#1E293B] bg-transparent"
                        >
                          <option value="bar">Loading Bar Tipis</option>
                          <option value="popup">Popup Floating Loading</option>
                        </select>
                      </label>
                      <div className="text-[10.5px] text-[#64748B]">
                        Mode Ringan mencegah bug blank di Dock &amp; Home setelah Refresh RAM dengan pemulihan otomatis disertai popup loading singkat.
                      </div>
                      <button
                        onClick={() => simulateLoadingPopup('Memulihkan Dock & Homescreen...', 900, () => notify('Dock & Homescreen pulih normal'))}
                        className="w-full py-2 rounded-lg bg-[#2563EB]/10 text-[#2563EB] font-semibold flex items-center justify-center gap-1.5"
                      >
                        <RefreshCw className="w-3.5 h-3.5" />
                        <span>Simulasi Pemulihan Refresh RAM</span>
                      </button>
                    </section>
                  )}

                  {settingsCategory === 'perms' && (
                    <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-2">
                      {[
                        { id: 'default_home', title: 'Set Default Launcher', desc: 'Settings.ACTION_HOME_SETTINGS' },
                        { id: 'all_files', title: 'All Files (Internal, SD, OTG)', desc: 'MANAGE_APP_ALL_FILES_ACCESS' },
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
                          className="w-full flex items-center justify-between py-1.5 border-b last:border-b-0 border-[#E5E7EB] dark:border-[#1E293B] text-left"
                        >
                          <div>
                            <div className="font-medium">{p.title}</div>
                            <div className="text-[10px] text-[#64748B] font-mono">{p.desc}</div>
                          </div>
                          <span className={`text-[10.5px] font-semibold ${permissions[p.id] ? 'text-[#16A34A]' : 'text-[#D97706]'}`}>
                            {permissions[p.id] ? 'Sudah' : 'Belum'}
                          </span>
                        </button>
                      ))}
                      <button
                        onClick={() => setShowOnboardingModal(true)}
                        className="w-full mt-2 py-2 rounded-lg bg-[#2563EB]/10 text-[#2563EB] font-semibold"
                      >
                        Buka Ringkasan Setup Izin
                      </button>
                    </section>
                  )}

                  {settingsCategory === 'backup' && (
                    <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-2">
                      <div className="flex gap-2">
                        <button onClick={handleExportJson} className="flex-1 py-2 rounded-lg bg-[#2563EB] text-white font-medium">Export Backup</button>
                        <button onClick={() => fileInputRef.current?.click()} className="flex-1 py-2 rounded-lg bg-[#2563EB]/10 text-[#2563EB] font-medium">Import Backup</button>
                        <input ref={fileInputRef} type="file" accept="application/json,.json" onChange={handleImportFile} className="hidden" />
                      </div>
                      <button onClick={() => setShowUpdateExportModal(true)} className="w-full py-2 rounded-lg bg-[#EEF2FF] dark:bg-[#1E293B] text-[#2563EB] dark:text-[#60A5FA] font-semibold">Cek Update (Wajib Export Dulu)</button>
                      <button onClick={() => { onResetConfig(); notify('Pengaturan direset ke default'); }} className="w-full py-1.5 rounded-lg border border-[#E5E7EB] dark:border-[#1E293B] font-medium">Reset ke Default</button>
                    </section>
                  )}
                </div>
              )}
            </div>
          )}

          {/* HELP & GUIDE SCREEN */}
          {screen === 'help' && (
            <div className="absolute inset-0 z-20 pt-8 bg-[#F6F7F9] dark:bg-[#0B0F17] text-[#111827] dark:text-[#F1F5F9] flex flex-col">
              <div className="px-3 py-2 bg-white dark:bg-[#111827] border-b border-[#E5E7EB] dark:border-[#1E293B] flex items-center gap-2">
                <button onClick={() => setScreen('search')} className="p-1 rounded-full hover:bg-slate-100 dark:hover:bg-slate-800">
                  <ArrowLeft className="w-4 h-4" />
                </button>
                <span className="text-sm font-bold">Panduan Harpa Launcher</span>
              </div>
              <div className="flex-1 overflow-y-auto thin-scroll p-3 space-y-3 text-xs">
                <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-1.5">
                  <div className="font-bold text-[#2563EB]">Cara Pakai Utama &amp; Gesture</div>
                  <div className="text-[11px] text-[#475569] dark:text-[#CBD5E1] leading-relaxed space-y-1">
                    <div>• <strong>Radial HUD (khusus area kosong Home)</strong>: tahan area kosong Home Screen untuk membuka menu cepat. Slider Kecerahan &amp; Volume sekarang kembali ke mode geser normal agar nyaman diatur tanpa terganggu gesture tahan.</div>
                    <div>• <strong>Jam &amp; Tanggal (seperti widget)</strong>: ketuk untuk buka Jam Android; tahan langsung di tulisan/area jam untuk mengaktifkan bingkai edit — <strong>geser (move)</strong> langsung atau tarik sudut <strong>◢</strong> untuk <strong>resize</strong>.</div>
                    <div>• <strong>Pencarian (klik vs tahan)</strong>: ketuk aplikasi langsung buka normal; tahan aplikasi untuk membuka Radial HUD aksi (Buka, Split, Dock, Home, Info, Sembunyi, Hapus).</div>
                    <div>• <strong>Domain langsung ke Chrome</strong>: ketik alamat seperti <code>example.com</code> lalu Enter untuk membuka langsung.</div>
                    <div>• <strong>Swipe &amp; Enter</strong>: geser kiri/kanan di hasil Search untuk pindah tab; tombol Enter hanya menyembunyikan keyboard bila hasil sudah cocok.</div>
                  </div>
                </section>

                <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-1.5">
                  <div className="font-bold text-[#2563EB]">App Drawer, File Viewer &amp; Warna Aksen</div>
                  <div className="text-[11px] text-[#475569] dark:text-[#CBD5E1] leading-relaxed space-y-1">
                    <div>• <strong>Mode Teks Ultra-Minimalis (Hemat RAM)</strong>: App Drawer menjadi <strong>daftar teks murni tanpa ikon</strong>, sedangkan <strong>Home, Folder, Dock, My Apps, &amp; Search</strong> berubah menjadi <strong>rounded square</strong> berhuruf awal sesuai warna aksen. Animasi perbesar huruf di rel A–Z kanan <strong>hanya aktif di Mode Teks</strong>. Minimal RAM <strong>3 GB</strong> · Rekomendasi <strong>4 GB</strong>.</div>
                    <div>• <strong>Warna Aksen (6 pilihan)</strong>: default <strong>Biru</strong>, tersedia Hijau, Ungu, Oranye, Rose, &amp; Toska di Pengaturan → Dock &amp; Tampilan.</div>
                    <div>• <strong>Auto-Organize Kategori</strong>: tampil di dalam App Drawer (bisa ON/OFF &amp; Edit kategori tiap aplikasi).</div>
                    <div>• <strong>Simple Read-Only File Viewer</strong>: mendukung PDF, DOC/DOCX, PPT/PPTX, XLS/XLSX/CSV, gambar, &amp; teks dengan <strong>Zoom In / Zoom Out / Reset</strong>. Klik <strong>nama file</strong> untuk menampilkan floating window lokasi folder. Gambar ditampilkan <strong>langsung di RAM tanpa cache/penyimpanan</strong>.</div>
                    <div>• <strong>Quick Notes (Notesly)</strong>: buka dari Radial HUD → <strong>Notes</strong>. Beranda grid judul + 3–5 kata isi, editor bernomor baris, database lokal Room &amp; ikut backup JSON v3.</div>
                  </div>
                </section>

                <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-2">
                  <div className="font-bold text-[#2563EB]">Daftar Perintah Kata → Ikon</div>
                  <div className="divide-y divide-[#E5E7EB] dark:divide-[#1E293B]">
                    {PRESET_KEYWORDS.map((p) => (
                      <div key={p.key} className="py-1.5">
                        <div className="flex items-center justify-between">
                          <span className="font-semibold text-[11px]">{p.label}</span>
                          <span className="font-mono text-[10px] text-[#2563EB]">{p.example}</span>
                        </div>
                        <div className="text-[10px] text-[#64748B]">{p.desc}</div>
                      </div>
                    ))}
                  </div>
                </section>

                <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-2">
                  <div className="font-bold text-[#2563EB]">Daftar Activity Penting</div>
                  <div className="divide-y divide-[#E5E7EB] dark:divide-[#1E293B]">
                    {HELP_ACTIVITIES_GUIDE.map((a) => (
                      <div key={a.cls} className="py-1.5">
                        <div className="font-semibold text-[11px]">{a.title}</div>
                        <div className="font-mono text-[9.5px] text-[#2563EB] truncate">{a.cls}</div>
                        <div className="text-[10px] text-[#64748B]">{a.desc}</div>
                      </div>
                    ))}
                  </div>
                </section>

                <section className="bg-white dark:bg-[#111827] rounded-xl p-3 border border-[#E5E7EB] dark:border-[#1E293B] space-y-1">
                  <div className="font-bold text-[#2563EB]">Performa, Stabilitas &amp; Backup</div>
                  <div className="text-[11px] text-[#475569] dark:text-[#CBD5E1] leading-relaxed">
                    • File Search mencakup Internal Storage, <strong>SD Card</strong>, dan <strong>USB OTG</strong> (indeks periodik via <strong>WorkManager</strong>).<br />
                    • Cache ikon memakai <strong>LruCache</strong> dan state Home/Dock disimpan di <strong>ViewModel</strong> (aman saat Clear Recent).<br />
                    • <strong>Badge Hijau</strong> notifikasi belum dibuka &amp; widget drag-pindah / drag-resize.<br />
                    • Pengaturan grid ala Windows &amp; Export/Import Backup JSON v3 (mencakup Quick Notes).
                  </div>
                </section>
              </div>
            </div>
          )}

          {/* ABOUT SCREEN */}
          {screen === 'about' && (
            <div className="absolute inset-0 z-20 pt-8 bg-[#F6F7F9] dark:bg-[#0B0F17] text-[#111827] dark:text-[#F1F5F9] flex flex-col">
              <div className="px-3 py-2 bg-white dark:bg-[#111827] border-b border-[#E5E7EB] dark:border-[#1E293B] flex items-center gap-2">
                <button onClick={() => setScreen('settings')} className="p-1 rounded-full hover:bg-slate-100 dark:hover:bg-slate-800">
                  <ArrowLeft className="w-4 h-4" />
                </button>
                <span className="text-sm font-bold">Tentang</span>
              </div>
              <div className="flex-1 overflow-y-auto p-5 text-xs space-y-2.5">
                <div className="w-14 h-14 mx-auto rounded-2xl bg-[#2563EB] text-white font-extrabold text-2xl flex items-center justify-center shadow mb-4">H</div>
                <div><strong>Nama Aplikasi:</strong> Harpa Launcher</div>
                <div><strong>Versi:</strong> 1.0.3 (4)</div>
                <div><strong>Author:</strong> harissabtulibur</div>
                <div className="leading-relaxed text-[#64748B]">
                  Launcher Android ringan &amp; cepat dengan folder drag-and-drop, Radial HUD, Activity Launcher, badge notifikasi hijau, jam &amp; dock draggable, custom kata → ikon, pemindai SD/OTG, dan backup/restore lengkap.
                </div>
                <div className="pt-4 space-y-2">
                  <button onClick={() => setShowUpdateExportModal(true)} className="w-full py-2 rounded-lg bg-[#2563EB] text-white font-medium">Cek Update</button>
                  <a href="https://github.com/harissabtulibur/Harpa-Launcher" target="_blank" rel="noreferrer" className="block w-full py-2 rounded-lg border border-[#E5E7EB] dark:border-[#1E293B] text-center font-medium">Buka GitHub Harpa-Launcher</a>
                </div>
              </div>
            </div>
          )}

          {/* FLOATING HOME SCREEN FOLDER (non-popup glass card with transparency) */}
          {openFolder && (() => {
            const folderAlpha = Math.max(0, Math.min(1, (100 - (config.folderTransparency ?? 15)) / 100));
            return (
              <div
                className="absolute inset-0 z-30 flex items-center justify-center p-5"
                style={{ backgroundColor: `rgba(0, 0, 0, ${(folderAlpha * 0.28).toFixed(2)})` }}
                onClick={() => setOpenFolderId(null)}
              >
                <div
                  className="w-full text-white rounded-3xl p-4 space-y-3 shadow-2xl border backdrop-blur-md"
                  style={{
                    backgroundColor: `rgba(15, 23, 42, ${folderAlpha.toFixed(2)})`,
                    borderColor: `${accentHex}88`,
                  }}
                  onClick={(e) => e.stopPropagation()}
                >
                  <div className="flex items-center gap-2">
                    <input
                      value={folderNameDraft}
                      onChange={(e) => setFolderNameDraft(e.target.value)}
                      className="flex-1 text-sm font-bold bg-transparent text-white border-b border-transparent focus:outline-none"
                      style={{ borderBottomColor: `${accentHex}99` }}
                    />
                    <button
                      onClick={() => {
                        setFolders((prev) =>
                          prev.map((f) => (f.id === openFolder.id ? { ...f, name: folderNameDraft.trim() || f.name } : f))
                        );
                        notify('Nama folder disimpan');
                      }}
                      className="text-xs font-semibold px-2 py-1 rounded-lg hover:bg-white/10"
                      style={{ color: accentHex }}
                    >
                      Simpan
                    </button>
                    <button
                      onClick={() => setOpenFolderId(null)}
                      className="w-7 h-7 rounded-full hover:bg-white/10 flex items-center justify-center text-white/80"
                      aria-label="Tutup folder"
                    >
                      <X className="w-4 h-4" />
                    </button>
                  </div>
                  <div className="border-t border-white/15 pt-3 grid grid-cols-4 gap-3">
                    {openFolder.packageNames.map((pkg) => {
                      const app = INITIAL_APPS.find((a) => a.packageName === pkg);
                      if (!app) return null;
                      return (
                        <div key={pkg} className="flex flex-col items-center gap-1 relative">
                          <button
                            onClick={() => {
                              trackAndOpenApp(app);
                              setOpenFolderId(null);
                            }}
                            className={`w-11 h-11 ${iconRadiusClass} flex items-center justify-center shadow`}
                            style={{ backgroundColor: app.color }}
                          >
                            {renderAppIcon(app.iconKey)}
                          </button>
                          <button
                            onClick={() => removeAppFromFolder(openFolder.id, pkg)}
                            className="absolute -top-1 -right-1 w-4 h-4 rounded-full bg-slate-900/90 border border-white/30 text-white flex items-center justify-center text-[9px]"
                            title="Keluarkan dari folder"
                          >
                            <X className="w-2.5 h-2.5" />
                          </button>
                          <span className="text-[10px] text-white/95 truncate max-w-full">{app.label}</span>
                        </div>
                      );
                    })}
                  </div>
                  <div className="text-[10px] text-center text-white/65 pt-0.5">
                    Ketuk ikon × untuk keluarkan • Ketuk luar untuk tutup
                  </div>
                </div>
              </div>
            );
          })()}

          {/* MY APPS GRID POPUP (thumb-reachable bottom / lower / center) */}
          {showMyAppsModal && (
            <div
              className={`absolute inset-0 z-30 bg-black/55 flex justify-center px-3 ${
                config.myAppsPopupPosition === 'center'
                  ? 'items-center'
                  : config.myAppsPopupPosition === 'lower'
                  ? 'items-end pb-28'
                  : 'items-end pb-5'
              }`}
              onClick={() => setShowMyAppsModal(false)}
            >
              <div className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-2xl p-4 space-y-3 shadow-2xl" onClick={(e) => e.stopPropagation()}>
                <div className="flex items-center justify-between gap-2">
                  <div>
                    <div className="text-sm font-bold">My Apps</div>
                    <div className="text-[10px] text-[#64748B]">Atur grid &amp; posisi agar terjangkau ibu jari</div>
                  </div>
                  <div className="flex items-center gap-1">
                    <button
                      onClick={() => {
                        const next =
                          config.myAppsPopupPosition === 'bottom'
                            ? 'lower'
                            : config.myAppsPopupPosition === 'lower'
                            ? 'center'
                            : 'bottom';
                        onChangeConfig({ ...config, myAppsPopupPosition: next });
                      }}
                      className="px-2 py-1 rounded-lg border border-[#E5E7EB] dark:border-[#334155] text-[10px] font-semibold"
                    >
                      {config.myAppsPopupPosition === 'bottom'
                        ? 'Bawah'
                        : config.myAppsPopupPosition === 'lower'
                        ? 'Agak Bawah'
                        : 'Tengah'}
                    </button>
                    <button
                      onClick={() => setMyAppsCols((c) => (c === 3 ? 4 : c === 4 ? 5 : 3))}
                      className="px-2 py-1 rounded-lg border border-[#E5E7EB] dark:border-[#334155] text-[10px] font-semibold"
                    >
                      {myAppsCols}k
                    </button>
                    <button
                      onClick={() => { setShowMyAppsModal(false); setShowAddMyAppsPicker(true); }}
                      className="px-2 py-1 rounded-lg bg-[#2563EB] text-white text-[10px] font-semibold"
                    >
                      +
                    </button>
                  </div>
                </div>
                {myAppsPkgs.length === 0 ? (
                  <div className="text-center text-[11px] text-[#64748B] py-8">Belum ada aplikasi di My Apps.</div>
                ) : (
                  <div
                    className="grid gap-3 max-h-[260px] overflow-y-auto py-1"
                    style={{ gridTemplateColumns: `repeat(${myAppsCols}, minmax(0, 1fr))` }}
                  >
                    {myAppsPkgs.map((pkg) => {
                      const app = INITIAL_APPS.find((a) => a.packageName === pkg);
                      if (!app) return null;
                      return (
                        <div key={pkg} className="relative flex flex-col items-center gap-1">
                          <button
                            onClick={() => setMyAppsPkgs((prev) => prev.filter((p) => p !== pkg))}
                            className="absolute -top-1 right-0 w-4 h-4 rounded-full bg-black/50 text-white flex items-center justify-center"
                            title="Hapus dari My Apps"
                          >
                            <X className="w-2.5 h-2.5" />
                          </button>
                          <button
                            onClick={() => { trackAndOpenApp(app); setShowMyAppsModal(false); }}
                            className="flex flex-col items-center gap-1"
                          >
                            {config.ultraMinimalMode ? (
                              renderMonogramBox(app.label, myAppsCols >= 5 ? 36 : 42, {
                                badge: renderGreenBadge(unreadBadges[app.packageName] || 0),
                              })
                            ) : (
                              <div
                                className={`relative ${iconRadiusClass} flex items-center justify-center shadow`}
                                style={{
                                  backgroundColor: app.color,
                                  width: myAppsCols >= 5 ? 36 : 42,
                                  height: myAppsCols >= 5 ? 36 : 42,
                                }}
                              >
                                {renderAppIcon(app.iconKey, myAppsCols >= 5 ? 'w-4 h-4' : 'w-5 h-5')}
                                {renderGreenBadge(unreadBadges[app.packageName] || 0)}
                              </div>
                            )}
                            <span className="text-[10px] truncate max-w-[60px]">{app.label}</span>
                          </button>
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>
            </div>
          )}

          {/* ADD MY APPS PICKER */}
          {showAddMyAppsPicker && (
            <div className="absolute inset-0 z-30 bg-black/55 flex items-center justify-center p-4" onClick={() => setShowAddMyAppsPicker(false)}>
              <div className="w-full max-h-[420px] flex flex-col bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-2xl p-4 space-y-3" onClick={(e) => e.stopPropagation()}>
                <div className="flex items-center justify-between">
                  <div>
                    <div className="text-sm font-bold">Pilih My Apps</div>
                    <div className="text-[10.5px] text-[#64748B]">Ketuk untuk tambah / lepas</div>
                  </div>
                  <button onClick={() => setShowAddMyAppsPicker(false)}><X className="w-4 h-4" /></button>
                </div>
                <div className="flex-1 overflow-y-auto grid grid-cols-4 gap-3 pr-1">
                  {visibleApps.map((app) => {
                    const saved = myAppsPkgs.includes(app.packageName);
                    return (
                      <button
                        key={app.packageName}
                        onClick={() => {
                          setMyAppsPkgs((prev) =>
                            saved ? prev.filter((p) => p !== app.packageName) : [...prev, app.packageName]
                          );
                          notify(saved ? `${app.label} dilepas` : `${app.label} masuk My Apps`);
                        }}
                        className="flex flex-col items-center gap-1 relative"
                      >
                        <div className={`w-10 h-10 ${iconRadiusClass} flex items-center justify-center shadow ${saved ? 'ring-2 ring-[#FBBF24]' : ''}`} style={{ backgroundColor: app.color }}>
                          {renderAppIcon(app.iconKey)}
                        </div>
                        <span className="text-[10px] truncate max-w-full">{app.label}</span>
                      </button>
                    );
                  })}
                </div>
              </div>
            </div>
          )}

          {/* ACTIVITY LAUNCHER FLOATING DETAIL DIALOG */}
          {selectedActivity && (
            <div className="absolute inset-0 z-30 bg-black/60 backdrop-blur-sm flex items-center justify-center p-4" onClick={() => setSelectedActivity(null)}>
              <div className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-2xl p-4 text-xs space-y-3 shadow-2xl" onClick={(e) => e.stopPropagation()}>
                <div className="flex items-center gap-3">
                  <div className="w-10 h-10 rounded-xl bg-violet-500/15 flex items-center justify-center shrink-0">
                    <Layers className="w-5 h-5 text-[#7C3AED]" />
                  </div>
                  <div className="min-w-0">
                    <div className="font-bold text-sm truncate">{selectedActivity.activityLabel}</div>
                    <div className="text-[10.5px] text-[#2563EB] font-semibold">
                      {selectedActivity.exported ? 'Exported' : 'System'} · {selectedActivity.appLabel}
                    </div>
                  </div>
                </div>
                <div className="rounded-xl bg-[#F6F7F9] dark:bg-[#0B0F17] p-3 space-y-2 border border-[#E5E7EB] dark:border-[#1E293B]">
                  <div>
                    <div className="text-[10px] text-[#64748B]">Nama Paket</div>
                    <div className="font-mono text-[11px] break-all">{selectedActivity.packageName}</div>
                  </div>
                  <div>
                    <div className="text-[10px] text-[#64748B]">Kelas Aktivitas</div>
                    <div className="font-mono text-[10.5px] break-all">{selectedActivity.activityName}</div>
                  </div>
                </div>
                <button
                  onClick={() => {
                    notify(`Meluncurkan ${selectedActivity.activityLabel} (${getShortClass(selectedActivity.packageName, selectedActivity.activityName)})`);
                    setSelectedActivity(null);
                    setScreen('home');
                  }}
                  className="w-full py-2.5 rounded-xl bg-[#2563EB] text-white font-semibold"
                >
                  Luncurkan Aktivitas
                </button>
                <button
                  onClick={() => {
                    const id = `act_${selectedActivity.packageName}_${selectedActivity.activityName.slice(-12)}`;
                    setPinnedShortcuts((prev) =>
                      prev.some((x) => x.id === id)
                        ? prev
                        : [...prev, { id, label: selectedActivity.activityLabel, packageName: selectedActivity.packageName, activityName: selectedActivity.activityName }]
                    );
                    addAppToFirstFreeSlot(id);
                    notify(`Pintasan '${selectedActivity.activityLabel}' ditambahkan ke Home`);
                    setSelectedActivity(null);
                  }}
                  className="w-full py-2.5 rounded-xl bg-[#EEF2FF] dark:bg-[#1E293B] text-[#2563EB] dark:text-[#60A5FA] font-semibold"
                >
                  Buat Pintasan ke Home
                </button>
              </div>
            </div>
          )}

          {/* INDIVIDUAL CLOCK / DATE RESIZE DIALOG */}
          {resizingTarget && (
            <div className="absolute inset-0 z-30 bg-black/55 flex items-center justify-center p-4" onClick={() => setResizingTarget(null)}>
              <div className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-2xl p-4 text-xs space-y-3" onClick={(e) => e.stopPropagation()}>
                <div className="font-bold text-sm">
                  {resizingTarget === 'clock' ? 'Ubah Ukuran Jam' : 'Ubah Ukuran Tanggal'}
                </div>
                <div className="text-center font-mono text-base font-bold text-[#2563EB]">
                  {resizingTarget === 'clock' ? `${clockSizePx} sp` : `${dateSizePx} sp`}
                </div>
                <input
                  type="range"
                  min={resizingTarget === 'clock' ? 18 : 9}
                  max={resizingTarget === 'clock' ? 56 : 22}
                  value={resizingTarget === 'clock' ? clockSizePx : dateSizePx}
                  onChange={(e) => {
                    const v = Number(e.target.value);
                    if (resizingTarget === 'clock') setClockSizePx(v);
                    else setDateSizePx(v);
                  }}
                  className="w-full accent-[#2563EB]"
                />
                <div className="flex justify-end gap-2">
                  <button
                    onClick={() => {
                      if (resizingTarget === 'clock') setClockSizePx(26);
                      else setDateSizePx(11);
                    }}
                    className="px-3 py-1.5 rounded-lg border border-[#E5E7EB] dark:border-[#334155]"
                  >
                    Reset
                  </button>
                  <button onClick={() => setResizingTarget(null)} className="px-3 py-1.5 rounded-lg bg-[#2563EB] text-white font-semibold">
                    Selesai
                  </button>
                </div>
              </div>
            </div>
          )}

          {/* PIN TO DOCK PICKER (hard max 7!) */}
          {showPinDockPicker && (
            <div className="absolute inset-0 z-30 bg-black/55 flex items-center justify-center p-4" onClick={() => setShowPinDockPicker(false)}>
              <div className="w-full max-h-[380px] flex flex-col bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-2xl p-4 space-y-3" onClick={(e) => e.stopPropagation()}>
                <div className="flex items-center justify-between">
                  <div className="text-sm font-bold">Pin Aplikasi ke Dock ({dockApps.length}/7)</div>
                  <button onClick={() => setShowPinDockPicker(false)}><X className="w-4 h-4" /></button>
                </div>
                <div className="flex-1 overflow-y-auto grid grid-cols-4 gap-3">
                  {visibleApps.filter((a) => !dockPkgs.includes(a.packageName)).map((app) => (
                    <button
                      key={app.packageName}
                      onClick={() => {
                        if (dockPkgs.length >= 7) {
                          notify('Dock sudah penuh (maksimal 7 ikon)');
                          return;
                        }
                        setDockPkgs((prev) => [...prev, app.packageName].slice(0, 7));
                        notify(`${app.label} di-pin ke Dock (${Math.min(7, dockPkgs.length + 1)}/7)`);
                        setShowPinDockPicker(false);
                      }}
                      className="flex flex-col items-center gap-1"
                    >
                      <div className={`w-10 h-10 ${iconRadiusClass} flex items-center justify-center shadow`} style={{ backgroundColor: app.color }}>
                        {renderAppIcon(app.iconKey)}
                      </div>
                      <span className="text-[10px] truncate max-w-full">{app.label}</span>
                    </button>
                  ))}
                </div>
              </div>
            </div>
          )}

          {/* LAUNCH MODE CHOOSER (Normal / Split Screen) */}
          {launchModeApp && (
            <div className="absolute inset-0 z-30 bg-black/55 flex items-center justify-center p-4" onClick={() => setLaunchModeApp(null)}>
              <div className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-2xl p-4 text-xs space-y-2.5" onClick={(e) => e.stopPropagation()}>
                <div className="font-bold text-sm">Buka {launchModeApp.label}</div>
                <button onClick={() => { trackAndOpenApp(launchModeApp, 'Normal'); setLaunchModeApp(null); setScreen('home'); }} className="w-full py-2.5 rounded-lg bg-[#2563EB] text-white font-semibold">Normal</button>
                <button onClick={() => { trackAndOpenApp(launchModeApp, 'Split Screen'); setLaunchModeApp(null); setScreen('home'); }} className="w-full py-2.5 rounded-lg bg-[#F6F7F9] dark:bg-[#1E293B] font-semibold">Split Screen</button>
              </div>
            </div>
          )}

          {/* CUSTOM KEYWORD -> APP ICON MANAGER */}
          {showCustomKwModal && (
            <div className="absolute inset-0 z-30 bg-black/55 flex items-center justify-center p-4" onClick={() => setShowCustomKwModal(false)}>
              <div className="w-full max-h-[460px] flex flex-col bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-2xl p-4 text-xs space-y-3" onClick={(e) => e.stopPropagation()}>
                <div className="flex items-center justify-between">
                  <div className="font-bold text-sm">Kata → Ikon Kustom</div>
                  <button onClick={() => setShowCustomKwModal(false)}><X className="w-4 h-4" /></button>
                </div>
                <div className="max-h-36 overflow-y-auto divide-y divide-[#E5E7EB] dark:divide-[#1E293B]">
                  {config.customSearchKeywords.length === 0 ? (
                    <div className="py-3 text-center text-[#64748B]">Belum ada kata kustom.</div>
                  ) : (
                    config.customSearchKeywords.map((ck) => {
                      const app = INITIAL_APPS.find((a) => a.packageName === ck.packageName);
                      return (
                        <div key={ck.keyword} className="py-2 flex items-center justify-between gap-2">
                          <div className="min-w-0">
                            <div className="font-semibold font-mono truncate">{ck.keyword} → {app?.label || ck.packageName}</div>
                            {ck.urlTemplate && <div className="text-[10px] text-[#64748B] truncate">{ck.urlTemplate}</div>}
                          </div>
                          <button
                            onClick={() =>
                              onChangeConfig({
                                ...config,
                                customSearchKeywords: config.customSearchKeywords.filter((x) => x.keyword !== ck.keyword),
                              })
                            }
                            className="text-[#DC2626] font-semibold px-1.5"
                          >
                            Hapus
                          </button>
                        </div>
                      );
                    })
                  )}
                </div>
                <div className="space-y-2 pt-2 border-t border-[#E5E7EB] dark:border-[#1E293B]">
                  <input
                    value={newKwText}
                    onChange={(e) => setNewKwText(e.target.value)}
                    placeholder="Kata kunci (mis. chatgpt)"
                    className="w-full px-2.5 py-1.5 rounded-lg border border-[#E5E7EB] dark:border-[#334155] bg-transparent"
                  />
                  <select
                    value={newKwPkg}
                    onChange={(e) => setNewKwPkg(e.target.value)}
                    className="w-full px-2.5 py-1.5 rounded-lg border border-[#E5E7EB] dark:border-[#334155] bg-white dark:bg-[#111827]"
                  >
                    {INITIAL_APPS.map((a) => (
                      <option key={a.packageName} value={a.packageName}>{a.label}</option>
                    ))}
                  </select>
                  <input
                    value={newKwUrl}
                    onChange={(e) => setNewKwUrl(e.target.value)}
                    placeholder="Template URL opsional ({query})"
                    className="w-full px-2.5 py-1.5 rounded-lg border border-[#E5E7EB] dark:border-[#334155] bg-transparent"
                  />
                  <button
                    onClick={() => {
                      const kw = newKwText.trim().toLowerCase();
                      if (!kw) { notify('Kata kunci tidak boleh kosong'); return; }
                      const next = [
                        ...config.customSearchKeywords.filter((x) => x.keyword.toLowerCase() !== kw),
                        { keyword: kw, packageName: newKwPkg, urlTemplate: newKwUrl.trim() || undefined },
                      ];
                      onChangeConfig({ ...config, customSearchKeywords: next });
                      setNewKwText('');
                      setNewKwUrl('');
                      notify(`Kata "${kw}" ditambahkan`);
                    }}
                    className="w-full py-2 rounded-lg bg-[#2563EB] text-white font-semibold"
                  >
                    Simpan Kata Kustom
                  </button>
                </div>
              </div>
            </div>
          )}

          {/* MANDATORY EXPORT BEFORE UPDATE MODAL */}
          {showUpdateExportModal && (
            <div className="absolute inset-0 z-30 bg-black/55 flex items-center justify-center p-4" onClick={() => setShowUpdateExportModal(false)}>
              <div className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-2xl p-4 text-xs space-y-3" onClick={(e) => e.stopPropagation()}>
                <div className="font-bold text-sm">Export Backup Wajib Sebelum Update</div>
                <p className="text-[#64748B] leading-relaxed">
                  Sebelum memasang versi baru Harpa Launcher, export seluruh layout Home, Dock, folder, ukuran/posisi jam, kata kustom, dan pengaturan ke file JSON agar bisa di-import kembali setelah install ulang.
                </p>
                <div className="flex flex-col gap-2">
                  <button
                    onClick={() => { handleExportJson(); setShowUpdateExportModal(false); }}
                    className="w-full py-2 rounded-lg bg-[#2563EB] text-white font-semibold"
                  >
                    Export Backup &amp; Cek Update
                  </button>
                  <button
                    onClick={() => { setShowUpdateExportModal(false); notify('Versi terbaru sudah terpasang (1.0.3)'); }}
                    className="w-full py-2 rounded-lg border border-[#E5E7EB] dark:border-[#334155] font-medium"
                  >
                    Sudah Export, Cek Rilis
                  </button>
                </div>
              </div>
            </div>
          )}

          {/* FOLDER CONTEXT EDIT MENU */}
          {folderMenuId && (() => {
            const fm = folders.find((f) => f.id === folderMenuId);
            if (!fm) return null;
            return (
              <div className="absolute inset-0 z-30 bg-black/55 flex items-end" onClick={() => setFolderMenuId(null)}>
                <div className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-t-3xl p-4 text-xs space-y-2" onClick={(e) => e.stopPropagation()}>
                  <div className="font-bold text-sm">{fm.name}</div>
                  <div className="flex gap-2">
                    <input
                      value={folderNameDraft}
                      onChange={(e) => setFolderNameDraft(e.target.value)}
                      className="flex-1 px-2.5 py-1.5 rounded-lg border border-[#E5E7EB] dark:border-[#334155] bg-transparent"
                      placeholder="Ubah nama folder..."
                    />
                    <button
                      onClick={() => {
                        setFolders((prev) => prev.map((f) => (f.id === fm.id ? { ...f, name: folderNameDraft.trim() || f.name } : f)));
                        notify('Nama folder diperbarui');
                        setFolderMenuId(null);
                      }}
                      className="px-3 py-1.5 rounded-lg bg-[#2563EB] text-white font-semibold"
                    >
                      Simpan
                    </button>
                  </div>
                  <div className="divide-y divide-[#E5E7EB] dark:divide-[#1E293B]">
                    <button onClick={() => { openFolderDialog(fm); setFolderMenuId(null); }} className="w-full py-2.5 text-left">Buka Folder</button>
                    <button onClick={() => { dissolveFolder(fm.id); setFolderMenuId(null); }} className="w-full py-2.5 text-left">Bubarkan Folder</button>
                    <button onClick={() => {
                      setFolders((prev) => prev.filter((f) => f.id !== fm.id));
                      setHomePlacements((prev) => { const n = { ...prev }; delete n[fm.id]; return n; });
                      notify('Folder dihapus dari Home');
                      setFolderMenuId(null);
                    }} className="w-full py-2.5 text-left text-[#DC2626]">Hapus Folder</button>
                  </div>
                </div>
              </div>
            );
          })()}

          {/* WALLPAPER PICKER */}
          {showWallpaperPicker && (
            <div className="absolute inset-0 z-30 bg-black/50 flex items-end" onClick={() => setShowWallpaperPicker(false)}>
              <div className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-t-3xl p-4" onClick={(e) => e.stopPropagation()}>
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
                      className={`rounded-xl overflow-hidden border-2 transition-colors ${config.wallpaperId === wp.id ? 'border-[#2563EB]' : 'border-transparent'}`}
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
              <div className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-t-3xl p-4 text-xs" onClick={(e) => e.stopPropagation()}>
                <div className="flex items-center gap-3 pb-3 border-b border-[#E5E7EB] dark:border-[#1E293B]">
                  <div className={`w-9 h-9 ${iconRadiusClass} flex items-center justify-center`} style={{ backgroundColor: selectedAppMenu.color }}>
                    {renderAppIcon(selectedAppMenu.iconKey)}
                  </div>
                  <div>
                    <div className="font-bold">{selectedAppMenu.label}</div>
                    <div className="text-[10.5px] text-[#64748B]">{selectedAppMenu.packageName}</div>
                  </div>
                </div>
                {selectedAppMenu.shortcuts.length > 0 && (
                  <div className="py-2.5 border-b border-[#E5E7EB] dark:border-[#1E293B] space-y-1">
                    <div className="text-[10px] font-semibold text-[#64748B]">Pintasan Aplikasi</div>
                    <div className="flex flex-wrap gap-1.5">
                      {selectedAppMenu.shortcuts.map((sc) => (
                        <button
                          key={sc}
                          onClick={() => {
                            notify(`${selectedAppMenu.label}: ${sc}`);
                            setSelectedAppMenu(null);
                          }}
                          className="px-2.5 py-1 rounded-full bg-[#2563EB]/10 text-[#2563EB] text-[10.5px] font-medium hover:bg-[#2563EB]/20"
                        >
                          {sc}
                        </button>
                      ))}
                    </div>
                  </div>
                )}
                <div className="divide-y divide-[#E5E7EB] dark:divide-[#1E293B]">
                  <button onClick={() => { trackAndOpenApp(selectedAppMenu, 'Normal'); setSelectedAppMenu(null); }} className="w-full py-2.5 text-left">Buka Normal</button>
                  <button onClick={() => { trackAndOpenApp(selectedAppMenu, 'Split Screen'); setSelectedAppMenu(null); }} className="w-full py-2.5 text-left">Buka Split Screen</button>
                  <button
                    onClick={() => {
                      const pinned = dockPkgs.includes(selectedAppMenu.packageName);
                      if (pinned) {
                        setDockPkgs((prev) => prev.filter((p) => p !== selectedAppMenu.packageName));
                        notify(`${selectedAppMenu.label} di-unpin dari Dock`);
                      } else if (dockPkgs.length >= 7) {
                        notify('Dock sudah penuh (maksimal 7 ikon)');
                      } else {
                        setDockPkgs((prev) => [...prev, selectedAppMenu.packageName]);
                        notify(`${selectedAppMenu.label} di-pin ke Dock`);
                      }
                      setSelectedAppMenu(null);
                    }}
                    className="w-full py-2.5 text-left"
                  >
                    {dockPkgs.includes(selectedAppMenu.packageName) ? 'Unpin dari Dock' : 'Pin ke Dock'}
                  </button>
                  <button onClick={() => { setAppInfoModal(selectedAppMenu); setSelectedAppMenu(null); }} className="w-full py-2.5 text-left">Info Aplikasi</button>
                  <button onClick={() => { notify(`Permintaan uninstall ${selectedAppMenu.label}`); setSelectedAppMenu(null); }} className="w-full py-2.5 text-left text-[#DC2626]">Uninstall</button>
                  <button
                    onClick={() => {
                      addAppToFirstFreeSlot(selectedAppMenu.packageName);
                      notify(`${selectedAppMenu.label} ditambahkan ke Home`);
                      setSelectedAppMenu(null);
                    }}
                    className="w-full py-2.5 text-left"
                  >
                    Tambah ke Home
                  </button>
                  <button
                    onClick={() => {
                      onChangeConfig({ ...config, hiddenApps: [...config.hiddenApps, selectedAppMenu.packageName] });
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
              <div className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-2xl p-4 text-xs space-y-3" onClick={(e) => e.stopPropagation()}>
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
                  <button onClick={() => { trackAndOpenApp(appInfoModal); setAppInfoModal(null); }} className="py-2 rounded-lg bg-[#2563EB] text-white font-medium">Buka</button>
                  <button onClick={() => { notify(`Uninstall ${appInfoModal.label}`); setAppInfoModal(null); }} className="py-2 rounded-lg border border-[#E5E7EB] dark:border-[#1E293B] font-medium">Uninstall</button>
                  <button onClick={() => { notify(`Force Stop ${appInfoModal.label}`); setAppInfoModal(null); }} className="py-2 rounded-lg bg-[#F6F7F9] dark:bg-[#1E293B] font-medium">Force Stop</button>
                  <button onClick={() => { notify(`Cache ${appInfoModal.label} dibersihkan`); setAppInfoModal(null); }} className="py-2 rounded-lg bg-[#F6F7F9] dark:bg-[#1E293B] font-medium">Clear Cache</button>
                </div>
                <div className="pt-1 border-t border-[#E5E7EB] dark:border-[#1E293B]">
                  <div className="text-[11px] font-bold text-[#2563EB] mb-1">App Shortcuts</div>
                  {appInfoModal.shortcuts.map((sc) => (
                    <button key={sc} onClick={() => { notify(`Shortcut: ${sc}`); setAppInfoModal(null); }} className="block w-full text-left py-1.5 hover:text-[#2563EB]">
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
              <div className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-t-3xl p-4 text-xs" onClick={(e) => e.stopPropagation()}>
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
              <div className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-2xl p-4 text-xs space-y-3" onClick={(e) => e.stopPropagation()}>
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

          {/* KEYWORD -> ICON CHECKLIST MODAL */}
          {showKeywordChecklistModal && (
            <div className="absolute inset-0 z-40 bg-black/55 flex items-center justify-center p-4" onClick={() => setShowKeywordChecklistModal(false)}>
              <div className="w-full max-h-[80%] bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-2xl p-4 flex flex-col gap-2.5 text-xs" onClick={(e) => e.stopPropagation()}>
                <div className="flex items-center justify-between">
                  <div className="font-bold text-sm">Checklist Kata → Ikon</div>
                  <button onClick={() => setShowKeywordChecklistModal(false)} className="p-1 rounded-full hover:bg-slate-100 dark:hover:bg-slate-800">
                    <X className="w-4 h-4" />
                  </button>
                </div>
                <div className="overflow-y-auto thin-scroll space-y-1.5 pr-1">
                  <div className="text-[10.5px] font-bold text-[#2563EB]">Preset Bawaan</div>
                  {PRESET_KEYWORDS.map((p) => {
                    const enabled = !config.disabledBuiltInKeywords.includes(p.key);
                    return (
                      <label key={p.key} className="flex items-center justify-between py-1 px-2 rounded-lg bg-[#F8FAFC] dark:bg-[#1E293B]">
                        <div>
                          <div className="font-medium text-[11px]">{p.label}</div>
                          <div className="text-[9.5px] text-[#64748B] font-mono">{p.aliases.join(', ')}</div>
                        </div>
                        <input
                          type="checkbox"
                          checked={enabled}
                          onChange={(e) => {
                            const next = e.target.checked
                              ? config.disabledBuiltInKeywords.filter((k) => k !== p.key)
                              : [...config.disabledBuiltInKeywords, p.key];
                            onChangeConfig({ ...config, disabledBuiltInKeywords: next });
                          }}
                          className="accent-[#2563EB]"
                        />
                      </label>
                    );
                  })}
                  <div className="text-[10.5px] font-bold text-[#2563EB] pt-2">Aplikasi Terpasang</div>
                  {INITIAL_APPS.slice(0, 10).map((app) => {
                    const enabled = config.enabledKeywordPackages.includes(app.packageName);
                    return (
                      <label key={app.packageName} className="flex items-center justify-between py-1 px-2 rounded-lg bg-[#F8FAFC] dark:bg-[#1E293B]">
                        <div className="flex items-center gap-2 min-w-0">
                          <span className="w-5 h-5 rounded flex items-center justify-center shrink-0" style={{ backgroundColor: app.color }}>
                            {renderAppIcon(app.iconKey, 'w-3 h-3')}
                          </span>
                          <span className="text-[11px] truncate">{app.label}</span>
                        </div>
                        <input
                          type="checkbox"
                          checked={enabled}
                          onChange={(e) => {
                            const next = e.target.checked
                              ? [...config.enabledKeywordPackages, app.packageName]
                              : config.enabledKeywordPackages.filter((pkg) => pkg !== app.packageName);
                            onChangeConfig({ ...config, enabledKeywordPackages: next });
                          }}
                          className="accent-[#2563EB]"
                        />
                      </label>
                    );
                  })}
                </div>
                <button
                  onClick={() => {
                    setShowKeywordChecklistModal(false);
                    notify('Checklist kata → ikon disimpan');
                  }}
                  className="w-full py-2 rounded-lg bg-[#2563EB] text-white font-semibold"
                >
                  Simpan
                </button>
              </div>
            </div>
          )}

          {/* CONSOLIDATED QUICK EDIT HOME SHEET */}
          {showQuickEditSheet && (
            <div className="absolute inset-0 z-40 bg-black/50 flex items-end" onClick={() => setShowQuickEditSheet(false)}>
              <div className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-t-3xl p-4 text-xs space-y-3" onClick={(e) => e.stopPropagation()}>
                <div className="flex items-center justify-between">
                  <span className="font-bold text-sm">Edit Beranda Cepat</span>
                  <button onClick={() => setShowQuickEditSheet(false)} className="p-1 rounded-full hover:bg-slate-100 dark:hover:bg-slate-800">
                    <X className="w-4 h-4" />
                  </button>
                </div>
                <div className="grid grid-cols-4 gap-1.5">
                  <button
                    onClick={() => { setShowQuickEditSheet(false); setShowWallpaperPicker(true); }}
                    className="p-2 rounded-xl bg-[#F6F7F9] dark:bg-[#1E293B] flex flex-col items-center gap-1 font-medium"
                  >
                    <ImageIcon className="w-4 h-4 text-[#2563EB]" />
                    <span className="text-[9.5px]">Wallpaper</span>
                  </button>
                  <button
                    onClick={() => { setShowQuickEditSheet(false); setDrawerTab('WIDGETS'); setScreen('drawer'); }}
                    className="p-2 rounded-xl bg-[#F6F7F9] dark:bg-[#1E293B] flex flex-col items-center gap-1 font-medium"
                  >
                    <Layers className="w-4 h-4 text-[#7C3AED]" />
                    <span className="text-[9.5px]">Widget</span>
                  </button>
                  <button
                    onClick={() => { setShowQuickEditSheet(false); setShowQuickNoteModal(true); }}
                    className="p-2 rounded-xl bg-[#F6F7F9] dark:bg-[#1E293B] flex flex-col items-center gap-1 font-medium"
                  >
                    <StickyNote className="w-4 h-4 text-[#CA8A04]" />
                    <span className="text-[9.5px]">Catatan</span>
                  </button>
                  <button
                    onClick={() => { setShowQuickEditSheet(false); setScreen('settings'); }}
                    className="p-2 rounded-xl bg-[#F6F7F9] dark:bg-[#1E293B] flex flex-col items-center gap-1 font-medium"
                  >
                    <Settings className="w-4 h-4 text-[#475569] dark:text-[#CBD5E1]" />
                    <span className="text-[9.5px]">Settings</span>
                  </button>
                </div>

                <div className="space-y-1.5">
                  <div className="flex items-center justify-between text-[10.5px] text-[#64748B] font-medium">
                    <span>Timer Fokus Cepat</span>
                    {timerSecondsLeft > 0 && (
                      <span className="font-mono font-bold text-[#2563EB] tabular-nums">
                        {formatTimer(timerSecondsLeft)}
                      </span>
                    )}
                  </div>
                  <div className="grid grid-cols-4 gap-1.5">
                    {[5, 15, 25].map((mins) => (
                      <button
                        key={mins}
                        onClick={() => {
                          setTimerSecondsLeft(mins * 60);
                          notify(`Timer Fokus ${mins} menit dimulai`);
                        }}
                        className="py-1.5 rounded-lg text-[10.5px] font-semibold border border-[#E5E7EB] dark:border-[#1E293B] hover:border-[#2563EB]"
                      >
                        {mins}m
                      </button>
                    ))}
                    <button
                      onClick={() => {
                        setTimerSecondsLeft(0);
                        notify('Timer dihentikan');
                      }}
                      className="py-1.5 rounded-lg text-[10.5px] font-semibold border border-[#E5E7EB] dark:border-[#1E293B] text-[#DC2626]"
                    >
                      Stop
                    </button>
                  </div>
                </div>

                <div className="space-y-1.5">
                  <div className="text-[10.5px] text-[#64748B] font-medium">Grid Desktop</div>
                  <div className="grid grid-cols-3 gap-1.5">
                    {(['4x5', '5x5', '6x6'] as const).map((g) => (
                      <button
                        key={g}
                        onClick={() => {
                          onChangeConfig({ ...config, desktopGrid: g });
                          notify(`Grid diubah ke ${g}`);
                        }}
                        className={`py-1.5 rounded-lg text-[11px] font-semibold border ${
                          config.desktopGrid === g
                            ? 'bg-[#2563EB] text-white border-[#2563EB]'
                            : 'border-[#E5E7EB] dark:border-[#1E293B]'
                        }`}
                      >
                        {g}
                      </button>
                    ))}
                  </div>
                </div>

                <div className="grid grid-cols-2 gap-2 pt-0.5">
                  <div className="bg-[#F6F7F9] dark:bg-[#1E293B] rounded-xl px-2.5 py-2 space-y-1">
                    <div className="flex items-center justify-between text-[10px] font-medium">
                      <span className="flex items-center gap-1">
                        <Sun className="w-3 h-3 text-[#CA8A04]" />
                        Kecerahan
                      </span>
                      <span className="tabular-nums font-mono">{config.quickBrightness}%</span>
                    </div>
                    <input
                      type="range"
                      min={35}
                      max={100}
                      value={config.quickBrightness}
                      onChange={(e) => onChangeConfig({ ...config, quickBrightness: Number(e.target.value) })}
                      className="w-full accent-[#2563EB]"
                    />
                  </div>
                  <div className="bg-[#F6F7F9] dark:bg-[#1E293B] rounded-xl px-2.5 py-2 space-y-1">
                    <div className="flex items-center justify-between text-[10px] font-medium">
                      <span className="flex items-center gap-1">
                        <Volume2 className="w-3 h-3 text-[#2563EB]" />
                        Volume
                      </span>
                      <span className="tabular-nums font-mono">{config.quickVolume}%</span>
                    </div>
                    <input
                      type="range"
                      min={0}
                      max={100}
                      value={config.quickVolume}
                      onChange={(e) => onChangeConfig({ ...config, quickVolume: Number(e.target.value) })}
                      className="w-full accent-[#2563EB]"
                    />
                  </div>
                </div>

                <div className="grid grid-cols-3 gap-1.5">
                  <button
                    type="button"
                    onClick={() => handleQuickSysToggle('wifi')}
                    className="py-2 rounded-xl font-semibold flex items-center justify-center gap-1 text-[10.5px] border"
                    style={{
                      backgroundColor: wifiOn ? `${accentHex}22` : undefined,
                      borderColor: wifiOn ? accentHex : 'transparent',
                      color: wifiOn ? accentHex : undefined,
                    }}
                  >
                    <Wifi className="w-3 h-3" />
                    <span>WiFi {wifiOn ? 'ON' : 'OFF'}</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => handleQuickSysToggle('bluetooth')}
                    className="py-2 rounded-xl font-semibold flex items-center justify-center gap-1 text-[10.5px] border"
                    style={{
                      backgroundColor: btOn ? `${accentHex}22` : undefined,
                      borderColor: btOn ? accentHex : 'transparent',
                      color: btOn ? accentHex : undefined,
                    }}
                  >
                    <Bluetooth className="w-3 h-3" />
                    <span>BT {btOn ? 'ON' : 'OFF'}</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => handleQuickSysToggle('location')}
                    className="py-2 rounded-xl font-semibold flex items-center justify-center gap-1 text-[10.5px] border"
                    style={{
                      backgroundColor: locationOn ? `${accentHex}22` : undefined,
                      borderColor: locationOn ? accentHex : 'transparent',
                      color: locationOn ? accentHex : undefined,
                    }}
                  >
                    <MapPin className="w-3 h-3" />
                    <span>Lokasi {locationOn ? 'ON' : 'OFF'}</span>
                  </button>
                </div>

                <div className="grid grid-cols-3 gap-1.5">
                  <button
                    onClick={() => {
                      const next = !config.focusMode;
                      onChangeConfig({ ...config, focusMode: next });
                      notify(next ? 'Mode Fokus aktif (badge disembunyikan)' : 'Mode Fokus dimatikan');
                    }}
                    className={`py-2 rounded-xl font-semibold flex items-center justify-center gap-1 text-[10.5px] ${
                      config.focusMode
                        ? 'bg-[#16A34A]/15 text-[#16A34A]'
                        : 'bg-[#F6F7F9] dark:bg-[#1E293B] text-[#111827] dark:text-white'
                    }`}
                  >
                    <Sparkles className="w-3 h-3" />
                    <span>{config.focusMode ? 'Fokus On' : 'Fokus'}</span>
                  </button>
                  <button
                    onClick={() => toggleModeTextWithLoader(!config.ultraMinimalMode)}
                    className={`py-2 rounded-xl font-semibold flex items-center justify-center gap-1 text-[10.5px] ${
                      config.ultraMinimalMode
                        ? 'bg-[#2563EB]/15 text-[#2563EB]'
                        : 'bg-[#F6F7F9] dark:bg-[#1E293B] text-[#111827] dark:text-white'
                    }`}
                  >
                    <span>{config.ultraMinimalMode ? 'Teks On' : 'Mode Teks'}</span>
                  </button>
                  <button
                    onClick={() => {
                      const next = !config.lockLayout;
                      onChangeConfig({ ...config, lockLayout: next });
                      notify(next ? 'Tata letak dikunci' : 'Tata letak dibuka');
                    }}
                    className={`py-2 rounded-xl font-semibold flex items-center justify-center gap-1 text-[10.5px] ${
                      config.lockLayout
                        ? 'bg-[#16A34A]/15 text-[#16A34A]'
                        : 'bg-[#F6F7F9] dark:bg-[#1E293B] text-[#111827] dark:text-white'
                    }`}
                  >
                    {config.lockLayout ? <Lock className="w-3 h-3" /> : <Unlock className="w-3 h-3" />}
                    <span>{config.lockLayout ? 'Terkunci' : 'Kunci'}</span>
                  </button>
                </div>
              </div>
            </div>
          )}

          {/* QUICK NOTE SCRATCHPAD MODAL */}
          {showQuickNoteModal && (
            <div className="absolute inset-0 z-40 bg-black/55 flex items-center justify-center p-4" onClick={() => setShowQuickNoteModal(false)}>
              <div className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-2xl p-4 text-xs space-y-2.5" onClick={(e) => e.stopPropagation()}>
                <div className="flex items-center justify-between">
                  <div className="font-bold text-sm flex items-center gap-1.5">
                    <StickyNote className="w-4 h-4 text-[#CA8A04]" />
                    <span>Catatan Cepat</span>
                  </div>
                  <button onClick={() => setShowQuickNoteModal(false)} className="p-1 rounded-full hover:bg-slate-100 dark:hover:bg-slate-800">
                    <X className="w-4 h-4" />
                  </button>
                </div>
                <textarea
                  rows={6}
                  value={quickNote}
                  onChange={(e) => setQuickNote(e.target.value)}
                  placeholder="Tulis catatan, nomor, atau daftar singkat... (tersimpan otomatis)"
                  className="w-full p-2.5 rounded-xl bg-[#F6F7F9] dark:bg-[#1E293B] border border-[#E5E7EB] dark:border-[#334155] text-xs focus:outline-none focus:border-[#2563EB] resize-none"
                />
                <div className="flex items-center justify-between gap-2">
                  <button
                    onClick={() => {
                      setQuickNote('');
                      notify('Catatan dikosongkan');
                    }}
                    className="px-3 py-1.5 rounded-lg border border-[#E5E7EB] dark:border-[#1E293B] text-[#DC2626] font-medium"
                  >
                    Hapus
                  </button>
                  <div className="flex gap-1.5">
                    <button
                      onClick={() => {
                        navigator.clipboard?.writeText(quickNote).catch(() => undefined);
                        notify('Catatan disalin');
                      }}
                      className="px-3 py-1.5 rounded-lg bg-[#2563EB]/10 text-[#2563EB] font-semibold"
                    >
                      Salin
                    </button>
                    <button
                      onClick={() => setShowQuickNoteModal(false)}
                      className="px-3 py-1.5 rounded-lg bg-[#2563EB] text-white font-semibold"
                    >
                      Tutup
                    </button>
                  </div>
                </div>
              </div>
            </div>
          )}

          {/* HIDDEN APPS VAULT MODAL (WITH OPTIONAL PIN) */}
          {showHiddenVaultModal && (
            <div className="absolute inset-0 z-40 bg-black/55 flex items-center justify-center p-4" onClick={() => setShowHiddenVaultModal(false)}>
              <div className="w-full max-h-[80%] bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-2xl p-4 flex flex-col gap-2.5 text-xs" onClick={(e) => e.stopPropagation()}>
                <div className="flex items-center justify-between">
                  <div className="font-bold text-sm flex items-center gap-1.5">
                    <EyeOff className="w-4 h-4 text-[#2563EB]" />
                    <span>Brankas Tersembunyi</span>
                  </div>
                  <button onClick={() => setShowHiddenVaultModal(false)} className="p-1 rounded-full hover:bg-slate-100 dark:hover:bg-slate-800">
                    <X className="w-4 h-4" />
                  </button>
                </div>

                {!vaultUnlocked && config.vaultPin ? (
                  <div className="space-y-2.5 py-2">
                    <div className="text-[11px] text-[#64748B]">
                      Masukkan PIN 4 digit untuk membuka daftar aplikasi tersembunyi.
                    </div>
                    <input
                      type="password"
                      inputMode="numeric"
                      maxLength={4}
                      value={vaultPinInput}
                      onChange={(e) => setVaultPinInput(e.target.value.replace(/\D/g, '').slice(0, 4))}
                      placeholder="••••"
                      className="w-full py-2 px-3 rounded-xl border border-[#E5E7EB] dark:border-[#334155] bg-transparent text-center tracking-[0.5em] text-base font-bold tabular-nums focus:outline-none focus:border-[#2563EB]"
                    />
                    <button
                      onClick={() => {
                        if (vaultPinInput === config.vaultPin) {
                          setVaultUnlocked(true);
                          setVaultPinInput('');
                        } else {
                          notify('PIN salah');
                          setVaultPinInput('');
                        }
                      }}
                      className="w-full py-2 rounded-xl bg-[#2563EB] text-white font-semibold"
                    >
                      Buka Brankas
                    </button>
                  </div>
                ) : (
                  <div className="overflow-y-auto thin-scroll space-y-1.5 pr-1">
                    {INITIAL_APPS.map((app) => {
                      const isHidden = config.hiddenApps.includes(app.packageName);
                      return (
                        <label
                          key={app.packageName}
                          className="flex items-center justify-between p-2 rounded-xl bg-[#F6F7F9] dark:bg-[#1E293B]"
                        >
                          <div className="flex items-center gap-2 min-w-0">
                            <div
                              className={`w-7 h-7 ${iconRadiusClass} flex items-center justify-center shrink-0`}
                              style={{ backgroundColor: app.color }}
                            >
                              {renderAppIcon(app.iconKey, 'w-3.5 h-3.5')}
                            </div>
                            <span className="text-[11px] font-medium truncate">{app.label}</span>
                          </div>
                          <input
                            type="checkbox"
                            checked={isHidden}
                            onChange={(e) => {
                              const next = e.target.checked
                                ? [...config.hiddenApps, app.packageName]
                                : config.hiddenApps.filter((p) => p !== app.packageName);
                              onChangeConfig({ ...config, hiddenApps: next });
                            }}
                            className="accent-[#2563EB]"
                          />
                        </label>
                      );
                    })}
                  </div>
                )}
              </div>
            </div>
          )}

          {/* CONCISE PERMISSIONS ONBOARDING MODAL */}
          {showOnboardingModal && (
            <div className="absolute inset-0 z-40 bg-black/55 flex items-center justify-center p-4" onClick={() => setShowOnboardingModal(false)}>
              <div className="w-full bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-2xl p-4 text-xs space-y-3" onClick={(e) => e.stopPropagation()}>
                <div>
                  <div className="font-bold text-sm">Setup Izin Ringkas</div>
                  <div className="text-[10.5px] text-[#64748B] mt-0.5">
                    Pilih hanya izin yang Anda butuhkan. Semuanya bisa diubah kapan saja di Settings.
                  </div>
                </div>
                <div className="space-y-2">
                  {[
                    { key: 'default_home', title: 'Default Launcher', tag: 'Utama', desc: 'Agar tombol Home kembali ke Harpa Launcher.' },
                    { key: 'notification_access', title: 'Akses Notifikasi', tag: 'Disarankan', desc: 'Untuk badge hijau angka notifikasi belum dibaca.' },
                    { key: 'all_files', title: 'Akses Semua File', tag: 'Opsional', desc: 'Untuk mencari file di Internal, SD Card & USB OTG.' },
                    { key: 'overlay', title: 'Overlay / Aksesibilitas', tag: 'Opsional', desc: 'Untuk kunci layar, screenshot & tarik notifikasi.' },
                  ].map((item) => {
                    const active = Boolean(permissions[item.key]);
                    return (
                      <div key={item.key} className="p-2.5 rounded-xl bg-[#F6F7F9] dark:bg-[#1E293B] flex items-start justify-between gap-2">
                        <div className="min-w-0">
                          <div className="flex items-center gap-1.5">
                            <span className="font-semibold text-[11px]">{item.title}</span>
                            <span className={`px-1.5 py-0.5 rounded text-[9px] font-semibold ${
                              item.tag === 'Opsional'
                                ? 'bg-slate-200 dark:bg-slate-700 text-[#475569] dark:text-[#CBD5E1]'
                                : 'bg-[#2563EB]/15 text-[#2563EB]'
                            }`}>
                              {item.tag}
                            </span>
                          </div>
                          <div className="text-[10px] text-[#64748B] mt-0.5">{item.desc}</div>
                        </div>
                        <button
                          onClick={() => {
                            setPermissions((prev) => ({ ...prev, [item.key]: !prev[item.key] }));
                            notify(`${item.title} ${active ? 'dimatikan' : 'diaktifkan'}`);
                          }}
                          className={`px-2 py-1 rounded-lg text-[10px] font-semibold shrink-0 ${
                            active ? 'bg-[#16A34A] text-white' : 'bg-white dark:bg-[#0F172A] border border-[#E5E7EB] dark:border-[#334155]'
                          }`}
                        >
                          {active ? 'Aktif' : 'Izinkan'}
                        </button>
                      </div>
                    );
                  })}
                </div>
                <button
                  onClick={() => setShowOnboardingModal(false)}
                  className="w-full py-2 rounded-xl bg-[#2563EB] text-white font-semibold"
                >
                  Selesai
                </button>
              </div>
            </div>
          )}

          {/* EDITABLE APP CATEGORY MAPPING MODAL */}
          {showCategoryEditorModal && (
            <div className="absolute inset-0 z-40 bg-black/55 flex items-center justify-center p-3" onClick={() => setShowCategoryEditorModal(false)}>
              <div className="w-full max-h-[82%] bg-white dark:bg-[#111827] text-[#111827] dark:text-[#F1F5F9] rounded-2xl p-4 text-xs flex flex-col gap-2.5" onClick={(e) => e.stopPropagation()}>
                <div className="flex items-center justify-between">
                  <span className="font-bold text-sm">Atur Kategori Aplikasi</span>
                  <button onClick={() => setShowCategoryEditorModal(false)} className="p-1 rounded-full hover:bg-slate-100 dark:hover:bg-slate-800">
                    <X className="w-4 h-4" />
                  </button>
                </div>
                <div className="flex-1 overflow-y-auto thin-scroll divide-y divide-[#E5E7EB] dark:divide-[#1E293B]">
                  {INITIAL_APPS.map((app) => {
                    const currentCat = getAppCategory(app.packageName, config.customAppCategories);
                    return (
                      <div key={app.packageName} className="py-2 flex items-center justify-between gap-2">
                        <div className="flex items-center gap-2 min-w-0">
                          <div className="w-6 h-6 rounded-md flex items-center justify-center shrink-0" style={{ backgroundColor: app.color }}>
                            {renderAppIcon(app.iconKey, 'w-3 h-3')}
                          </div>
                          <span className="text-[11px] font-medium truncate">{app.label}</span>
                        </div>
                        <select
                          value={currentCat}
                          onChange={(e) => {
                            const nextCat = e.target.value as Exclude<AppCategory, 'Semua'>;
                            onChangeConfig({
                              ...config,
                              customAppCategories: {
                                ...config.customAppCategories,
                                [app.packageName]: nextCat,
                              },
                            });
                          }}
                          className="text-[10.5px] px-1.5 py-1 rounded border border-[#E5E7EB] dark:border-[#334155] bg-transparent shrink-0"
                        >
                          <option value="Komunikasi">Komunikasi</option>
                          <option value="Media">Media</option>
                          <option value="Produktivitas">Produktivitas</option>
                          <option value="Sistem">Sistem</option>
                        </select>
                      </div>
                    );
                  })}
                </div>
                <div className="flex items-center justify-between gap-2 pt-1">
                  <button
                    onClick={() => {
                      onChangeConfig({ ...config, customAppCategories: {} });
                      notify('Kategori dikembalikan ke default');
                    }}
                    className="px-2.5 py-1.5 rounded-lg border border-[#E5E7EB] dark:border-[#334155] text-[10.5px] font-medium"
                  >
                    Reset Default
                  </button>
                  <button
                    onClick={() => setShowCategoryEditorModal(false)}
                    className="px-3.5 py-1.5 rounded-lg bg-[#2563EB] text-white text-[11px] font-semibold"
                  >
                    Selesai
                  </button>
                </div>
              </div>
            </div>
          )}

          {/* BUILT-IN READ-ONLY FILE VIEWER */}
          {viewerFile && (() => {
            const ext = viewerFile.extension.toLowerCase();
            const isPdf = ext === 'pdf';
            const isImage = ['png', 'jpg', 'jpeg', 'webp', 'gif', 'bmp'].includes(ext);
            const isSheet = ['xlsx', 'xls', 'csv'].includes(ext);
            const isPpt = ['pptx', 'ppt'].includes(ext);
            const isDoc = ['docx', 'doc'].includes(ext);
            return (
              <div className="absolute inset-0 z-40 bg-[#0F172A] text-white flex flex-col">
                <div className="pt-8 pb-2.5 px-3 flex items-center gap-2 bg-[#1E293B] border-b border-white/10">
                  <button
                    onClick={() => {
                      setShowViewerLocationModal(false);
                      setViewerFile(null);
                    }}
                    className="p-1.5 rounded-lg hover:bg-white/10"
                    aria-label="Tutup"
                  >
                    <ArrowLeft className="w-4 h-4" />
                  </button>
                  <button
                    type="button"
                    onClick={() => setShowViewerLocationModal(true)}
                    className="min-w-0 flex-1 text-left rounded-lg px-1 -mx-1 hover:bg-white/10 transition-colors"
                    title="Ketuk nama file untuk lihat floating window lokasi folder"
                  >
                    <div className="text-xs font-bold truncate underline decoration-white/30 underline-offset-2">{viewerFile.name}</div>
                    <div className="text-[10px] text-slate-400 truncate">
                      Read-only · {viewerFile.size} · {viewerFile.extension.toUpperCase()}
                    </div>
                    <div className="text-[9.5px] font-mono text-slate-500 truncate">
                      {viewerFile.path}
                    </div>
                  </button>
                </div>
                <div className="px-3 py-2 flex items-center gap-2 bg-[#1E293B]/70 border-b border-white/10">
                  <button
                    onClick={() => notify(`Membuka folder (termasuk Mi File Manager): ${viewerFile.folder}`)}
                    className="flex-1 py-1.5 rounded-lg bg-white/10 hover:bg-white/20 active:scale-[0.98] border border-white/70 text-white text-[11px] font-semibold flex items-center justify-center gap-1.5 transition"
                  >
                    <FolderOpen className="w-3.5 h-3.5 text-white" />
                    <span>Buka Folder</span>
                  </button>
                  <button
                    onClick={() => notify(`Chooser App Lain (+ Mi File Manager): ${viewerFile.name}`)}
                    className="flex-1 py-1.5 rounded-lg bg-white/10 hover:bg-white/20 active:scale-[0.98] border border-white/70 text-white text-[11px] font-semibold flex items-center justify-center gap-1.5 transition"
                  >
                    <ExternalLink className="w-3.5 h-3.5 text-white" />
                    <span>App Lain</span>
                  </button>
                </div>
                <div className="flex-1 overflow-auto thin-scroll p-3">
                  <div
                    style={{
                      transform: `scale(${viewerZoom})`,
                      transformOrigin: 'top left',
                      width: viewerZoom > 1 ? `${Math.round(100 * viewerZoom)}%` : '100%',
                    }}
                  >
                  {isPdf && (
                    <div className="space-y-2">
                      <div className="bg-white text-slate-900 rounded-xl p-4 min-h-[300px] shadow-inner space-y-2">
                        <div className="text-[10px] uppercase tracking-wider text-slate-400 font-semibold">
                          PDF Renderer · Halaman {viewerPdfPage}/3
                        </div>
                        <div className="text-sm font-bold">{viewerFile.name.replace(/\.[^.]+$/, '')}</div>
                        <p className="text-[11px] leading-relaxed text-slate-700">
                          Pratinjau dokumen PDF read-only di dalam Harpa Launcher. Gunakan tombol panah untuk berpindah halaman dan tombol Zoom di bawah untuk memperbesar/memperkecil.
                        </p>
                        <div className="h-24 rounded-lg bg-slate-100 border border-slate-200 flex items-center justify-center text-[10.5px] text-slate-500">
                          Konten Halaman {viewerPdfPage}
                        </div>
                      </div>
                      <div className="flex items-center justify-between px-1">
                        <button
                          onClick={() => setViewerPdfPage((p) => Math.max(1, p - 1))}
                          disabled={viewerPdfPage <= 1}
                          className="px-3 py-1 rounded-lg bg-white/10 text-[11px] disabled:opacity-40"
                        >
                          ← Prev
                        </button>
                        <span className="text-[11px] tabular-nums text-slate-300">Hal {viewerPdfPage} / 3</span>
                        <button
                          onClick={() => setViewerPdfPage((p) => Math.min(3, p + 1))}
                          disabled={viewerPdfPage >= 3}
                          className="px-3 py-1 rounded-lg bg-white/10 text-[11px] disabled:opacity-40"
                        >
                          Next →
                        </button>
                      </div>
                    </div>
                  )}
                  {isImage && (
                    <div className="h-full flex items-center justify-center">
                      <div className="w-full rounded-xl overflow-hidden border border-white/15 bg-slate-800 p-4 text-center space-y-2">
                        <ImageIcon className="w-16 h-16 mx-auto" style={{ color: accentHex }} />
                        <div className="text-xs font-semibold">{viewerFile.name}</div>
                        <div className="text-[10.5px] text-slate-400">Image Viewer (read-only) · {viewerFile.size}</div>
                        <div className="text-[9.5px] text-emerald-300/90">RAM-only · tanpa cache atau penyimpanan lokal</div>
                      </div>
                    </div>
                  )}
                  {isSheet && (
                    <div className="bg-white text-slate-900 rounded-xl overflow-hidden text-[10.5px]">
                      <table className="w-full border-collapse">
                        <thead>
                          <tr className="text-white" style={{ backgroundColor: accentHex }}>
                            <th className="p-2 border border-white/20 text-left">Item</th>
                            <th className="p-2 border border-white/20 text-right">Qty</th>
                            <th className="p-2 border border-white/20 text-right">Nilai</th>
                          </tr>
                        </thead>
                        <tbody>
                          <tr className="odd:bg-slate-50">
                            <td className="p-2 border border-slate-200">Operasional</td>
                            <td className="p-2 border border-slate-200 text-right tabular-nums">12</td>
                            <td className="p-2 border border-slate-200 text-right tabular-nums">2.400.000</td>
                          </tr>
                          <tr className="odd:bg-slate-50">
                            <td className="p-2 border border-slate-200">Langganan</td>
                            <td className="p-2 border border-slate-200 text-right tabular-nums">4</td>
                            <td className="p-2 border border-slate-200 text-right tabular-nums">450.000</td>
                          </tr>
                          <tr className="bg-slate-100 font-bold">
                            <td className="p-2 border border-slate-200">Total</td>
                            <td className="p-2 border border-slate-200 text-right tabular-nums">16</td>
                            <td className="p-2 border border-slate-200 text-right tabular-nums">2.850.000</td>
                          </tr>
                        </tbody>
                      </table>
                    </div>
                  )}
                  {isPpt && (
                    <div className="space-y-2.5">
                      {[1, 2, 3].map((slide) => (
                        <div
                          key={slide}
                          className="rounded-xl bg-white text-slate-900 p-3.5 border-l-4 shadow"
                          style={{ borderLeftColor: accentHex }}
                        >
                          <div className="text-[10px] font-bold mb-1" style={{ color: accentHex }}>SLIDE {slide}</div>
                          <div className="text-xs font-bold mb-1">
                            {slide === 1 ? viewerFile.name.replace(/\.[^.]+$/, '') : `Poin Utama ${slide}`}
                          </div>
                          <div className="text-[10.5px] text-slate-600">
                            Ringkasan isi presentasi read-only (teks diekstrak dari ppt/slides/slide{slide}.xml).
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                  {isDoc && (
                    <div className="bg-white text-slate-900 rounded-xl p-4 space-y-2 shadow">
                      <div className="text-[10px] uppercase tracking-wider font-bold" style={{ color: accentHex }}>DOCX Reader · Read-only</div>
                      <div className="text-sm font-bold">{viewerFile.name.replace(/\.[^.]+$/, '')}</div>
                      <p className="text-[11px] leading-relaxed text-slate-700">
                        Paragraf dokumen diekstrak langsung dari word/document.xml untuk dibaca cepat tanpa meninggalkan launcher.
                      </p>
                      <p className="text-[11px] leading-relaxed text-slate-700">
                        Pilih tombol App Lain di atas jika Anda ingin membuka file dengan Word/Docs atau Mi File Manager.
                      </p>
                    </div>
                  )}
                  {!isPdf && !isImage && !isSheet && !isPpt && !isDoc && (
                    <pre className="bg-[#0B1120] border border-white/10 rounded-xl p-3 text-[11px] font-mono text-emerald-300 whitespace-pre-wrap leading-relaxed">
{`# ${viewerFile.name}
Lokasi: ${viewerFile.path}
Ukuran: ${viewerFile.size}
Mode: Read-only Text Viewer

Isi teks file ditampilkan di sini secara ringan menggunakan monospace viewer.`}
                    </pre>
                  )}
                  </div>
                </div>
                <div className="px-3 py-1.5 bg-[#162032] border-t border-white/10 flex items-center justify-center gap-2 text-[11px]">
                  <button
                    onClick={() => setViewerZoom((z) => Math.max(0.5, Number((z - 0.25).toFixed(2))))}
                    disabled={viewerZoom <= 0.5}
                    className="w-8 h-7 rounded-lg bg-white/10 hover:bg-white/20 disabled:opacity-40 font-bold"
                  >
                    −
                  </button>
                  <span className="w-12 text-center font-mono tabular-nums text-slate-200">
                    {Math.round(viewerZoom * 100)}%
                  </span>
                  <button
                    onClick={() => setViewerZoom((z) => Math.min(4, Number((z + 0.25).toFixed(2))))}
                    disabled={viewerZoom >= 4}
                    className="w-8 h-7 rounded-lg bg-white/10 hover:bg-white/20 disabled:opacity-40 font-bold"
                  >
                    +
                  </button>
                  <button
                    onClick={() => setViewerZoom(1)}
                    className="ml-2 px-2.5 h-7 rounded-lg font-semibold text-[10.5px]"
                    style={{ backgroundColor: `${accentHex}26`, color: accentHex }}
                  >
                    Reset
                  </button>
                </div>

                {showViewerLocationModal && (
                  <div
                    className="absolute inset-0 z-50 bg-black/60 flex items-center justify-center p-4"
                    onClick={() => setShowViewerLocationModal(false)}
                  >
                    <div
                      className="w-full rounded-2xl bg-[#1E293B] border border-white/20 p-4 text-white space-y-3 shadow-2xl"
                      onClick={(e) => e.stopPropagation()}
                    >
                      <div className="flex items-center gap-2">
                        <FolderOpen className="w-4 h-4 text-[#FBBF24] shrink-0" />
                        <span className="text-sm font-bold">Lokasi Folder File</span>
                      </div>
                      <div className="space-y-1.5 text-[11px]">
                        <div>
                          <div className="text-[10px] text-slate-400">Nama File</div>
                          <div className="font-semibold break-all">{viewerFile.name}</div>
                        </div>
                        <div>
                          <div className="text-[10px] text-slate-400">Folder</div>
                          <div className="font-mono text-[10.5px] text-amber-200 break-all">{viewerFile.folder}</div>
                        </div>
                        <div>
                          <div className="text-[10px] text-slate-400">Lokasi Lengkap</div>
                          <div className="font-mono text-[10px] text-slate-300 bg-black/25 rounded-lg p-2 break-all">
                            {viewerFile.path}
                          </div>
                        </div>
                        {isImage && (
                          <div className="text-[10px] text-emerald-300 pt-0.5">
                            Gambar dibuka langsung di RAM (tanpa cache/penyimpanan sementara).
                          </div>
                        )}
                      </div>
                      <div className="flex items-center gap-1.5 pt-1">
                        <button
                          onClick={() => {
                            navigator.clipboard?.writeText(viewerFile.path).catch(() => {});
                            notify('Path file disalin');
                          }}
                          className="flex-1 py-1.5 rounded-lg bg-white/10 hover:bg-white/20 text-[10.5px] font-semibold"
                        >
                          Salin Path
                        </button>
                        <button
                          onClick={() => {
                            setShowViewerLocationModal(false);
                            notify(`Membuka folder (termasuk Mi File Manager): ${viewerFile.folder}`);
                          }}
                          className="flex-1 py-1.5 rounded-lg text-[10.5px] font-semibold text-white"
                          style={{ backgroundColor: accentHex }}
                        >
                          Buka Folder
                        </button>
                        <button
                          onClick={() => setShowViewerLocationModal(false)}
                          className="px-2.5 py-1.5 rounded-lg border border-white/20 text-[10.5px]"
                        >
                          Tutup
                        </button>
                      </div>
                    </div>
                  </div>
                )}
              </div>
            );
          })()}

          {/* QUICK NOTES (Notesly — 2-Column Grid Home + CRUD Editor) */}
          {showNotesModal && (() => {
            const lines = noteContentDraft.split('\n');
            const wordCount = noteContentDraft.trim() ? noteContentDraft.trim().split(/\s+/).length : 0;
            const saveCurrentNote = () => {
              const title = noteTitleDraft.trim() || `Catatan_${quickNotesList.length + 1}.txt`;
              if (editingNote && editingNote.id !== '__new__') {
                setQuickNotesList((prev) =>
                  prev.map((n) =>
                    n.id === editingNote.id
                      ? { ...n, title, content: noteContentDraft, updatedAt: Date.now() }
                      : n
                  )
                );
                notify(`Disimpan: ${title}`);
              } else {
                const created: QuickNoteItem = {
                  id: `note_${Date.now()}`,
                  title,
                  content: noteContentDraft,
                  updatedAt: Date.now(),
                };
                setQuickNotesList((prev) => [created, ...prev]);
                notify(`Catatan dibuat: ${title}`);
              }
              setEditingNote(null);
            };
            const deleteNoteById = (id: string) => {
              setQuickNotesList((prev) => prev.filter((n) => n.id !== id));
              if (editingNote?.id === id) setEditingNote(null);
              notify('Catatan dihapus');
            };
            return (
              <div className="absolute inset-0 z-40 bg-[#1E1E1E] text-[#E5E7EB] flex flex-col">
                <div className="pt-8 pb-2 px-3 bg-[#252526] border-b border-[#3E3E42] flex items-center gap-2">
                  <button
                    onClick={() => (editingNote ? setEditingNote(null) : setShowNotesModal(false))}
                    className="p-1.5 rounded-lg hover:bg-white/10"
                    aria-label="Kembali"
                  >
                    <ArrowLeft className="w-4 h-4" />
                  </button>
                  <div className="flex-1 min-w-0">
                    <div className="text-xs font-bold truncate">
                      {editingNote ? 'Notesly Editor' : 'Notesly'}
                    </div>
                    <div className="text-[9.5px] text-slate-400 truncate">
                      {editingNote ? 'Notesly · Lokal & Backup' : `${quickNotesList.length} catatan tersimpan`}
                    </div>
                  </div>
                  {editingNote ? (
                    <button
                      onClick={saveCurrentNote}
                      className="px-2.5 py-1.5 rounded-lg bg-[#2563EB] hover:bg-[#1D4ED8] text-[10.5px] font-semibold flex items-center gap-1"
                    >
                      <Save className="w-3 h-3" />
                      <span>Simpan</span>
                    </button>
                  ) : (
                    <button
                      onClick={() => {
                        setEditingNote({ id: '__new__', title: '', content: '', updatedAt: Date.now() });
                        setNoteTitleDraft('');
                        setNoteContentDraft('');
                      }}
                      className="px-2.5 py-1.5 rounded-lg bg-[#16A34A] hover:bg-[#15803D] text-[10.5px] font-semibold flex items-center gap-1"
                    >
                      <Plus className="w-3 h-3" />
                      <span>Baru</span>
                    </button>
                  )}
                </div>

                {!editingNote ? (
                  <div className="flex-1 overflow-y-auto thin-scroll p-3">
                    {quickNotesList.length === 0 ? (
                      <div className="h-full flex flex-col items-center justify-center text-center text-slate-400 text-xs gap-2">
                        <StickyNote className="w-8 h-8 opacity-50" />
                        <span>Belum ada catatan. Ketuk Baru untuk membuat.</span>
                      </div>
                    ) : (
                      <div className="grid grid-cols-2 gap-2.5">
                        {quickNotesList.map((note) => (
                          <div
                            key={note.id}
                            onClick={() => {
                              setEditingNote(note);
                              setNoteTitleDraft(note.title);
                              setNoteContentDraft(note.content);
                            }}
                            className="rounded-xl bg-[#2D2D30] border border-[#3E3E42] hover:border-[#38BDF8] p-2.5 flex flex-col justify-between min-h-[104px] cursor-pointer transition-colors"
                          >
                            <div className="space-y-1">
                              <div className="flex items-start justify-between gap-1">
                                <div className="text-[11px] font-bold text-[#9CDCFE] truncate">{note.title}</div>
                                <button
                                  onClick={(e) => {
                                    e.stopPropagation();
                                    deleteNoteById(note.id);
                                  }}
                                  className="text-slate-400 hover:text-[#F87171] shrink-0"
                                  aria-label="Hapus catatan"
                                >
                                  <Trash2 className="w-3 h-3" />
                                </button>
                              </div>
                              <div className="text-[10.5px] text-slate-300 leading-snug line-clamp-2">
                                {previewWords(note.content, 5)}
                              </div>
                            </div>
                            <div className="text-[9px] text-slate-500 tabular-nums pt-2">
                              {new Date(note.updatedAt).toLocaleDateString('id-ID')}
                            </div>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                ) : (
                  <div className="flex-1 flex flex-col min-h-0">
                    <div className="bg-[#2D2D30] px-2 pt-1.5 flex items-center gap-1 border-b border-[#3E3E42]">
                      <div className="px-2.5 py-1 rounded-t-md bg-[#1E1E1E] border-t-2 border-[#38BDF8] text-[10.5px] font-mono text-[#9CDCFE] truncate max-w-[180px]">
                        {noteTitleDraft.trim() || 'new 1.txt'}
                      </div>
                      {editingNote.id !== '__new__' && (
                        <button
                          onClick={() => deleteNoteById(editingNote.id)}
                          className="ml-auto mb-1 px-2 py-0.5 rounded text-[10px] text-[#F87171] hover:bg-[#F87171]/15 flex items-center gap-1"
                        >
                          <Trash2 className="w-3 h-3" />
                          <span>Hapus</span>
                        </button>
                      )}
                    </div>
                    <input
                      type="text"
                      value={noteTitleDraft}
                      onChange={(e) => setNoteTitleDraft(e.target.value)}
                      placeholder="Nama catatan (mis. Tugas.txt)"
                      className="bg-[#252526] border-b border-[#3E3E42] px-3 py-1.5 text-xs font-semibold text-white placeholder:text-slate-500 focus:outline-none"
                    />
                    <div className="flex-1 flex min-h-0 bg-[#1E1E1E] font-mono text-[11.5px] leading-[20px]">
                      <div className="w-9 bg-[#252526] border-r border-[#3E3E42] text-right pr-2 py-2 text-[#858585] select-none overflow-hidden tabular-nums">
                        {lines.map((_, i) => (
                          <div key={i}>{i + 1}</div>
                        ))}
                      </div>
                      <textarea
                        value={noteContentDraft}
                        onChange={(e) => setNoteContentDraft(e.target.value)}
                        placeholder="Tulis catatan Anda di sini..."
                        className="flex-1 bg-transparent text-[#D4D4D4] p-2 resize-none focus:outline-none leading-[20px] font-mono text-[11.5px]"
                        spellCheck={false}
                      />
                    </div>
                    <div className="bg-[#007ACC] text-white px-3 py-1 text-[9.5px] font-mono flex items-center justify-between tabular-nums">
                      <span>Ln {lines.length} · Kata {wordCount} · Kar {noteContentDraft.length}</span>
                      <span>UTF-8</span>
                    </div>
                  </div>
                )}
              </div>
            );
          })()}

          {/* DEVICE ADMIN REQUIRED FLOATING POPUP */}
          {showDeviceAdminPopup && (
            <div
              className="absolute inset-0 z-50 bg-black/55 backdrop-blur-[1px] flex items-center justify-center p-5"
              onClick={() => setShowDeviceAdminPopup(false)}
            >
              <div
                className="w-full max-w-[270px] rounded-2xl bg-[#0F172A] border border-white/15 p-4 text-white shadow-2xl space-y-2.5"
                onClick={(e) => e.stopPropagation()}
              >
                <div className="text-sm font-bold">Device Admin Belum Diizinkan</div>
                <p className="text-[11px] text-slate-300 leading-relaxed">
                  Fitur toggle cepat WiFi, Bluetooth, dan Lokasi memerlukan izin Device Admin. Silakan aktifkan terlebih dahulu.
                </p>
                <div className="flex items-center justify-end gap-2 pt-1">
                  <button
                    type="button"
                    onClick={() => setShowDeviceAdminPopup(false)}
                    className="px-3 py-1.5 rounded-lg text-[11px] text-slate-300 hover:bg-white/10"
                  >
                    Nanti
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setDeviceAdminGranted(true);
                      setShowDeviceAdminPopup(false);
                      notify('Device Admin diizinkan (membuka shortcut sistem di APK)');
                    }}
                    className="px-3 py-1.5 rounded-lg text-[11px] font-semibold text-white shadow"
                    style={{ backgroundColor: accentHex }}
                  >
                    Izinkan Sekarang
                  </button>
                </div>
              </div>
            </div>
          )}

          {/* FLOATING CIRCULAR LOADING POPUP */}
          {loadingPopupMsg && (
            <div className="absolute inset-0 z-50 bg-black/50 backdrop-blur-[1px] flex items-center justify-center p-6">
              <div className="min-w-[200px] max-w-[250px] bg-[#0F172A]/95 border border-white/15 text-white rounded-2xl px-6 py-5 shadow-2xl flex flex-col items-center text-center gap-3">
                <Loader2 className="w-9 h-9 animate-spin" style={{ color: accentHex }} />
                <span className="text-[11.5px] font-medium leading-snug text-slate-200">{loadingPopupMsg}</span>
              </div>
            </div>
          )}

          {/* TOAST */}
          {toast && (
            <div className="absolute bottom-20 left-1/2 -translate-x-1/2 z-50 px-3.5 py-2 rounded-full bg-[#0F172A]/90 text-white text-[11px] font-medium shadow-lg whitespace-nowrap max-w-[290px] truncate">
              {toast}
            </div>
          )}

          {/* Home Gesture Pill (ALWAYS returns cleanly to Home) */}
          <button
            onClick={resetToHomeScreen}
            className="absolute bottom-1.5 left-1/2 -translate-x-1/2 w-24 h-1 rounded-full bg-white/75 z-30"
            aria-label="Kembali ke Home"
            title="Selalu kembali ke Home screen"
          />
        </div>
      </div>
    </div>
  );
}
