package com.perfectterrain.world;

import com.perfectterrain.core.TerrainConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Holds the pending configuration edited on the Create World screen and the active
 * configuration + seed for the currently running Overworld server.
 */
public final class TerrainWorldState {

    private static final Logger LOGGER = LoggerFactory.getLogger("PerfectTerrain");
    public static final String CONFIG_FILE_NAME = "perfectterrain.json";

    /** Edited by the Create New World screen; consumed when a new world starts. */
    private static volatile TerrainConfig pendingCreateConfig = null;

    /** Active world configuration used by Overworld chunk & biome generation. */
    private static volatile TerrainConfig activeConfig = disabledConfig();

    /** Active world seed for Overworld terrain sculpting. */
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

    /**
     * Called when a server / integrated singleplayer world starts.
     * If perfectterrain.json exists in the world folder, loads it.
     * Otherwise, if pendingCreateConfig was configured on CreateWorldScreen, persists and activates it.
     */
    public static void onServerStart(Path worldRootDir, long worldSeed) {
        activeSeed = worldSeed;
        Path configFile = worldRootDir.resolve(CONFIG_FILE_NAME);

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

        if (pendingCreateConfig != null) {
            activeConfig = pendingCreateConfig.copy();
            pendingCreateConfig = null;
            try {
                Files.createDirectories(worldRootDir);
                Files.writeString(configFile, activeConfig.toJson(), StandardCharsets.UTF_8);
                LOGGER.info("Saved Perfect Terrain config for new world (enabled={}, preset={})",
                        activeConfig.enabled, activeConfig.preset.id);
            } catch (IOException e) {
                LOGGER.error("Failed to save {}", configFile, e);
            }
            return;
        }

        // Existing vanilla world without Perfect Terrain data -> leave untouched
        activeConfig = disabledConfig();
    }

    public static void onServerStop() {
        activeConfig = disabledConfig();
        activeSeed = 0L;
    }
}
