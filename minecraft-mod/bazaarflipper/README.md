# BazaarFlip Assistant (Fabric, Minecraft 26.2+)

A modular, read-only, client-side Minecraft Fabric mod targeting **Minecraft 26.2 and above** (unobfuscated, Java 25) that ranks Hypixel SkyBlock Bazaar flips using the **official public Hypixel Bazaar API v2** — **no API key required**, **no automated ordering**, and **no invented fill times or trade counts**.

## Three Display Modes

1. **Full GUI (`B` key or `/bazaarflip`)**
   - Displays the complete Top 10 ranked flips list.
   - Click any row to inspect its **current Buy Orders (`sell_summary`)** and **Sell Offers (`buy_summary`)**, active order counts, book depth, and 40/30/30 score breakdown.
   - Configure **Budget**, **Sell Tax %**, and **all HUD display settings** right inside the GUI — no commands needed for normal use.
2. **Customizable On-Screen HUD**
   - Always visible while playing without opening the full GUI or typing a command.
   - Toggle **ON / OFF**, choose **Top 1, 3, 5, or 10** items, move between corners (**Top-Left / Top-Right / Bottom-Left / Bottom-Right**), and toggle **Buy/Sell Prices** and **ROI %**.
   - Automatically refreshes whenever new Bazaar data arrives.
   - Optional unbound keybind **Toggle Bazaar HUD** in *Options → Controls → BazaarFlip Assistant*.
3. **Command & Chat View (optional)**
   - `/bazaarflip` — Open Full GUI
   - `/bazaarflip chat` — Print top flips (uses your HUD item count) in chat
   - `/bazaarflip chat <1..10>` — Print a specific number of ranked flips in chat
   - `/bazaarflip hud` — Toggle on-screen HUD ON / OFF
   - `/bazaarflip hud on|off` — Explicitly enable or disable HUD
   - `/bazaarflip hud count <1..10>` — Set how many items the HUD displays

## Official Hypixel API Field Mapping

| Official API Field | Actual Market Meaning | Used For |
| --- | --- | --- |
| `sell_summary[0..4]` | Top active **Buy Orders** | Order book display & target buy order (`+ priceOffset`) |
| `buy_summary[0..4]` | Top active **Sell Offers** | Order book display & target sell offer (`- priceOffset`) |
| `quick_status.sellPrice` | Weighted instant-sell price | Fallback buy-order reference |
| `quick_status.buyPrice` | Weighted instant-buy price | Fallback sell-offer reference |
| `quick_status.sellMovingWeek` | 7-day volume sold into Buy Orders | Buy-side activity score (30%) & daily liquidity |
| `quick_status.buyMovingWeek` | 7-day volume bought from Sell Offers | Sell-side activity score (30%) & daily liquidity |
| `quick_status.sellVolume` | Current active volume in Buy Orders | Book depth display & penalty check |
| `quick_status.buyVolume` | Current active volume in Sell Offers | Book depth display & penalty check |

## Compatibility (26.2 and above)

- **Minecraft**: `>=26.2` (unobfuscated official Mojang names)
- **Java**: **Java 25**
- **Fabric Loader**: `0.19.3+`
- **Fabric API**: matching `26.2+` build

## License

MIT
