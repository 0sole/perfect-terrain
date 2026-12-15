package com.perfectterrain.core;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Pure-Java configuration model for Perfect Terrain v3.1 (Natural Worldgen Edition).
 * Supports safe Survival ranges, limitless Absurd Mode, river valley sculpting, and climate shifts.
 */
public final class TerrainConfig {

    public enum Preset {
        BALANCED("balanced", false),
        BUILDERS_PLAINS("builders_plains", false),
        ALPINE_PEAKS("alpine_peaks", false),
        ARCHIPELAGO("archipelago", false),
        RIVERLANDS("riverlands", false),
        RICH_UNDERGROUND("rich_underground", false),
        GRAND_CANYONS("grand_canyons", false),
        ENDLESS_OCEAN("endless_ocean", false),
        FLAT_OASIS("flat_oasis", false),
        HOLLOW_CAVE_WORLD("hollow_cave_world", true),
        MEGA_MOUNTAINS("mega_mountains", true),
        SHATTERED_CHAOS("shattered_chaos", true),
        CUSTOM("custom", false);

        public final String id;
        public final boolean absurdPreset;

        Preset(String id, boolean absurdPreset) {
            this.id = id;
            this.absurdPreset = absurdPreset;
        }

        public static Preset byId(String id) {
            for (Preset p : values()) {
                if (p.id.equalsIgnoreCase(id)) return p;
            }
            return CUSTOM;
        }
    }

    public boolean enabled = true;
    public boolean absurdMode = false;
    public boolean caveWorldMode = false;
    public Preset preset = Preset.BALANCED;

    /** Water, Islands & Rivers */
    public double oceanRatio = 0.32;       // 0.0 .. 1.0
    public double islandFrequency = 0.28;  // 0.0 .. 1.0 (Absurd: 2.0)
    public double islandSize = 0.55;       // 0.0 .. 1.0 (Absurd: 0.05 .. 2.5)
    public double riverSize = 0.48;        // 0.0 .. 1.0 (Absurd: 2.5)
    public double riverDepth = 0.45;       // 0.0 .. 1.0 (Absurd: 2.5) — 3..10+ blocks deep U-channel
    public double valleyWidth = 0.60;      // 0.0 .. 1.0 (Absurd: 2.0) — wide gentle river valleys & floodplains
    public int seaLevel = 63;              // 32..96 (Absurd: -60..240)

    /** Mountains & Plains */
    public double plainsRatio = 0.55;      // 0.0 .. 1.0
    public double mountainHeight = 0.50;   // 0.0 .. 1.0 (Absurd: 3.0)
    public double mountainWidth = 0.52;    // 0.0 .. 1.0 (Absurd: 2.5)

    /** Climate */
    public double climateTemp = 0.0;       // -1.0 (Frozen) .. 0.0 (Balanced) .. +1.0 (Hot/Desert)
    public double climateHumidity = 0.05;  // -1.0 (Arid)   .. 0.0 (Balanced) .. +1.0 (Lush Forests/Jungles)

    /** Underground */
    public double caveDensity = 0.48;      // 0.0 .. 1.0 (Absurd: 2.0)
    public double caveSize = 1.00;         // 0.25 .. 1.6 (Absurd: 4.0)
    public double oreRichness = 0.50;      // 0.0 .. 1.0 (Absurd: 5.0)

    /** Absurd / Expert sculpting */
    public double terrainScale = 1.00;     // 0.25 .. 4.0
    public double cliffSteepness = 0.40;   // 0.0 .. 2.0
    public double terrainChaos = 0.25;     // 0.0 .. 3.0

    /** Custom Spawn Pin (OFF = preview-only / auto safe spawn, ON = spawns at chosen map pin X/Z) */
    public boolean customSpawnEnabled = false;
    public int customSpawnX = 0;
    public int customSpawnZ = 0;

    /** Disabled biome resource locations (e.g. "minecraft:desert") */
    public final Set<String> excludedBiomes = new LinkedHashSet<>();

    public TerrainConfig() {}

    public static TerrainConfig createDefault() {
        TerrainConfig cfg = new TerrainConfig();
        cfg.applyPreset(Preset.BALANCED);
        return cfg;
    }

    public double maxIslandFrequency() { return absurdMode ? 2.0 : 1.0; }
    public double maxIslandSize() { return absurdMode ? 2.5 : 1.0; }
    public double maxMountainHeight() { return absurdMode ? 3.0 : 1.0; }
    public double maxMountainWidth() { return absurdMode ? 2.5 : 1.0; }
    public double maxRiverSize() { return absurdMode ? 2.5 : 1.0; }
    public double maxRiverDepth() { return absurdMode ? 2.5 : 1.0; }
    public double maxValleyWidth() { return absurdMode ? 2.0 : 1.0; }
    public int minSeaLevel() { return absurdMode ? -60 : 32; }
    public int maxSeaLevel() { return absurdMode ? 240 : 96; }
    public double maxCaveDensity() { return absurdMode ? 2.0 : 1.0; }
    public double maxOreRichness() { return absurdMode ? 5.0 : 1.0; }

    public void applyPreset(Preset p) {
        this.preset = p;
        this.enabled = true;
        this.absurdMode = p.absurdPreset;
        this.caveWorldMode = false;
        this.riverDepth = 0.45;
        this.valleyWidth = 0.62;
        this.climateTemp = 0.0;
        this.climateHumidity = 0.08;
        this.caveSize = 1.0;
        this.terrainScale = 1.0;
        this.cliffSteepness = 0.40;
        this.terrainChaos = 0.25;
        this.customSpawnEnabled = false;
        this.customSpawnX = 0;
        this.customSpawnZ = 0;

        switch (p) {
            case BALANCED -> {
                oceanRatio = 0.32; islandFrequency = 0.28; islandSize = 0.55;
                plainsRatio = 0.55; mountainHeight = 0.50; mountainWidth = 0.52;
                riverSize = 0.48; seaLevel = 63; caveDensity = 0.48; oreRichness = 0.50;
            }
            case BUILDERS_PLAINS -> {
                oceanRatio = 0.16; islandFrequency = 0.14; islandSize = 0.78;
                plainsRatio = 0.90; mountainHeight = 0.26; mountainWidth = 0.42;
                riverSize = 0.42; riverDepth = 0.35; valleyWidth = 0.80;
                seaLevel = 63; caveDensity = 0.40; oreRichness = 0.55;
                cliffSteepness = 0.20; terrainChaos = 0.08; climateHumidity = 0.12;
            }
            case ALPINE_PEAKS -> {
                oceanRatio = 0.22; islandFrequency = 0.20; islandSize = 0.68;
                plainsRatio = 0.32; mountainHeight = 0.95; mountainWidth = 0.76;
                riverSize = 0.52; riverDepth = 0.55; valleyWidth = 0.68;
                seaLevel = 63; caveDensity = 0.55; oreRichness = 0.65;
                cliffSteepness = 0.75; climateTemp = -0.22;
            }
            case ARCHIPELAGO -> {
                oceanRatio = 0.70; islandFrequency = 0.85; islandSize = 0.38;
                plainsRatio = 0.58; mountainHeight = 0.52; mountainWidth = 0.42;
                riverSize = 0.25; riverDepth = 0.35; valleyWidth = 0.65;
                seaLevel = 65; caveDensity = 0.48; oreRichness = 0.55;
                climateTemp = 0.20; climateHumidity = 0.25;
            }
            case RIVERLANDS -> {
                oceanRatio = 0.18; islandFrequency = 0.32; islandSize = 0.65;
                plainsRatio = 0.68; mountainHeight = 0.48; mountainWidth = 0.55;
                riverSize = 0.88; riverDepth = 0.58; valleyWidth = 0.85;
                seaLevel = 63; caveDensity = 0.46; oreRichness = 0.52;
                climateHumidity = 0.28;
            }
            case RICH_UNDERGROUND -> {
                oceanRatio = 0.28; islandFrequency = 0.28; islandSize = 0.58;
                plainsRatio = 0.54; mountainHeight = 0.58; mountainWidth = 0.55;
                riverSize = 0.46; seaLevel = 63; caveDensity = 0.82; oreRichness = 0.96;
                caveSize = 1.40;
            }
            case GRAND_CANYONS -> {
                oceanRatio = 0.14; islandFrequency = 0.18; islandSize = 0.75;
                plainsRatio = 0.45; mountainHeight = 0.78; mountainWidth = 0.80;
                riverSize = 0.90; riverDepth = 0.85; valleyWidth = 0.42;
                seaLevel = 56; caveDensity = 0.58; oreRichness = 0.65;
                cliffSteepness = 1.05; climateTemp = 0.55; climateHumidity = -0.45;
            }
            case ENDLESS_OCEAN -> {
                oceanRatio = 0.90; islandFrequency = 0.92; islandSize = 0.24;
                plainsRatio = 0.65; mountainHeight = 0.38; mountainWidth = 0.32;
                riverSize = 0.12; seaLevel = 68; caveDensity = 0.50; oreRichness = 0.65;
            }
            case FLAT_OASIS -> {
                oceanRatio = 0.06; islandFrequency = 0.08; islandSize = 0.90;
                plainsRatio = 0.96; mountainHeight = 0.10; mountainWidth = 0.25;
                riverSize = 0.58; riverDepth = 0.40; valleyWidth = 0.88;
                seaLevel = 63; caveDensity = 0.32; oreRichness = 0.50;
                cliffSteepness = 0.15; terrainChaos = 0.05; climateTemp = 0.30; climateHumidity = 0.15;
            }
            case HOLLOW_CAVE_WORLD -> {
                absurdMode = true;
                caveWorldMode = true;
                oceanRatio = 0.10; islandFrequency = 0.20; islandSize = 0.80;
                plainsRatio = 0.40; mountainHeight = 1.20; mountainWidth = 1.00;
                riverSize = 0.30; seaLevel = 20; caveDensity = 1.60; oreRichness = 2.20;
                caveSize = 2.50; terrainScale = 1.15; cliffSteepness = 0.90; terrainChaos = 1.10;
            }
            case MEGA_MOUNTAINS -> {
                absurdMode = true;
                oceanRatio = 0.22; islandFrequency = 0.22; islandSize = 1.20;
                plainsRatio = 0.24; mountainHeight = 2.55; mountainWidth = 1.65;
                riverSize = 1.15; riverDepth = 0.85; valleyWidth = 1.25;
                seaLevel = 63; caveDensity = 0.95; oreRichness = 1.60;
                caveSize = 1.80; terrainScale = 1.45; cliffSteepness = 1.15; terrainChaos = 0.70;
            }
            case SHATTERED_CHAOS -> {
                absurdMode = true;
                oceanRatio = 0.38; islandFrequency = 1.45; islandSize = 0.48;
                plainsRatio = 0.15; mountainHeight = 2.10; mountainWidth = 0.95;
                riverSize = 1.35; riverDepth = 1.10; valleyWidth = 0.70;
                seaLevel = 58; caveDensity = 1.25; oreRichness = 2.00;
                caveSize = 2.00; terrainScale = 0.70; cliffSteepness = 1.55; terrainChaos = 2.35;
            }
            case CUSTOM -> {}
        }
        clampAll();
    }

    public void markCustom() {
        this.preset = Preset.CUSTOM;
    }

    public void clampAll() {
        oceanRatio = clamp(oceanRatio, 0.0, 1.0);
        islandFrequency = clamp(islandFrequency, 0.0, maxIslandFrequency());
        islandSize = clamp(islandSize, absurdMode ? 0.05 : 0.0, maxIslandSize());
        plainsRatio = clamp(plainsRatio, 0.0, 1.0);
        mountainHeight = clamp(mountainHeight, 0.0, maxMountainHeight());
        mountainWidth = clamp(mountainWidth, 0.0, maxMountainWidth());
        riverSize = clamp(riverSize, 0.0, maxRiverSize());
        riverDepth = clamp(riverDepth, 0.0, maxRiverDepth());
        valleyWidth = clamp(valleyWidth, 0.0, maxValleyWidth());
        seaLevel = Math.max(minSeaLevel(), Math.min(maxSeaLevel(), seaLevel));
        climateTemp = clamp(climateTemp, -1.0, 1.0);
        climateHumidity = clamp(climateHumidity, -1.0, 1.0);
        caveDensity = clamp(caveDensity, 0.0, maxCaveDensity());
        oreRichness = clamp(oreRichness, 0.0, maxOreRichness());
        caveSize = clamp(caveSize, 0.25, 4.0);
        terrainScale = clamp(terrainScale, 0.25, 4.0);
        cliffSteepness = clamp(cliffSteepness, 0.0, 2.0);
        terrainChaos = clamp(terrainChaos, 0.0, 3.0);
        if (!absurdMode) {
            caveWorldMode = false;
        }
    }

    private static double clamp(double v, double lo, double hi) {
        if (Double.isNaN(v)) return (lo + hi) * 0.5;
        return Math.max(lo, Math.min(hi, v));
    }

    public boolean isBiomeAllowed(String biomeId) {
        return !excludedBiomes.contains(biomeId);
    }

    public void setBiomeAllowed(String biomeId, boolean allowed) {
        if (allowed) excludedBiomes.remove(biomeId);
        else excludedBiomes.add(biomeId);
    }

    public TerrainConfig copy() {
        TerrainConfig c = new TerrainConfig();
        c.copyFrom(this);
        return c;
    }

    public void copyFrom(TerrainConfig src) {
        this.enabled = src.enabled;
        this.absurdMode = src.absurdMode;
        this.caveWorldMode = src.caveWorldMode;
        this.preset = src.preset;
        this.oceanRatio = src.oceanRatio;
        this.islandFrequency = src.islandFrequency;
        this.islandSize = src.islandSize;
        this.plainsRatio = src.plainsRatio;
        this.mountainHeight = src.mountainHeight;
        this.mountainWidth = src.mountainWidth;
        this.riverSize = src.riverSize;
        this.riverDepth = src.riverDepth;
        this.valleyWidth = src.valleyWidth;
        this.seaLevel = src.seaLevel;
        this.climateTemp = src.climateTemp;
        this.climateHumidity = src.climateHumidity;
        this.caveDensity = src.caveDensity;
        this.oreRichness = src.oreRichness;
        this.caveSize = src.caveSize;
        this.terrainScale = src.terrainScale;
        this.cliffSteepness = src.cliffSteepness;
        this.terrainChaos = src.terrainChaos;
        this.customSpawnEnabled = src.customSpawnEnabled;
        this.customSpawnX = src.customSpawnX;
        this.customSpawnZ = src.customSpawnZ;
        this.excludedBiomes.clear();
        this.excludedBiomes.addAll(src.excludedBiomes);
        this.clampAll();
    }

    /** Shareable preset code (PT3 supports all fields; PT2 & PT1 remain backwards-compatible). */
    public String toShareCode() {
        StringBuilder sb = new StringBuilder();
        sb.append("PT3:")
                .append(enabled ? 1 : 0).append(':')
                .append(absurdMode ? 1 : 0).append(':')
                .append(caveWorldMode ? 1 : 0).append(':')
                .append(pct(oceanRatio)).append(':')
                .append(pct(islandFrequency)).append(':')
                .append(pct(islandSize)).append(':')
                .append(pct(plainsRatio)).append(':')
                .append(pct(mountainHeight)).append(':')
                .append(pct(mountainWidth)).append(':')
                .append(pct(riverSize)).append(':')
                .append(pct(riverDepth)).append(':')
                .append(pct(valleyWidth)).append(':')
                .append(seaLevel).append(':')
                .append(pct(climateTemp)).append(':')
                .append(pct(climateHumidity)).append(':')
                .append(pct(caveDensity)).append(':')
                .append(pct(oreRichness)).append(':')
                .append(pct(caveSize)).append(':')
                .append(pct(terrainScale)).append(':')
                .append(pct(cliffSteepness)).append(':')
                .append(pct(terrainChaos));
        if (!excludedBiomes.isEmpty()) {
            sb.append('|');
            boolean first = true;
            for (String b : excludedBiomes) {
                if (!first) sb.append(',');
                first = false;
                sb.append(b.startsWith("minecraft:") ? b.substring("minecraft:".length()) : b);
            }
        }
        return sb.toString();
    }

    public static TerrainConfig fromShareCode(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        String[] halves = s.split("\\|", 2);
        String[] parts = halves[0].split(":");
        try {
            TerrainConfig cfg = new TerrainConfig();
            if (s.startsWith("PT3:") && parts.length >= 22) {
                cfg.enabled = Integer.parseInt(parts[1]) != 0;
                cfg.absurdMode = Integer.parseInt(parts[2]) != 0;
                cfg.caveWorldMode = Integer.parseInt(parts[3]) != 0;
                cfg.oceanRatio = Integer.parseInt(parts[4]) / 100.0;
                cfg.islandFrequency = Integer.parseInt(parts[5]) / 100.0;
                cfg.islandSize = Integer.parseInt(parts[6]) / 100.0;
                cfg.plainsRatio = Integer.parseInt(parts[7]) / 100.0;
                cfg.mountainHeight = Integer.parseInt(parts[8]) / 100.0;
                cfg.mountainWidth = Integer.parseInt(parts[9]) / 100.0;
                cfg.riverSize = Integer.parseInt(parts[10]) / 100.0;
                cfg.riverDepth = Integer.parseInt(parts[11]) / 100.0;
                cfg.valleyWidth = Integer.parseInt(parts[12]) / 100.0;
                cfg.seaLevel = Integer.parseInt(parts[13]);
                cfg.climateTemp = Integer.parseInt(parts[14]) / 100.0;
                cfg.climateHumidity = Integer.parseInt(parts[15]) / 100.0;
                cfg.caveDensity = Integer.parseInt(parts[16]) / 100.0;
                cfg.oreRichness = Integer.parseInt(parts[17]) / 100.0;
                cfg.caveSize = Integer.parseInt(parts[18]) / 100.0;
                cfg.terrainScale = Integer.parseInt(parts[19]) / 100.0;
                cfg.cliffSteepness = Integer.parseInt(parts[20]) / 100.0;
                cfg.terrainChaos = Integer.parseInt(parts[21]) / 100.0;
            } else if (s.startsWith("PT2:") && parts.length >= 18) {
                cfg.enabled = Integer.parseInt(parts[1]) != 0;
                cfg.absurdMode = Integer.parseInt(parts[2]) != 0;
                cfg.caveWorldMode = Integer.parseInt(parts[3]) != 0;
                cfg.oceanRatio = Integer.parseInt(parts[4]) / 100.0;
                cfg.islandFrequency = Integer.parseInt(parts[5]) / 100.0;
                cfg.islandSize = Integer.parseInt(parts[6]) / 100.0;
                cfg.plainsRatio = Integer.parseInt(parts[7]) / 100.0;
                cfg.mountainHeight = Integer.parseInt(parts[8]) / 100.0;
                cfg.mountainWidth = Integer.parseInt(parts[9]) / 100.0;
                cfg.riverSize = Integer.parseInt(parts[10]) / 100.0;
                cfg.seaLevel = Integer.parseInt(parts[11]);
                cfg.caveDensity = Integer.parseInt(parts[12]) / 100.0;
                cfg.oreRichness = Integer.parseInt(parts[13]) / 100.0;
                cfg.caveSize = Integer.parseInt(parts[14]) / 100.0;
                cfg.terrainScale = Integer.parseInt(parts[15]) / 100.0;
                cfg.cliffSteepness = Integer.parseInt(parts[16]) / 100.0;
                cfg.terrainChaos = Integer.parseInt(parts[17]) / 100.0;
            } else if (s.startsWith("PT1:") && parts.length >= 12) {
                cfg.enabled = Integer.parseInt(parts[1]) != 0;
                cfg.oceanRatio = Integer.parseInt(parts[2]) / 100.0;
                cfg.islandFrequency = Integer.parseInt(parts[3]) / 100.0;
                cfg.islandSize = Integer.parseInt(parts[4]) / 100.0;
                cfg.plainsRatio = Integer.parseInt(parts[5]) / 100.0;
                cfg.mountainHeight = Integer.parseInt(parts[6]) / 100.0;
                cfg.mountainWidth = Integer.parseInt(parts[7]) / 100.0;
                cfg.riverSize = Integer.parseInt(parts[8]) / 100.0;
                cfg.seaLevel = Integer.parseInt(parts[9]);
                cfg.caveDensity = Integer.parseInt(parts[10]) / 100.0;
                cfg.oreRichness = Integer.parseInt(parts[11]) / 100.0;
            } else {
                return null;
            }
            cfg.preset = Preset.CUSTOM;
            if (halves.length == 2 && !halves[1].isBlank()) {
                for (String token : halves[1].split(",")) {
                    String t = token.trim();
                    if (!t.isEmpty()) cfg.excludedBiomes.add(t.contains(":") ? t : "minecraft:" + t);
                }
            }
            cfg.clampAll();
            return cfg;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int pct(double v) {
        return (int) Math.round(v * 100.0);
    }

    public String toJson() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"enabled\": ").append(enabled).append(",\n");
        sb.append("  \"absurdMode\": ").append(absurdMode).append(",\n");
        sb.append("  \"caveWorldMode\": ").append(caveWorldMode).append(",\n");
        sb.append("  \"preset\": \"").append(preset.id).append("\",\n");
        sb.append(String.format(Locale.ROOT, "  \"oceanRatio\": %.4f,\n", oceanRatio));
        sb.append(String.format(Locale.ROOT, "  \"islandFrequency\": %.4f,\n", islandFrequency));
        sb.append(String.format(Locale.ROOT, "  \"islandSize\": %.4f,\n", islandSize));
        sb.append(String.format(Locale.ROOT, "  \"plainsRatio\": %.4f,\n", plainsRatio));
        sb.append(String.format(Locale.ROOT, "  \"mountainHeight\": %.4f,\n", mountainHeight));
        sb.append(String.format(Locale.ROOT, "  \"mountainWidth\": %.4f,\n", mountainWidth));
        sb.append(String.format(Locale.ROOT, "  \"riverSize\": %.4f,\n", riverSize));
        sb.append(String.format(Locale.ROOT, "  \"riverDepth\": %.4f,\n", riverDepth));
        sb.append(String.format(Locale.ROOT, "  \"valleyWidth\": %.4f,\n", valleyWidth));
        sb.append("  \"seaLevel\": ").append(seaLevel).append(",\n");
        sb.append(String.format(Locale.ROOT, "  \"climateTemp\": %.4f,\n", climateTemp));
        sb.append(String.format(Locale.ROOT, "  \"climateHumidity\": %.4f,\n", climateHumidity));
        sb.append(String.format(Locale.ROOT, "  \"caveDensity\": %.4f,\n", caveDensity));
        sb.append(String.format(Locale.ROOT, "  \"oreRichness\": %.4f,\n", oreRichness));
        sb.append(String.format(Locale.ROOT, "  \"caveSize\": %.4f,\n", caveSize));
        sb.append(String.format(Locale.ROOT, "  \"terrainScale\": %.4f,\n", terrainScale));
        sb.append(String.format(Locale.ROOT, "  \"cliffSteepness\": %.4f,\n", cliffSteepness));
        sb.append(String.format(Locale.ROOT, "  \"terrainChaos\": %.4f,\n", terrainChaos));
        sb.append("  \"customSpawnEnabled\": ").append(customSpawnEnabled).append(",\n");
        sb.append("  \"customSpawnX\": ").append(customSpawnX).append(",\n");
        sb.append("  \"customSpawnZ\": ").append(customSpawnZ).append(",\n");
        sb.append("  \"excludedBiomes\": [");
        boolean first = true;
        for (String b : excludedBiomes) {
            if (!first) sb.append(", ");
            first = false;
            sb.append('"').append(b.replace("\"", "")).append('"');
        }
        sb.append("]\n}\n");
        return sb.toString();
    }

    public static TerrainConfig fromJson(String json) {
        TerrainConfig cfg = createDefault();
        if (json == null || json.isBlank()) return cfg;
        cfg.enabled = readBoolean(json, "enabled", cfg.enabled);
        cfg.absurdMode = readBoolean(json, "absurdMode", cfg.absurdMode);
        cfg.caveWorldMode = readBoolean(json, "caveWorldMode", cfg.caveWorldMode);
        cfg.preset = Preset.byId(readString(json, "preset", cfg.preset.id));
        cfg.oceanRatio = readDouble(json, "oceanRatio", cfg.oceanRatio);
        cfg.islandFrequency = readDouble(json, "islandFrequency", cfg.islandFrequency);
        cfg.islandSize = readDouble(json, "islandSize", cfg.islandSize);
        cfg.plainsRatio = readDouble(json, "plainsRatio", cfg.plainsRatio);
        cfg.mountainHeight = readDouble(json, "mountainHeight", cfg.mountainHeight);
        cfg.mountainWidth = readDouble(json, "mountainWidth", cfg.mountainWidth);
        cfg.riverSize = readDouble(json, "riverSize", cfg.riverSize);
        cfg.riverDepth = readDouble(json, "riverDepth", cfg.riverDepth);
        cfg.valleyWidth = readDouble(json, "valleyWidth", cfg.valleyWidth);
        cfg.seaLevel = (int) Math.round(readDouble(json, "seaLevel", cfg.seaLevel));
        cfg.climateTemp = readDouble(json, "climateTemp", cfg.climateTemp);
        cfg.climateHumidity = readDouble(json, "climateHumidity", cfg.climateHumidity);
        cfg.caveDensity = readDouble(json, "caveDensity", cfg.caveDensity);
        cfg.oreRichness = readDouble(json, "oreRichness", cfg.oreRichness);
        cfg.caveSize = readDouble(json, "caveSize", cfg.caveSize);
        cfg.terrainScale = readDouble(json, "terrainScale", cfg.terrainScale);
        cfg.cliffSteepness = readDouble(json, "cliffSteepness", cfg.cliffSteepness);
        cfg.terrainChaos = readDouble(json, "terrainChaos", cfg.terrainChaos);
        cfg.customSpawnEnabled = readBoolean(json, "customSpawnEnabled", cfg.customSpawnEnabled);
        cfg.customSpawnX = (int) Math.round(readDouble(json, "customSpawnX", cfg.customSpawnX));
        cfg.customSpawnZ = (int) Math.round(readDouble(json, "customSpawnZ", cfg.customSpawnZ));
        cfg.excludedBiomes.clear();
        cfg.excludedBiomes.addAll(readStringArray(json, "excludedBiomes"));
        cfg.clampAll();
        return cfg;
    }

    private static boolean readBoolean(String json, String key, boolean def) {
        String val = extractScalar(json, key);
        return val == null ? def : "true".equalsIgnoreCase(val.trim());
    }

    private static double readDouble(String json, String key, double def) {
        String val = extractScalar(json, key);
        if (val == null) return def;
        try { return Double.parseDouble(val.trim()); } catch (NumberFormatException e) { return def; }
    }

    private static String readString(String json, String key, String def) {
        String val = extractScalar(json, key);
        if (val == null) return def;
        String t = val.trim();
        if (t.startsWith("\"") && t.endsWith("\"") && t.length() >= 2) return t.substring(1, t.length() - 1);
        return t;
    }

    private static String extractScalar(String json, String key) {
        String needle = "\"" + key + "\"";
        int idx = json.indexOf(needle);
        if (idx < 0) return null;
        int colon = json.indexOf(':', idx + needle.length());
        if (colon < 0) return null;
        int start = colon + 1;
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) start++;
        int end = start;
        while (end < json.length()) {
            char ch = json.charAt(end);
            if (ch == ',' || ch == '}' || ch == '\n' || ch == '\r') break;
            end++;
        }
        return json.substring(start, end);
    }

    private static Set<String> readStringArray(String json, String key) {
        String needle = "\"" + key + "\"";
        int idx = json.indexOf(needle);
        if (idx < 0) return Collections.emptySet();
        int open = json.indexOf('[', idx + needle.length());
        int close = json.indexOf(']', open + 1);
        if (open < 0 || close < 0) return Collections.emptySet();
        String inner = json.substring(open + 1, close).trim();
        if (inner.isEmpty()) return Collections.emptySet();
        Set<String> out = new LinkedHashSet<>();
        for (String item : inner.split(",")) {
            String t = item.trim();
            if (t.startsWith("\"") && t.endsWith("\"") && t.length() >= 2) t = t.substring(1, t.length() - 1);
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    public int contentHash() {
        return Objects.hash(enabled, absurdMode, caveWorldMode, oceanRatio, islandFrequency, islandSize,
                plainsRatio, mountainHeight, mountainWidth, riverSize, riverDepth, valleyWidth,
                seaLevel, climateTemp, climateHumidity, caveDensity, oreRichness,
                caveSize, terrainScale, cliffSteepness, terrainChaos,
                customSpawnEnabled, customSpawnX, customSpawnZ, excludedBiomes);
    }
}
