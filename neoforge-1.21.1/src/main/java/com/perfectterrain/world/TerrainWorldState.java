package com.perfectterrain.world;

import com.perfectterrain.core.TerrainConfig;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * Holds the pending configuration edited on the Create World screen and the active
 * configuration + seed for the currently running Overworld server.
 *
 * World safety guarantees:
 * - Existing vanilla worlds (region/*.mca present without perfectterrain.json) are NEVER altered,
 *   even if a player previously cancelled out of Create New World / Experimental Settings.
 * - Dedicated Servers can optionally place a config/perfectterrain_server.json (or PT3 share code)
 *   to auto-configure brand-new worlds!
 */
public final class TerrainWorldState {

    private static final Logger LOGGER = LoggerFactory.getLogger("PerfectTerrain");
    public static final String CONFIG_FILE_NAME = "perfectterrain.json";
    public static final String SERVER_DEFAULT_FILE = "perfectterrain_server.json";

    private static volatile TerrainConfig pendingCreateConfig = null;
    private static volatile TerrainConfig activeConfig = disabledConfig();
    private static volatile long activeSeed = 0L;

    private TerrainWorldState() {}

    private static TerrainConfig disabledConfig() {
        TerrainConfig cfg = TerrainConfig.createDefault();
        cfg.enabled = false;
        return cfg;
    }

    public static void setPendingCreateConfig(TerrainConfig cfg) {
        pendingCreateConfig = (cfg != null) ? cfg.copy() : null;
    }

    public static TerrainConfig getPendingCreateConfig() {
        return pendingCreateConfig;
    }

    public static void clearPendingCreateConfig() {
        pendingCreateConfig = null;
    }

    public static TerrainConfig getActiveConfig() {
        return activeConfig;
    }

    public static long getActiveSeed() {
        return activeSeed;
    }

    public static boolean isActive() {
        TerrainConfig cfg = activeConfig;
        return cfg != null && cfg.enabled;
    }

    /** Returns true if the world already has generated Overworld .mca region files (i.e. NOT a brand-new world). */
    private static boolean hasExistingRegionFiles(Path worldRootDir) {
        Path regionDir = worldRootDir.resolve("region");
        if (!Files.isDirectory(regionDir)) {
            return false;
        }
        try (Stream<Path> stream = Files.list(regionDir)) {
            return stream.anyMatch(p -> p.getFileName().toString().endsWith(".mca"));
        } catch (IOException e) {
            return false;
        }
    }

    /** Optional Dedicated Server default config in config/perfectterrain_server.json (JSON or PT3 share code). */
    private static TerrainConfig tryLoadServerDefaultConfig() {
        try {
            Path serverCfg = FMLPaths.CONFIGDIR.get().resolve(SERVER_DEFAULT_FILE);
            if (!Files.isRegularFile(serverCfg)) return null;
            String raw = Files.readString(serverCfg, StandardCharsets.UTF_8).trim();
            if (raw.isEmpty()) return null;
            if (raw.startsWith("PT1:") || raw.startsWith("PT2:") || raw.startsWith("PT3:")) {
                return TerrainConfig.fromShareCode(raw);
            }
            return TerrainConfig.fromJson(raw);
        } catch (Exception e) {
            LOGGER.warn("Could not read optional {}", SERVER_DEFAULT_FILE, e);
            return null;
        }
    }

    public static void onServerStart(Path worldRootDir, long worldSeed) {
        activeSeed = worldSeed;
        Path configFile = worldRootDir.resolve(CONFIG_FILE_NAME);

        // 1. Existing Perfect Terrain world -> always load its saved config
        if (Files.exists(configFile)) {
            try {
                String json = Files.readString(configFile, StandardCharsets.UTF_8);
                activeConfig = TerrainConfig.fromJson(json);
                pendingCreateConfig = null;
                LOGGER.info("Loaded Perfect Terrain config for world (enabled={}, preset={})",
                        activeConfig.enabled, activeConfig.preset.id);
                return;
            } catch (IOException e) {
                LOGGER.error("Failed to read {}", configFile, e);
            }
        }

        // 2. Existing vanilla world without perfectterrain.json -> NEVER overwrite!
        if (hasExistingRegionFiles(worldRootDir)) {
            pendingCreateConfig = null;
            activeConfig = disabledConfig();
            return;
        }

        // 3. Brand-new world created from CreateWorldScreen
        if (pendingCreateConfig != null) {
            activeConfig = pendingCreateConfig.copy();
            pendingCreateConfig = null;
            saveWorldConfig(worldRootDir, configFile, activeConfig);
            return;
        }

        // 4. Brand-new Dedicated Server world with optional config/perfectterrain_server.json
        TerrainConfig serverDefault = tryLoadServerDefaultConfig();
        if (serverDefault != null && serverDefault.enabled) {
            activeConfig = serverDefault.copy();
            saveWorldConfig(worldRootDir, configFile, activeConfig);
            return;
        }

        activeConfig = disabledConfig();
    }

    private static void saveWorldConfig(Path worldRootDir, Path configFile, TerrainConfig cfg) {
        try {
            Files.createDirectories(worldRootDir);
            Files.writeString(configFile, cfg.toJson(), StandardCharsets.UTF_8);
            LOGGER.info("Saved Perfect Terrain config for new world (enabled={}, preset={})",
                    cfg.enabled, cfg.preset.id);
        } catch (IOException e) {
            LOGGER.error("Failed to save {}", configFile, e);
        }
    }

    public static void onServerStop() {
        activeConfig = disabledConfig();
        activeSeed = 0L;
    }
}
