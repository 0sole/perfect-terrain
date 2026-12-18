# Perfect Terrain — Roadmap & Future Ideas

## Live Status (v1.0.0 — Published!)
- **GitHub:** https://github.com/0sole/perfect-terrain
- **CurseForge:** https://www.curseforge.com/minecraft/mc-mods/perfect-terrain (Project ID: `1877086`, approved & live for **NeoForge 1.21.1** and **NeoForge 26.2**)

---

## Immediate Next Steps (High Impact, Low Effort)
1. **Publish on Modrinth** — Upload the exact same `dist/perfectterrain-1.0.0+mc1.21.1-neoforge.jar` & `26.2` JARs + `docs/images/logo-pixel-400x400.png` + `docs/CURSEFORGE_DESCRIPTION.md` + 8 gallery screenshots to Modrinth (doubles reach & adds Modrinth monetization alongside CurseForge Rewards).
2. **Add Issues URL on CurseForge** — Now that CurseForge approved the project, enable the Issues link in Authors Console pointing to `https://github.com/0sole/perfect-terrain/issues`.
3. **Short-Form Showcase Videos** — Post 20–25s vertical showcase clips (YouTube Shorts / TikTok / Instagram Reels + Reddit `r/feedthebeast`) demonstrating:
   - Slider → live 3D Diorama → Draggable Steve → Spawn Pin → instant in-game Alpine Valley reveal.
   - Absurd Mode → Full Cave World showcase + pinned `PT3:` world code in comments.
4. **Automated One-Command Publishing (`mod-publish-plugin`)** — Wire CurseForge API token + Modrinth token via environment variables into `build.gradle` so future v1.0.1 / v1.1.0 releases publish to both platforms in one command.

---

## Future Mod Updates (v1.1.0+)

### Platform Expansion
- **Fabric 1.21.1 Port** — `core/` is already 100% pure Java and loader-independent! Only the ~8 thin mixins + `PerfectTerrainStudioWidget` wrapper need a `fabric-1.21.1/` subproject (roughly doubles total audience).

### Terrain & Feature Ideas
- **Floating Islands / Sky Archipelago Toggle** (dedicated slider or Absurd preset with natural sky-island undersides & waterfalls).
- **Volcano / Caldera & Crater Basin Option** (optional dramatic volcanic peaks / ring valleys).
- **Per-Biome Weight Sliders** (not just ON/OFF — make Cherry Grove or Snowy Peaks 3x more common).
- **Structure Density / Spacing Sliders** (Villages, Outposts, Ancient Cities, Dungeons).
- **In-Game Preview Command / Map Viewer** (read-only view of your current world's `PT3:` code & settings from Pause Menu).
- **Modded Biome Preset Profiles** (auto-aware presets when Biomes O' Plenty, Terralith, or Regions Unexplored are detected).

---

## Separate Future Project Idea (User's Backlog)
- **`Create: Cybernetics Plus`** (NeoForge 1.21.1 addon for `createcybernetics` `0.5.3+`):
  - Quality-of-life fixes, bug fixes, and gameplay/balance mechanic tweaks for Create: Cybernetics (energy/charging, HUD/implant overview screen, scavenge/repair QoL, etc.).
  - Keep separate from Perfect Terrain — start cleanly from a fresh NeoForge 1.21.1 template when ready (no rushing!).
