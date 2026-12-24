import { Download } from 'lucide-react';

interface InstallGuideViewProps {
  onDownloadMod: () => void;
  downloading: boolean;
}

export function InstallGuideView({ onDownloadMod, downloading }: InstallGuideViewProps) {
  return (
    <div className="max-w-4xl space-y-10">
      <div className="flex flex-wrap items-start justify-between gap-4 border-b border-[#232C3B] pb-6">
        <div>
          <h1 className="font-display text-2xl font-semibold tracking-tight text-[#E6EDF3]">
            Build & Installation Guide
          </h1>
          <p className="mt-1.5 text-sm text-[#8B949E] max-w-2xl leading-relaxed">
            BazaarFlip Assistant targets Minecraft Java Edition 26.2 and above (unobfuscated) with Fabric Loader 0.19.3+, Fabric API 0.152.2+26.2, and Java 25. No Hypixel API key is required.
          </p>
        </div>
        <button
          type="button"
          onClick={onDownloadMod}
          disabled={downloading}
          className="inline-flex items-center gap-2 rounded-md bg-[#E0A639] px-4 py-2 text-xs font-semibold text-[#0C1016] hover:bg-[#F0B84B] disabled:opacity-60 transition-colors cursor-pointer whitespace-nowrap"
        >
          <Download className="h-3.5 w-3.5" aria-hidden="true" />
          Download Mod ZIP
        </button>
      </div>

      <section className="space-y-4">
        <h2 className="font-display text-lg font-semibold text-[#E6EDF3]">
          01. Build the Mod JAR
        </h2>
        <ol className="space-y-3 text-sm text-[#CBD5E1] leading-relaxed list-decimal list-inside">
          <li>
            Extract <span className="font-mono text-xs text-[#E6EDF3]">bazaarflipper-fabric-26.2.zip</span> to any local folder.
          </li>
          <li>
            Install <span className="font-medium text-[#E6EDF3]">Java 25 JDK</span> and Gradle 9.5.1+, or open the folder in IntelliJ IDEA 2025.3+ configured with a Java 25 Gradle JVM.
          </li>
          <li>
            Run <span className="font-mono text-xs text-[#E6EDF3]">gradle build</span> inside the extracted <span className="font-mono text-xs text-[#E6EDF3]">bazaarflipper/</span> folder (uses <span className="font-mono text-xs text-[#94A3B8]">net.fabricmc.fabric-loom</span> with no remapping).
          </li>
          <li>
            Copy <span className="font-mono text-xs text-[#E6EDF3]">build/libs/bazaarflipper-1.0.0.jar</span> (skip the <span className="font-mono text-xs text-[#94A3B8]">-sources.jar</span>) into your Fabric <span className="font-mono text-xs text-[#E6EDF3]">mods/</span> directory alongside the matching <span className="font-mono text-xs text-[#E6EDF3]">fabric-api</span> JAR for 26.2+.
          </li>
        </ol>
      </section>

      <section className="space-y-4">
        <h2 className="font-display text-lg font-semibold text-[#E6EDF3]">
          02. In-Game Controls
        </h2>
        <div className="overflow-x-auto rounded-lg border border-[#232C3B] bg-[#131922]">
          <table className="w-full border-collapse text-left text-[13px]">
            <thead>
              <tr className="border-b border-[#232C3B] bg-[#0F141C] text-[12px] font-medium text-[#8B949E]">
                <th className="px-4 py-2.5">Action</th>
                <th className="px-4 py-2.5">Binding / Path</th>
                <th className="px-4 py-2.5">Behavior</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#1D2532] text-[#CBD5E1]">
              <tr>
                <td className="px-4 py-2.5 font-medium text-[#E6EDF3]">Full GUI</td>
                <td className="px-4 py-2.5 font-mono text-xs">B key or /bazaarflip</td>
                <td className="px-4 py-2.5 text-[#94A3B8]">Top Flips, My Orders tab, order book, budget/tax, and Edit HUD Position</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-medium text-[#E6EDF3]">HUD Editor & Overlay</td>
                <td className="px-4 py-2.5 font-mono text-xs">Edit HUD Position or /bazaarflip hud</td>
                <td className="px-4 py-2.5 text-[#94A3B8]">Free-form drag positioning, guides, scale (50–200%), BG opacity (0–100%), Top 1/3/5/10</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-medium text-[#E6EDF3]">My Orders Storage</td>
                <td className="px-4 py-2.5 font-mono text-xs">config/bazaarflipper/orders.json</td>
                <td className="px-4 py-2.5 text-[#94A3B8]">Manually tracked Buy Orders & Sell Offers saved across sessions</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-medium text-[#E6EDF3]">Chat View</td>
                <td className="px-4 py-2.5 font-mono text-xs">/bazaarflip chat [1-10]</td>
                <td className="px-4 py-2.5 text-[#94A3B8]">Prints current ranked flips directly in client chat</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-medium text-[#E6EDF3]">Edit Settings</td>
                <td className="px-4 py-2.5 font-mono text-xs">config/bazaarflipper/config.json</td>
                <td className="px-4 py-2.5 text-[#94A3B8]">Budget, tax %, weights, liquidity penalty, HUD layout & appearance</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-medium text-[#E6EDF3]">Saved Snapshots</td>
                <td className="px-4 py-2.5 font-mono text-xs">config/bazaarflipper/snapshots/</td>
                <td className="px-4 py-2.5 text-[#94A3B8]">Timestamped JSON snapshots with auto-pruning</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-medium text-[#E6EDF3]">Order Placement</td>
                <td className="px-4 py-2.5 font-mono text-xs">Manual only</td>
                <td className="px-4 py-2.5 text-[#94A3B8]">Never sends packets or automates Hypixel menus</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section className="space-y-4">
        <h2 className="font-display text-lg font-semibold text-[#E6EDF3]">
          03. Official Hypixel Bazaar v2 Field Mapping
        </h2>
        <p className="text-sm text-[#8B949E] leading-relaxed">
          Hypixel names Bazaar API v2 fields from the perspective of a player executing an instant transaction. Both the Fabric mod and this live preview handle this accurately without inventing trade counts or fill times.
        </p>
        <div className="overflow-x-auto rounded-lg border border-[#232C3B] bg-[#131922]">
          <table className="w-full border-collapse text-left text-[13px]">
            <thead>
              <tr className="border-b border-[#232C3B] bg-[#0F141C] text-[12px] font-medium text-[#8B949E]">
                <th className="px-4 py-2.5">API Field</th>
                <th className="px-4 py-2.5">Market Meaning</th>
                <th className="px-4 py-2.5">Usage in Scoring</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#1D2532] text-[#CBD5E1]">
              <tr>
                <td className="px-4 py-2.5 font-mono text-xs text-[#E6EDF3]">sell_summary[0]</td>
                <td className="px-4 py-2.5">Highest active Buy Order</td>
                <td className="px-4 py-2.5 text-[#94A3B8]">Target Buy Order price (+ priceOffset)</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-mono text-xs text-[#E6EDF3]">buy_summary[0]</td>
                <td className="px-4 py-2.5">Lowest active Sell Offer</td>
                <td className="px-4 py-2.5 text-[#94A3B8]">Target Sell Offer price (- priceOffset)</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-mono text-xs text-[#E6EDF3]">quick_status.sellMovingWeek</td>
                <td className="px-4 py-2.5">7d instant-sell volume (into Buy Orders)</td>
                <td className="px-4 py-2.5 text-[#94A3B8]">30% buy-side activity & daily liquidity floor</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-mono text-xs text-[#E6EDF3]">quick_status.buyMovingWeek</td>
                <td className="px-4 py-2.5">7d instant-buy volume (from Sell Offers)</td>
                <td className="px-4 py-2.5 text-[#94A3B8]">30% sell-side activity & daily liquidity floor</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-mono text-xs text-[#E6EDF3]">quick_status.sellVolume / buyVolume</td>
                <td className="px-4 py-2.5">Current resting order book volume</td>
                <td className="px-4 py-2.5 text-[#94A3B8]">Liquidity depth penalty & display</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
