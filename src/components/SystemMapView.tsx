import { useMemo, useState } from 'react';
import { Search } from 'lucide-react';
import { SYSTEM_SETTING_MAP } from '../data/launcherData';

const CATEGORIES = ['Semua', 'Network', 'Device', 'Apps', 'Privacy', 'System'] as const;

export function SystemMapView() {
  const [query, setQuery] = useState('');
  const [category, setCategory] = useState<(typeof CATEGORIES)[number]>('Semua');

  const rows = useMemo(() => {
    const q = query.trim().toLowerCase();
    return SYSTEM_SETTING_MAP.filter((item) => {
      if (category !== 'Semua' && item.category !== category) return false;
      if (!q) return true;
      return (
        item.title.toLowerCase().includes(q) ||
        item.subtitle.toLowerCase().includes(q) ||
        item.action.toLowerCase().includes(q) ||
        item.keywords.some((k) => k.includes(q))
      );
    });
  }, [query, category]);

  return (
    <div className="bg-white dark:bg-[#111827] border border-[#E5E7EB] dark:border-[#1E293B] rounded-xl overflow-hidden">
      <div className="p-5 border-b border-[#E5E7EB] dark:border-[#1E293B] flex flex-col md:flex-row md:items-center justify-between gap-4">
        <div>
          <h2 className="text-lg font-bold text-[#111827] dark:text-[#F1F5F9]">
            SystemSettingMap.kt — {SYSTEM_SETTING_MAP.length} Mapping Intent
          </h2>
          <p className="text-xs text-[#64748B] mt-1">
            Setiap kata kunci di Unified Search dipetakan langsung ke Intent halaman Setelan Android.
          </p>
        </div>

        <div className="relative w-full md:w-72">
          <Search className="w-4 h-4 text-[#64748B] absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Cari keyword (wifi, baterai, adb...)"
            className="w-full pl-9 pr-3 py-2 text-xs rounded-lg bg-[#F6F7F9] dark:bg-[#0B0F17] border border-[#E5E7EB] dark:border-[#1E293B] text-[#111827] dark:text-[#F1F5F9] placeholder-[#64748B] focus:outline-none focus:ring-2 focus:ring-[#2563EB]"
          />
        </div>
      </div>

      <div className="px-5 py-3 border-b border-[#E5E7EB] dark:border-[#1E293B] flex flex-wrap items-center gap-1.5">
        {CATEGORIES.map((cat) => (
          <button
            key={cat}
            onClick={() => setCategory(cat)}
            className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap ${
              category === cat
                ? 'bg-[#2563EB] text-white'
                : 'bg-[#F6F7F9] dark:bg-[#0B0F17] text-[#475569] dark:text-[#94A3B8] hover:text-[#111827] dark:hover:text-white'
            }`}
          >
            {cat}
          </button>
        ))}
        <span className="ml-auto text-xs text-[#64748B] tabular-nums">
          Menampilkan {rows.length} hasil
        </span>
      </div>

      <div className="overflow-x-auto">
        <table className="w-full text-left text-xs">
          <thead>
            <tr className="border-b border-[#E5E7EB] dark:border-[#1E293B] text-[#64748B] font-medium bg-[#F8FAFC] dark:bg-[#0B0F17]">
              <th className="py-2.5 px-5">Setelan</th>
              <th className="py-2.5 px-4">Kategori</th>
              <th className="py-2.5 px-4">Keyword</th>
              <th className="py-2.5 px-5">Android Intent Action</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[#E5E7EB] dark:divide-[#1E293B]">
            {rows.map((item) => (
              <tr key={item.id} className="hover:bg-[#F6F7F9] dark:hover:bg-[#1E293B]/40">
                <td className="py-3 px-5">
                  <div className="font-semibold text-[#111827] dark:text-[#F1F5F9]">
                    {item.title}
                  </div>
                  <div className="text-[#64748B] mt-0.5">{item.subtitle}</div>
                </td>
                <td className="py-3 px-4 text-[#475569] dark:text-[#94A3B8] whitespace-nowrap">
                  {item.category}
                </td>
                <td className="py-3 px-4 text-[#475569] dark:text-[#94A3B8]">
                  {item.keywords.join(', ')}
                </td>
                <td className="py-3 px-5 font-mono text-[11.5px] text-[#2563EB] dark:text-[#60A5FA] whitespace-nowrap">
                  {item.action}
                </td>
              </tr>
            ))}
            {rows.length === 0 && (
              <tr>
                <td colSpan={4} className="py-10 text-center text-[#64748B]">
                  Tidak ada mapping setelan untuk pencarian &ldquo;{query}&rdquo;.
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
