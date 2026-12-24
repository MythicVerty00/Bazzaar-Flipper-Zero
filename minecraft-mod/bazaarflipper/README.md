# BazaarFlip Assistant (Fabric, Minecraft 26.2+)

A modular, read-only, client-side Minecraft Fabric mod targeting **Minecraft 26.2 and above** (unobfuscated, Java 25) that ranks Hypixel SkyBlock Bazaar flips using the **official public Hypixel Bazaar API v2** — **no API key required**, **no automated ordering**, and **no invented fill times or trade counts**.

## Features

- Fetches all Bazaar products from `https://api.hypixel.net/v2/skyblock/bazaar` (public endpoint, zero API key needed).
- Editable investment budget and configurable sales tax percentage (defaults to standard `1.25%`; supports Flipper Upgrade `1.125%`, `1.0%`, or custom rates).
- Balanced scoring system (configurable in `config/bazaarflipper/config.json`):
  - **40%** Net profit margin (winsorized net ROI % after taxes)
  - **30%** Buy-side trading activity (`log1p(quick_status.sellMovingWeek)`)
  - **30%** Sell-side trading activity (`log1p(quick_status.buyMovingWeek)`)
- Smooth **liquidity penalty** when your investment budget represents a large fraction of the item's official 7-day-averaged daily coin flow or exceeds active book depth.
- Periodic JSON snapshot persistence under `config/bazaarflipper/snapshots/` with automatic retention pruning.
- In-game GUI (`B` key or `/bazaarflip`) built with the modern `GuiGraphicsExtractor` / `extractRenderState` pipeline and `MouseButtonEvent` input API.
- Strictly manual order placement: never sends packets, chat commands, or clicks in Hypixel Bazaar menus.

## Compatibility (26.2 and above)

- **Minecraft**: `>=26.2` (unobfuscated official Mojang names — no Yarn remapping needed)
- **Java**: **Java 25**
- **Fabric Loader**: `0.19.3+`
- **Fabric Loom**: `1.17-SNAPSHOT` (`net.fabricmc.fabric-loom` plugin, no remapping)
- **Fabric API**: `0.152.2+26.2` (or matching build for newer 26.x releases)
- **Gradle**: `9.5.1+`

## Official Hypixel API Field Mapping

| Official API Field | Actual Market Meaning | Used For |
| --- | --- | --- |
| `sell_summary[0].pricePerUnit` | Highest active **Buy Order** | Target buy order (`+ priceOffset`) |
| `buy_summary[0].pricePerUnit` | Lowest active **Sell Offer** | Target sell offer (`- priceOffset`) |
| `quick_status.sellPrice` | Weighted instant-sell price | Fallback buy-order reference |
| `quick_status.buyPrice` | Weighted instant-buy price | Fallback sell-offer reference |
| `quick_status.sellMovingWeek` | 7-day volume sold into Buy Orders | Buy-side activity score (30%) & daily liquidity |
| `quick_status.buyMovingWeek` | 7-day volume bought from Sell Offers | Sell-side activity score (30%) & daily liquidity |
| `quick_status.sellVolume` | Current active volume in Buy Orders | Book depth display & penalty check |
| `quick_status.buyVolume` | Current active volume in Sell Offers | Book depth display & penalty check |

## Building from Source

```bash
cd bazaarflipper
gradle build
```

The compiled mod JAR is generated at:
`build/libs/bazaarflipper-1.0.0.jar`

Copy that JAR (alongside **Fabric API** for your 26.2+ version) into `.minecraft/mods/`.
Because Minecraft 26.2+ is unobfuscated and `fabric.mod.json` declares `"minecraft": ">=26.2"`, the JAR loads directly on 26.2 and newer compatible 26.x releases as long as Mojang/Fabric do not introduce breaking API changes in future drops.

## License

MIT
