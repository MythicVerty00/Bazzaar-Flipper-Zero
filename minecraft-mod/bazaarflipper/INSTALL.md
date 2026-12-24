# Installation Guide — BazaarFlip Assistant (Minecraft 26.2+)

## Prerequisites
1. **Minecraft Java Edition 26.2 or above** (unobfuscated)
2. **Java 25 JDK** (required for Minecraft 26.2+, Gradle 9.5+, and Loom 1.17+)
3. **Fabric Loader 0.19.3+** — install via [fabricmc.net/use/installer](https://fabricmc.net/use/installer/)
4. **Fabric API** matching your 26.2+ Minecraft version (e.g., `0.152.2+26.2`) in `.minecraft/mods/`
5. **Gradle 9.5.1+** (or IntelliJ IDEA 2025.3+ configured to use a Java 25 Gradle JVM)

## Step 1: Build the Mod JAR
1. Extract `bazaarflipper-fabric-26.2.zip`.
2. Open a terminal inside `bazaarflipper/`.
3. Verify Java 25 is active:
   ```bash
   java -version
   ```
4. Build the JAR:
   ```bash
   gradle build
   ```
5. Locate the compiled mod at `build/libs/bazaarflipper-1.0.0.jar` (do **not** use the `-sources.jar` file).

> Because Minecraft 26.2+ uses unobfuscated official Mojang names, `build.gradle` uses `net.fabricmc.fabric-loom` with standard `implementation` dependencies and produces a direct `jar` artifact (no `remapJar` step).

## Step 2: Install in Minecraft
1. Copy `bazaarflipper-1.0.0.jar` into your Fabric profile's `mods/` folder:
   - **Windows**: `%APPDATA%\.minecraft\mods\`
   - **macOS**: `~/Library/Application Support/minecraft/mods/`
   - **Linux**: `~/.minecraft/mods/`
2. Ensure the matching `fabric-api` JAR is in the same `mods/` folder.
3. Launch Minecraft using the **Fabric 26.2+** profile.

## Step 3: Use In-Game
1. Press **`B`** (rebindable under *Options → Controls → BazaarFlip Assistant*) or run `/bazaarflip` in chat.
2. Enter your **Budget (coins)** and **Sell Tax %** (default `1.25%`).
3. Click **Apply** to immediately re-rank cached Bazaar products.
4. Click any row to inspect official `quick_status` volumes, active order counts, and score breakdown.
5. Click **Copy ID** to copy the item ID if needed. All Bazaar orders on Hypixel must be placed manually.
