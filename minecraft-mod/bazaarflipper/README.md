# BazaarFlip Assistant (Fabric, Minecraft 26.2+)

A modular, read-only, client-side Minecraft Fabric mod targeting **Minecraft 26.2 and above** (unobfuscated, Java 25) that ranks Hypixel SkyBlock Bazaar flips using the **official public Hypixel Bazaar API v2** — **no API key required**, **no automated ordering**, and **no invented fill times or trade counts**.

## Three Display Modes

1. **Full GUI (`B` key or `/bazaarflip`)**
   - Two tabs: **Top Flips** (complete Top 10 ranked list + order-book inspector + 40/30/30 score breakdown) and **My Orders** (active manual Buy Orders & Sell Offers tracker).
   - **My Orders Tracker** (`config/bazaarflipper/orders.json`): add, edit, or remove tracked personal orders manually; continuously compares against the shared public order book (`TOP PRICE`, `OUTBID`, `UNDERCUT`, `SAME PRICE`, `INACTIVE`), shows fill progress bars, summary counts, filters, sorting, and clearly labeled rough queue/wait-time estimates. Clicking an order opens its detailed order book highlighting matching price tiers.
   - Configure **Budget**, **Sell Tax %**, **Edit HUD Position**, and all display settings directly inside the GUI — no commands needed for normal use.
2. **Customizable On-Screen HUD & Free-Form Editor**
   - Always visible while playing without opening the full GUI or typing a command.
   - Open **Edit HUD Position** from the Full GUI to drag the HUD anywhere on screen using relative coordinates (`0..1`), alignment center guides/snapping, boundary clamping, **Save / Cancel / Reset Position**.
   - Adjust **HUD Scale (50%–200%)**, **Background Opacity (0%–100%, background only — text stays opaque)**, **Background Visibility**, **Top 1 / 3 / 5 / 10**, **Buy/Sell Prices**, and **ROI %**.
   - Automatically refreshes from the shared cached Bazaar data and indicates stale data if the API fails.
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
