import { useMemo, useState } from 'react';
import {
  Check,
  Copy,
  Download,
  FileCode2,
  Folder,
  FolderOpen,
  Search,
} from 'lucide-react';
import {
  ANDROID_PROJECT_FILES,
  type AndroidProjectFile,
} from '../generated/projectBundle';

interface SourceExplorerProps {
  initialPath?: string;
  onDownloadZip: () => void;
}

interface TreeGroup {
  label: string;
  files: AndroidProjectFile[];
}

function groupFiles(files: AndroidProjectFile[]): TreeGroup[] {
  const groups: Record<string, AndroidProjectFile[]> = {
    'Root & GitHub CI': [],
    'Gradle & Manifest': [],
    'Kotlin Sources': [],
    'XML Layouts': [],
    'Values, XML & Icons': [],
  };

  for (const f of files) {
    if (f.path.startsWith('.github/') || f.path === '.gitignore' || f.path === 'README.md') {
      groups['Root & GitHub CI'].push(f);
    } else if (
      f.path.endsWith('.gradle.kts') ||
      f.path.endsWith('gradle.properties') ||
      f.path.includes('gradle-wrapper') ||
      f.path === 'gradlew' ||
      f.path === 'gradlew.bat' ||
      f.path.endsWith('proguard-rules.pro') ||
      f.path.endsWith('AndroidManifest.xml')
    ) {
      groups['Gradle & Manifest'].push(f);
    } else if (f.path.endsWith('.kt')) {
      groups['Kotlin Sources'].push(f);
    } else if (f.path.includes('/res/layout/')) {
      groups['XML Layouts'].push(f);
    } else {
      groups['Values, XML & Icons'].push(f);
    }
  }

  return Object.entries(groups)
    .filter(([, list]) => list.length > 0)
    .map(([label, list]) => ({ label, files: list }));
}

function shortFileName(p: string) {
  return p.split('/').pop() || p;
}

function formatBytes(bytes: number) {
  if (bytes < 1024) return `${bytes} B`;
  return `${(bytes / 1024).toFixed(1)} KB`;
}

export function SourceExplorer({ initialPath, onDownloadZip }: SourceExplorerProps) {
  const [selectedPath, setSelectedPath] = useState(
    initialPath ||
      'app/src/main/java/com/harissabtulibur/harpalauncher/MainActivity.kt'
  );
  const [filterText, setFilterText] = useState('');
  const [collapsed, setCollapsed] = useState<Record<string, boolean>>({
    'Values, XML & Icons': true,
  });
  const [copied, setCopied] = useState(false);

  const filteredFiles = useMemo(() => {
    const q = filterText.trim().toLowerCase();
    if (!q) return ANDROID_PROJECT_FILES;
    return ANDROID_PROJECT_FILES.filter(
      (f) =>
        f.path.toLowerCase().includes(q) ||
        (!f.isBinary && f.content.toLowerCase().includes(q))
    );
  }, [filterText]);

  const groups = useMemo(() => groupFiles(filteredFiles), [filteredFiles]);

  const activeFile = useMemo(
    () =>
      ANDROID_PROJECT_FILES.find((f) => f.path === selectedPath) ||
      ANDROID_PROJECT_FILES[0],
    [selectedPath]
  );

  const lines = useMemo(() => activeFile.content.split('\n'), [activeFile]);

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(activeFile.content);
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      // Clipboard fallback ignored
    }
  };

  const handleDownloadSingle = () => {
    if (activeFile.isBinary) {
      const bin = atob(activeFile.content);
      const bytes = new Uint8Array(bin.length);
      for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
      const blob = new Blob([bytes], { type: 'image/png' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = shortFileName(activeFile.path);
      a.click();
      URL.revokeObjectURL(url);
      return;
    }
    const blob = new Blob([activeFile.content], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = shortFileName(activeFile.path);
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] rounded-xl overflow-hidden grid grid-cols-1 lg:grid-cols-[290px_1fr] min-h-[680px]">
      {/* Sidebar Tree */}
      <aside className="border-b lg:border-b-0 lg:border-r border-[#E5E7EB] dark:border-[#1E293B] flex flex-col max-h-[420px] lg:max-h-[760px]">
        <div className="p-3 border-b border-[#E5E7EB] dark:border-[#1E293B]">
          <div className="relative">
            <Search className="w-4 h-4 text-[#64748B] absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={filterText}
              onChange={(e) => setFilterText(e.target.value)}
              placeholder="Cari file atau simbol..."
              className="w-full pl-9 pr-3 py-2 text-xs rounded-lg bg-[#F6F7F9] dark:bg-[#0B0F17] border border-[#E5E7EB] dark:border-[#1E293B] text-[#111827] dark:text-[#F1F5F9] placeholder-[#64748B] focus:outline-none focus:ring-2 focus:ring-[#2563EB]"
            />
          </div>
          <div className="mt-2 flex items-center justify-between text-[11px] text-[#64748B] tabular-nums">
            <span>{filteredFiles.length} dari {ANDROID_PROJECT_FILES.length} file</span>
            <span>minSdk 28 · target 34</span>
          </div>
        </div>

        <div className="flex-1 overflow-y-auto thin-scroll p-2 space-y-1">
          {groups.map((group) => {
            const isOpen = !collapsed[group.label] || filterText.trim().length > 0;
            return (
              <div key={group.label}>
                <button
                  onClick={() =>
                    setCollapsed((prev) => ({
                      ...prev,
                      [group.label]: !prev[group.label],
                    }))
                  }
                  className="w-full flex items-center gap-2 px-2 py-1.5 text-left text-xs font-semibold text-[#334155] dark:text-[#CBD5E1] hover:bg-[#F6F7F9] dark:hover:bg-[#1E293B]/60 rounded-md transition-colors"
                >
                  {isOpen ? (
                    <FolderOpen className="w-3.5 h-3.5 text-[#2563EB] shrink-0" />
                  ) : (
                    <Folder className="w-3.5 h-3.5 text-[#64748B] shrink-0" />
                  )}
                  <span className="truncate flex-1">{group.label}</span>
                  <span className="text-[11px] font-normal text-[#64748B] tabular-nums">
                    {group.files.length}
                  </span>
                </button>

                {isOpen && (
                  <div className="mt-0.5 ml-3 pl-2 border-l border-[#E5E7EB] dark:border-[#1E293B] space-y-0.5">
                    {group.files.map((file) => {
                      const active = file.path === activeFile.path;
                      return (
                        <button
                          key={file.path}
                          onClick={() => setSelectedPath(file.path)}
                          title={file.path}
                          className={`w-full flex items-center gap-2 px-2 py-1.5 rounded-md text-left text-xs transition-colors ${
                            active
                              ? 'bg-[#2563EB]/10 text-[#2563EB] dark:text-[#60A5FA] font-medium'
                              : 'text-[#475569] dark:text-[#94A3B8] hover:bg-[#F6F7F9] dark:hover:bg-[#1E293B]/50'
                          }`}
                        >
                          <FileCode2 className="w-3.5 h-3.5 shrink-0 opacity-75" />
                          <span className="truncate flex-1">{shortFileName(file.path)}</span>
                        </button>
                      );
                    })}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      </aside>

      {/* Code Viewer */}
      <div className="flex flex-col min-w-0 max-h-[760px]">
        <div className="px-4 py-3 border-b border-[#E5E7EB] dark:border-[#1E293B] flex flex-wrap items-center justify-between gap-3">
          <div className="min-w-0">
            <div className="text-sm font-semibold text-[#111827] dark:text-[#F1F5F9] truncate font-mono">
              {activeFile.path}
            </div>
            <div className="text-xs text-[#64748B] tabular-nums mt-0.5">
              {activeFile.isBinary
                ? `PNG Binary · ${formatBytes(activeFile.bytes)}`
                : `${lines.length} baris · ${formatBytes(activeFile.bytes)} · UTF-8`}
            </div>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            {!activeFile.isBinary && (
              <button
                onClick={handleCopy}
                className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-lg border border-[#E5E7EB] dark:border-[#1E293B] text-[#111827] dark:text-[#F1F5F9] hover:bg-[#F6F7F9] dark:hover:bg-[#1E293B] transition-colors whitespace-nowrap"
              >
                {copied ? <Check className="w-3.5 h-3.5 text-[#16A34A]" /> : <Copy className="w-3.5 h-3.5" />}
                {copied ? 'Disalin' : 'Salin'}
              </button>
            )}
            <button
              onClick={handleDownloadSingle}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-lg border border-[#E5E7EB] dark:border-[#1E293B] text-[#111827] dark:text-[#F1F5F9] hover:bg-[#F6F7F9] dark:hover:bg-[#1E293B] transition-colors whitespace-nowrap"
            >
              <Download className="w-3.5 h-3.5" />
              Unduh File
            </button>
            <button
              onClick={onDownloadZip}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-lg bg-[#2563EB] text-white hover:bg-[#1D4ED8] transition-colors whitespace-nowrap"
            >
              <Download className="w-3.5 h-3.5" />
              ZIP Lengkap
            </button>
          </div>
        </div>

        <div className="flex-1 overflow-auto thin-scroll bg-[#F8FAFC] dark:bg-[#0B0F17] p-4">
          {activeFile.isBinary ? (
            <div className="h-full min-h-[320px] flex flex-col items-center justify-center gap-4">
              <div className="p-6 rounded-2xl bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] shadow-sm">
                <img
                  src={`data:image/png;base64,${activeFile.content}`}
                  alt={shortFileName(activeFile.path)}
                  className="w-32 h-32 object-contain"
                />
              </div>
              <div className="text-xs text-[#64748B] font-mono">
                {shortFileName(activeFile.path)} · {formatBytes(activeFile.bytes)}
              </div>
            </div>
          ) : (
            <pre className="text-[12.5px] leading-[1.6] font-mono text-[#0F172A] dark:text-[#E2E8F0]">
              <code>
                {lines.map((line, i) => (
                  <div key={i} className="table-row hover:bg-[#2563EB]/[0.04]">
                    <span className="table-cell select-none pr-4 text-right text-[#94A3B8] dark:text-[#475569] tabular-nums w-10">
                      {i + 1}
                    </span>
                    <span className="table-cell whitespace-pre">{line || ' '}</span>
                  </div>
                ))}
              </code>
            </pre>
          )}
        </div>
      </div>
    </div>
  );
}
