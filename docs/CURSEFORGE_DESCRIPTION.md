# 🌍 Perfect Terrain

**Ever spent 45 minutes creating 17 different worlds just to get one decent valley with a river that doesn't look like a dried-up ditch? Yeah, same.**

**Perfect Terrain** adds a clean, vanilla-styled **`[ Terrain ]`** tab right next to **`[ World ]`** on the *Create New World* screen so you can **sculpt and preview your Overworld live in 640×400 HD** before ever clicking Play — **100% pure code**, zero extra textures, zero datapack JSON headaches!

![Perfect Terrain Alpine Valley](https://raw.githubusercontent.com/0sole/perfect-terrain/main/docs/images/gameplay-3.jpg)
*Actual Overworld valley & river sculpted in-game with Perfect Terrain (shot on a heroic GTX 1050 Ti that refuses to retire).*

---

## ✨ Why Players Love It

### 🔭 4 Real-Time HD Preview Modes (640×400)
1. **Top-Down Map:** Ray-marched mountain cast shadows, climate-accurate snow & exposed cliff rock, forest canopies, ocean depth relief, and a **draggable emerald Spawn Pin**.
2. **Side Cross-Section (True 1:1 Scale):** Exact block-for-block proportions with distant mountain parallax, subsurface strata, caves, lava lakes, and trees.
3. **Underground Ores & Caves (True 1:1 Scale):** Preview Coal, Copper, Iron, Gold, Lapis, Redstone, Diamond, and Emerald distribution by Y-level.
4. **3D Voxel Diorama:** Rotate 360°, pan with Right-Drag or WASD, inspect cutaway caves & glowing ores, and **drag a true-scale Steve (`1.85` blocks tall)** on the Top-Down map to jump straight to that spot in 3D!

![Create World Studio](https://raw.githubusercontent.com/0sole/perfect-terrain/main/docs/images/ui-topdown.jpg)

---

### 🎛️ Full World Sculpting Controls
- **Water & Coasts:** Ocean Ratio, Island Frequency, Island Size, River Width, River Depth, Valley Width, and Custom Sea Level (`Y=32–96`, or `Y=-60–240` in Absurd Mode).
- **Land & Peaks:** Plains Ratio, Mountain Height, Mountain Width, and Cliff Steepness (smooth climbable Alps ↔ dramatic sharp peaks).
- **Climate & Flora:** Temperature Shift (Frozen ↔ Hot) and Humidity / Forest Density (Arid ↔ Lush).
- **Underground:** Cave Density, Cave Size, and Ore Richness.
- **Draggable Custom Spawn (Optional):** Turn **Custom Spawn ON** to spawn at the exact pin you dragged on the map, or **OFF** to keep the map preview-only.
- **Biome Filtering (Modded Biomes Supported!):** Search & toggle Overworld biomes ON/OFF individually — automatically detects modded biomes from **Biomes O' Plenty**, **Terralith**, and more!
- **One-Click Randomize + Real Seed Roller:** Shuffle all ratios & biomes with **Randomize All Settings**, or roll real seeds with **New Seed** (plus `<` Undo history).
- **Absurd Mode:** Removes all limits — up to **300% mountains**, **400% mega-caverns**, **500% ores**, **3D Terrain Chaos**, and **Full Cave World Mode** *(we take zero responsibility for your fall damage)*.
- **12 Built-in Presets + Dedicated `PT3:` World Code Box:** Copy your world setup as a short `PT3:` code, or paste any `PT3:` code into the dedicated box and press **Enter** to apply instantly!

![Sunset Bay](https://raw.githubusercontent.com/0sole/perfect-terrain/main/docs/images/gameplay-2.jpg)
![Full Cave World](https://raw.githubusercontent.com/0sole/perfect-terrain/main/docs/images/gameplay-4.jpg)

---

## 🌐 10 Languages Built In
Automatically matches your Minecraft language: **English**, **Türkçe**, **Русский**, **Português (BR / PT)**, **Español (ES / MX)**, **Deutsch**, **Français**, **简体中文**.

---

## 🛡️ Safe, Clean & Mod-Compatible
- **Supported Versions:** **Minecraft 1.21.1** (`NeoForge 21.1+`) and **Minecraft 26.2** (`NeoForge 26.2+`)
- **Per-World Safe:** Saves settings inside each world folder (`perfectterrain.json`). Never modifies existing vanilla worlds, the Nether, or the End.
- **Mod Compatibility:** Tested and compatible with **Biomes O' Plenty**, **Terralith**, **Sodium**, **Iris Shaders**, **Distant Horizons**, **Lithium**, **FerriteCore**, **Xaero's Minimap**, and **Xaero's World Map**. Includes built-in ocean/beach structure guards so shipwrecks and ocean ruins stay strictly in water/beaches — never on mountains.
- **Multiplayer / Dedicated Servers:** Server-safe (`Dist.CLIENT` cleanly isolated). Install on both client and server (or drop a `perfectterrain_server.json` / `PT3:` code into `config/` on dedicated servers).
