import { Download } from 'lucide-react';

export type ActiveView = 'flips' | 'orders' | 'hud' | 'snapshots' | 'source' | 'install';

interface TopBarProps {
  activeView: ActiveView;
  onChangeView: (view: ActiveView) => void;
  onDownloadMod: () => void;
  downloading: boolean;
}

const NAV_ITEMS: { id: ActiveView; label: string }[] = [
  { id: 'flips', label: 'Top Flips' },
  { id: 'orders', label: 'My Orders' },
  { id: 'hud', label: 'HUD Editor' },
  { id: 'snapshots', label: 'Snapshots' },
  { id: 'source', label: 'Mod Source' },
  { id: 'install', label: 'Install Guide' },
];

export function TopBar({ activeView, onChangeView, onDownloadMod, downloading }: TopBarProps) {
  return (
    <header className="sticky top-0 z-30 border-b border-[#232C3B] bg-[#0C1016]/95 backdrop-blur-sm">
      <div className="mx-auto flex h-14 max-w-[1360px] items-center justify-between gap-8 px-4 sm:px-6">
        <button
          type="button"
          onClick={() => onChangeView('flips')}
          className="font-display text-lg font-semibold tracking-tight text-[#E6EDF3] whitespace-nowrap shrink-0 cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#E0A639] rounded"
        >
          BazaarFlip Assistant
        </button>

        <nav className="flex items-center gap-6 overflow-x-auto text-sm font-medium" aria-label="Primary navigation">
          {NAV_ITEMS.map((item) => {
            const active = activeView === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => onChangeView(item.id)}
                className={`relative py-4 whitespace-nowrap shrink-0 cursor-pointer transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#E0A639] ${
                  active ? 'text-[#E6EDF3]' : 'text-[#8B949E] hover:text-[#E6EDF3]'
                }`}
              >
                {item.label}
                {active && (
                  <span
                    className="absolute inset-x-0 bottom-0 h-[2px] bg-[#E0A639]"
                    aria-hidden="true"
                  />
                )}
              </button>
            );
          })}
        </nav>

        <button
          type="button"
          onClick={onDownloadMod}
          disabled={downloading}
          className="inline-flex items-center gap-2 rounded-md bg-[#E0A639] px-4 py-2 text-xs font-semibold text-[#0C1016] transition-colors hover:bg-[#F0B84B] disabled:opacity-60 whitespace-nowrap shrink-0 cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#E0A639] focus-visible:ring-offset-2 focus-visible:ring-offset-[#0C1016]"
        >
          <Download className="h-3.5 w-3.5" aria-hidden="true" />
          {downloading ? 'Preparing ZIP' : 'Download Mod ZIP'}
        </button>
      </div>
    </header>
  );
}
