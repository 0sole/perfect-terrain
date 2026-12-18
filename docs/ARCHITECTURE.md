# Perfect Terrain — Architecture & Developer Guide

Complete technical reference for maintaining, debugging, and porting **Perfect Terrain** (`perfectterrain`) across Minecraft versions and mod loaders.

---

## 1. Repository Layout

```text
Perfect Terrain/
├── core/                      # 100% pure-Java, loader-agnostic terrain & preview engine
│   └── src/main/java/com/perfectterrain/core/
│       ├── FastNoise.java         # Perlin, FBM, Ridged & C-infinity smoothRidged2D
│       ├── TerrainConfig.java     # All sliders, Absurd Mode, Custom Spawn, 12 presets, PT3/PT2/PT1 codec & JSON
│       ├── TerrainSimulator.java  # Unified heightfield, coastline, rivers, Alpine massifs, 3D caves, O(1) caches
│       ├── PreviewRenderer.java   # Parallel 640x400 HD / 220x138 Draft renderer (Top-Down, Side, Ores, 3D Diorama)
│       ├── BiomePalette.java      # Built-in biome metadata, colors, climate fallbacks & allowed-biome resolver
│       └── PresetLibrary.java     # Reads/writes user custom named presets (config/perfectterrain_presets.txt)
├── neoforge-1.21.1/           # NeoForge 1.21.1 (Java 21, Gradle 9.2.1, NeoForge 21.1+)
├── neoforge-26.2/             # NeoForge 26.2 (Java 25, NeoForge 26.2+)
├── dist/                      # Compiled clean release JARs (git-ignored)
└── docs/
    ├── ARCHITECTURE.md        # This file
    ├── ROADMAP.md             # Future plans (Modrinth, Fabric port, v1.1 ideas)
    ├── CURSEFORGE_DESCRIPTION.md
    └── images/                # UI & in-game screenshots + 400x400 / 512x512 logos (NEVER bundled in mod JARs)
```

> **Pure-Code Rule:** Release JARs MUST remain 100% pure code + lang JSONs + mixins JSON. Never bundle `docs/images/` or `localRuntime` dev mods into `src/main/resources/` or the final JAR.

---

## 2. How World Generation Works (Loader Mixins)

Both `neoforge-1.21.1` and `neoforge-26.2` share the exact same 8 mixins under `com.perfectterrain.mixin` (registered in `src/main/resources/perfectterrain.mixins.json`):

| Mixin / Class | Target | Purpose |
| :--- | :--- | :--- |
| `RandomStateMixin` | `RandomState` | Replaces Overworld `finalDensity` (`PerfectTerrainDensityFunction`) and `preliminarySurfaceLevel` (`PerfectTerrainPreliminaryDensityFunction`) when `TerrainWorldState.isActive()`. |
| `NoiseBasedChunkGeneratorMixin` | `NoiseBasedChunkGenerator` | Overrides `getSeaLevel()`, injects `OverworldFluidPicker` for `createFluidPicker()`, and skips legacy 1.17 `applyCarvers` so 3D noise caves have clean roof protection. |
| `AquiferMixin` | `Aquifer.NoiseBasedAquifer` | Eliminates both drained coastal bays/dirt barrier dams AND floating mid-air cavern waterfalls in Absurd Mode; keeps `Y < -54` deep lava lakes intact. |
| `MultiNoiseBiomeSourceMixin` | `MultiNoiseBiomeSource` (**`priority = 2000`**) | Maps Overworld biomes to `TerrainSimulator`'s climate/elevation while preserving 3D underground biomes (`deep_dark`, `lush_caves`, `dripstone_caves`) and climate/elevation-matching modded biomes (Biomes O' Plenty, Terralith). **Priority 2000 is mandatory** so it runs *after* TerraBlender's `@At("HEAD")` injection! |
| `StructureMixin` | `Structure.findValidGenerationPoint` | Hard elevation & coastline guard for `ShipwreckStructure`, `OceanRuinStructure`, `OceanMonumentStructure`, and `BuriedTreasureStructure` so ocean/beach structures can never spawn on mountains, inland meadows, or cave-world ceilings even with third-party biome mods. |
| `OreFeatureMixin` | `OreFeature` | Scales Overworld ore vein generation according to `cfg.oreRichness`. |
| `MinecraftServerMixin` | `MinecraftServer` | Applies optional draggable Custom Spawn Pin (`customSpawnEnabled`, `customSpawnX`, `customSpawnZ`) or selects a safe dry/cavern spawn when creating a new world. |
| `CreateWorldScreenMixin` (client-only) | `CreateWorldScreen` | Injects the native vanilla-styled **`Terrain`** tab (`PerfectTerrainTab` + `PerfectTerrainStudioWidget`) right next to **`World`**. |

### World State & Safety (`TerrainWorldState.java`)
- Each Perfect Terrain world persists its settings in `<world>/perfectterrain.json`.
- Existing vanilla saves are strictly protected (`hasExistingRegionFiles` prevents `pendingCreateConfig` from touching pre-existing worlds).
- Dedicated servers are 100% safe (`PerfectTerrainClient` uses `@Mod(value = MOD_ID, dist = Dist.CLIENT)` on 1.21.1; zero client-only imports in `PerfectTerrainMod`). Dedicated servers can optionally place `config/perfectterrain_server.json` (raw JSON or a `PT3:` code).

---

## 3. Core Terrain Math Invariants (Do Not Break!)

1. **Continuous Shoreline (`TerrainSimulator.java`):**
   - Ocean height converges continuously to `sea` as `landMask -> 0` (zero coastal step cliffs).
   - Rivers carve estuaries seamlessly into shallow ocean (`-0.12 < landMask <= 0.0`).
   - `minecraft:beach` is restricted to genuine ocean coasts, never inland riverbanks.
2. **Smooth Alpine Ridges (`FastNoise.smoothRidged2D`):**
   - Uses hyperbolic smooth ridges `sqrt(v^2 + k^2) - k` blended with normalized `mtnDome` so low `cliffSteepness` makes broad rounded Alps and high `cliffSteepness` makes crisp peaks — never sharp folded-paper knife creases.
3. **Aquifer Preliminary Offset (`-9`):**
   - `computePreliminaryDensityFast` offsets surface by `-9` (`y <= surfaceY - 9`) to match Vanilla's `+8` aquifer check and prevent drained coastal trenches.
4. **Submerged Cave Roof Protection:**
   - Underwater columns enforce `roofMargin >= 8` and `cheeseMargin >= 14` (even in Absurd Mode) so oceans and rivers never drain into underground caverns.
5. **Thread-Local Caches:**
   - `sampleColumnCached` and `sampleSurfaceYCached` use a 1024-slot thread-local cache — safe across worker threads (including C2ME & Distant Horizons!).

---

## 4. UI & Preview Architecture (`PerfectTerrainStudioWidget.java`)

- **Progressive 2-Pass Async Rendering:** Instant `220×138` draft while dragging sliders, followed by `640×400` HD pass after 90ms idle on a dedicated daemon worker thread (`PerfectTerrain-Preview`).
- **4 Preview Views:** Top-Down Map (12-step ray-marched mountain shadows + Steve + draggable Spawn Pin), 1:1 Side Cross-Section, 1:1 Underground Ores & Caves, and `168×168` HD 3D Voxel Diorama (linked to Top-Down Steve position!).
- **Top Control Toolbar:** Separated cleanly above `canvasY` so scale badges and 3D info never overlap buttons at GUI Scale 2x, 3x, or 4x.
- **Presets Tab:** Pinned **Dedicated `PT3:` World Code Box** at the very top (paste & press **Enter** to apply instantly, or click Apply/Copy), followed by a separate Preset Name + Save bar, Reset, Saved Presets, and 12 Built-in Presets.
- **10 Synchronized Languages** (`assets/perfectterrain/lang/` in BOTH 1.21.1 and 26.2 — currently **174 keys each**):
  `en_us`, `tr_tr`, `ru_ru`, `pt_br`, `pt_pt`, `es_es`, `es_mx`, `de_de`, `fr_fr`, `zh_cn`.

---

## 5. NeoForge 1.21.1 vs 26.2 API Differences

When editing UI/client or server hooks, keep both modules in parity while respecting these Minecraft 26.2 API changes:

| Area | NeoForge 1.21.1 (Java 21) | NeoForge 26.2 (Java 25) |
| :--- | :--- | :--- |
| Rendering | `GuiGraphics` | `GuiGraphicsExtractor` (`extractWidgetRenderState`) |
| Create World Tabs | `TabNavigationBar` | `MenuTabBar` |
| Input Events | `mouseClicked(double, double, int)`, `keyPressed(int, int, int)`, `charTyped(char, int)` | `MouseButtonEvent`, `KeyEvent`, `CharacterEvent` |
| Resource IDs | `ResourceLocation` | `Identifier` |
| Button Subclassing | `Button` | `Button.Plain` |
| Respawn / Spawn | `ServerLevelData.setSpawn(...)` | `LevelData.RespawnData` |
| Client Mod Entry | `@Mod(value = MOD_ID, dist = Dist.CLIENT)` (`PerfectTerrainClient`) | Handled cleanly via client-only mixin/UI classes |

---

## 6. Build, Test & Release Commands

### Build Release JARs
```powershell
# 1.21.1 (requires Java 21 toolchain, auto-managed by Gradle)
cd "C:\Users\adcbu\OneDrive\Desktop\Perfect Terrain\neoforge-1.21.1"
.\gradlew.bat build --no-daemon

# 26.2 (requires Java 25 toolchain)
cd "C:\Users\adcbu\OneDrive\Desktop\Perfect Terrain\neoforge-26.2"
.\gradlew.bat build --no-daemon
```
Copy outputs to `dist/`:
- `neoforge-1.21.1/build/libs/perfectterrain-<ver>+mc1.21.1-neoforge.jar`
- `neoforge-26.2/build/libs/perfectterrain-<ver>+mc26.2-neoforge.jar`

### Run Dev Client (1.21.1)
```powershell
cd "C:\Users\adcbu\OneDrive\Desktop\Perfect Terrain\neoforge-1.21.1"
.\gradlew.bat runClient
```
Dev-only `localRuntime` mods (never bundled into JAR): Sodium `0.6.13` (`Pb3OXVqC` — pinned to avoid 0.8.15 ModDevGradle JarJar conflict), Iris `1.8.12` (`t3ruzodq`), Distant Horizons `3.4.1`, Lithium, FerriteCore, Xaero's Minimap & World Map, Just Zoom, Konkrete, Biomes O' Plenty, TerraBlender, GlitchCore, Terralith, Lithostitched.

### Release Checklist
1. Verify all 10 lang JSON files in BOTH `neoforge-1.21.1` and `neoforge-26.2` have identical key counts.
2. Build BOTH `1.21.1` and `26.2` with `.\gradlew.bat build --no-daemon`.
3. Inspect JAR contents (`jar tf`) to confirm zero PNGs/JPGs or dev mods leaked in.
4. Update `dist/`, commit & push source to `https://github.com/0sole/perfect-terrain`.
5. Upload JARs to CurseForge (Project ID `1877086`) and Modrinth.
