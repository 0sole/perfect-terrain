package com.perfectterrain.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Overworld biome catalog with map colors, topsoil colors, and climate targets
 * for both the live preview and biome include/exclude remapping.
 */
public final class BiomePalette {

    public enum Category {
        OCEAN, RIVER, BEACH, PLAINS, FOREST, COLD, DRY, JUNGLE, SWAMP, MOUNTAIN, SPECIAL
    }

    public record BiomeInfo(
            String id,
            String defaultName,
            Category category,
            double temp,      // -1.0 (frozen) to +1.0 (hot)
            double humidity,  // -1.0 (arid) to +1.0 (lush)
            int mapRgb,       // Top-down map color (0xRRGGBB)
            int topRgb        // Side-view topsoil block color (0xRRGGBB)
    ) {}

    private static final Map<String, BiomeInfo> BY_ID = new LinkedHashMap<>();
    private static final List<BiomeInfo> ALL = new ArrayList<>();

    static {
        // Oceans & Water
        add("minecraft:ocean", "Ocean", Category.OCEAN, 0.0, 0.0, 0x2658A8, 0x7C8F66);
        add("minecraft:deep_ocean", "Deep Ocean", Category.OCEAN, 0.0, 0.0, 0x1A3D7A, 0x5D6B55);
        add("minecraft:warm_ocean", "Warm Ocean", Category.OCEAN, 0.8, 0.2, 0x2FA3B8, 0xD8CE9E);
        add("minecraft:frozen_ocean", "Frozen Ocean", Category.OCEAN, -0.9, 0.0, 0x7FA8D6, 0xA8C5E0);
        add("minecraft:river", "River", Category.RIVER, 0.0, 0.4, 0x3478D6, 0x768970);
        add("minecraft:beach", "Beach", Category.BEACH, 0.3, 0.0, 0xE2D59B, 0xE2D59B);

        // Plains & Meadows
        add("minecraft:plains", "Plains", Category.PLAINS, 0.15, 0.0, 0x7CB342, 0x6AA839);
        add("minecraft:sunflower_plains", "Sunflower Plains", Category.PLAINS, 0.20, 0.05, 0x8DC246, 0x7BB53D);
        add("minecraft:meadow", "Meadow", Category.PLAINS, -0.05, 0.25, 0x68A85B, 0x5F9E54);

        // Forests
        add("minecraft:forest", "Forest", Category.FOREST, 0.10, 0.30, 0x4E8E36, 0x55943C);
        add("minecraft:birch_forest", "Birch Forest", Category.FOREST, 0.12, 0.20, 0x6FA34B, 0x74A851);
        add("minecraft:dark_forest", "Dark Forest", Category.FOREST, 0.05, 0.55, 0x355E27, 0x3E6930);
        add("minecraft:cherry_grove", "Cherry Grove", Category.FOREST, 0.08, 0.35, 0xE89BB5, 0x7BB84B);
        add("minecraft:taiga", "Taiga", Category.COLD, -0.35, 0.30, 0x4C7351, 0x5A805B);
        add("minecraft:old_growth_pine_taiga", "Old Growth Taiga", Category.COLD, -0.40, 0.45, 0x5A6B47, 0x6A5437);

        // Cold / Snow
        add("minecraft:snowy_plains", "Snowy Plains", Category.COLD, -0.80, -0.10, 0xE8F1F5, 0xF0F6FA);
        add("minecraft:snowy_taiga", "Snowy Taiga", Category.COLD, -0.75, 0.30, 0xB8D0D8, 0xE4EEF2);
        add("minecraft:ice_spikes", "Ice Spikes", Category.COLD, -0.95, 0.10, 0x9AD3E8, 0xB8E2F2);

        // Warm / Dry
        add("minecraft:savanna", "Savanna", Category.DRY, 0.65, -0.35, 0xA8A446, 0x9E9B3E);
        add("minecraft:desert", "Desert", Category.DRY, 0.90, -0.75, 0xE5CF8B, 0xE5CF8B);
        add("minecraft:badlands", "Badlands", Category.DRY, 0.85, -0.60, 0xC86B3C, 0xC86B3C);

        // Lush / Wet
        add("minecraft:jungle", "Jungle", Category.JUNGLE, 0.70, 0.85, 0x3B8C28, 0x459C2E);
        add("minecraft:bamboo_jungle", "Bamboo Jungle", Category.JUNGLE, 0.72, 0.90, 0x55A630, 0x57A832);
        add("minecraft:swamp", "Swamp", Category.SWAMP, 0.25, 0.75, 0x506B47, 0x4E6842);
        add("minecraft:mangrove_swamp", "Mangrove Swamp", Category.SWAMP, 0.50, 0.88, 0x4A6E3A, 0x595142);

        // Mountains
        add("minecraft:windswept_hills", "Windswept Hills", Category.MOUNTAIN, -0.15, 0.0, 0x6F876A, 0x7A8774);
        add("minecraft:stony_peaks", "Stony Peaks", Category.MOUNTAIN, 0.35, -0.10, 0x8E9296, 0x8C9094);
        add("minecraft:jagged_peaks", "Jagged Peaks", Category.MOUNTAIN, -0.55, 0.15, 0xD2DCE2, 0xEEF4F8);
        add("minecraft:frozen_peaks", "Frozen Peaks", Category.MOUNTAIN, -0.80, 0.20, 0xC5E0F0, 0xDDF0FA);
        add("minecraft:snowy_slopes", "Snowy Slopes", Category.MOUNTAIN, -0.65, 0.25, 0xDEEBF2, 0xF2F7FA);

        // Special
        add("minecraft:mushroom_fields", "Mushroom Fields", Category.SPECIAL, 0.10, 0.60, 0x856A87, 0x7E6782);
    }

    private static void add(String id, String name, Category cat, double temp, double hum, int mapRgb, int topRgb) {
        BiomeInfo info = new BiomeInfo(id, name, cat, temp, hum, mapRgb, topRgb);
        BY_ID.put(id, info);
        ALL.add(info);
    }

    public static List<BiomeInfo> getAllBuiltIn() {
        return Collections.unmodifiableList(ALL);
    }

    public static BiomeInfo get(String id) {
        BiomeInfo info = BY_ID.get(id);
        if (info != null) return info;
        // Generate deterministic pleasant color for modded/unknown biomes
        int h = id.hashCode();
        int r = 70 + ((h >>> 16) & 0x7F);
        int g = 90 + ((h >>> 8) & 0x7F);
        int b = 60 + (h & 0x7F);
        int rgb = ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
        String nice = formatName(id);
        return new BiomeInfo(id, nice, Category.PLAINS, 0.0, 0.0, rgb, rgb);
    }

    public static String formatName(String id) {
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        String[] words = path.split("_");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (w.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    /**
     * Picks the best allowed biome matching climate & terrain class when the primary biome is excluded.
     */
    public static String resolveAllowed(String preferredId, TerrainConfig cfg, boolean isWater, boolean isMountain, double temp, double humidity) {
        if (cfg.isBiomeAllowed(preferredId)) {
            return preferredId;
        }
        String best = null;
        double bestDist = Double.MAX_VALUE;
        for (BiomeInfo info : ALL) {
            if (!cfg.isBiomeAllowed(info.id)) continue;
            double penalty = 0.0;
            boolean infoWater = (info.category == Category.OCEAN || info.category == Category.RIVER);
            if (infoWater != isWater) penalty += 2.5;
            if (isMountain && info.category != Category.MOUNTAIN) penalty += 0.8;
            double dt = info.temp - temp;
            double dh = info.humidity - humidity;
            double dist = dt * dt + dh * dh + penalty;
            if (dist < bestDist) {
                bestDist = dist;
                best = info.id;
            }
        }
        return best != null ? best : preferredId;
    }
}
