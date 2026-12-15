package com.perfectterrain.mixin;

import com.perfectterrain.core.TerrainConfig;
import com.perfectterrain.core.TerrainSimulator;
import com.perfectterrain.world.TerrainWorldState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ensures new Perfect Terrain worlds always spawn the player on safe, scenic dry land
 * (even in Archipelago / Endless Ocean presets!) — and inside an actual open cavern
 * in Full Cave World mode instead of stranded on top of the stone roof!
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {

    @Inject(method = "setInitialSpawn", at = @At("TAIL"))
    private static void perfectterrain$smartInitialSpawn(
            ServerLevel level, ServerLevelData levelData, boolean generateBonusChest, boolean debug,
            CallbackInfo ci) {
        if (debug || !TerrainWorldState.isActive() || level.dimension() != Level.OVERWORLD) {
            return;
        }
        TerrainConfig cfg = TerrainWorldState.getActiveConfig();
        long seed = TerrainWorldState.getActiveSeed();

        // If user enabled Custom Spawn Pin on the live preview map, spawn directly at (customSpawnX, customSpawnZ)!
        if (cfg.customSpawnEnabled) {
            int cx = cfg.customSpawnX;
            int cz = cfg.customSpawnZ;
            if (cfg.caveWorldMode) {
                var col = TerrainSimulator.sampleColumn(seed, cfg, cx, cz);
                for (int y = 16; y <= Math.min(130, col.surfaceY() - 12); y++) {
                    boolean floorSolid = !TerrainSimulator.isCave(seed, cfg, cx, y - 1, cz, col.surfaceY());
                    boolean headClear = TerrainSimulator.isCave(seed, cfg, cx, y, cz, col.surfaceY())
                            && TerrainSimulator.isCave(seed, cfg, cx, y + 1, cz, col.surfaceY())
                            && TerrainSimulator.isCave(seed, cfg, cx, y + 2, cz, col.surfaceY());
                    if (floorSolid && headClear) {
                        levelData.setSpawn(new BlockPos(cx, y, cz), 0.0F);
                        return;
                    }
                }
            }
            int realY = level.getChunkSource().getGenerator().getFirstFreeHeight(
                    cx, cz, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, level,
                    level.getChunkSource().randomState());
            var col = TerrainSimulator.sampleColumn(seed, cfg, cx, cz);
            if (realY <= -60) {
                realY = Math.max(cfg.seaLevel + 1, col.surfaceY() + 1);
            }
            levelData.setSpawn(new BlockPos(cx, realY, cz), 0.0F);
            return;
        }

        if (cfg.caveWorldMode) {
            // Find a spacious real cavern floor underground near (0, 0)!
            for (int r = 0; r <= 240; r += 8) {
                for (int dx = -r; dx <= r; dx += (r == 0 ? 8 : Math.max(8, r / 2))) {
                    for (int dz = -r; dz <= r; dz += (r == 0 ? 8 : Math.max(8, r / 2))) {
                        var col = TerrainSimulator.sampleColumn(seed, cfg, dx, dz);
                        for (int y = 16; y <= Math.min(130, col.surfaceY() - 12); y++) {
                            boolean floorSolid = !TerrainSimulator.isCave(seed, cfg, dx, y - 1, dz, col.surfaceY());
                            boolean headClear = TerrainSimulator.isCave(seed, cfg, dx, y, dz, col.surfaceY())
                                    && TerrainSimulator.isCave(seed, cfg, dx, y + 1, dz, col.surfaceY())
                                    && TerrainSimulator.isCave(seed, cfg, dx, y + 2, dz, col.surfaceY());
                            if (floorSolid && headClear) {
                                levelData.setSpawn(new BlockPos(dx, y, dz), 0.0F);
                                return;
                            }
                        }
                    }
                }
            }
            return;
        }

        // Check if vanilla's chosen spawn is already safe dry non-steep land
        BlockPos cur = levelData.getSpawnPos();
        var curCol = TerrainSimulator.sampleColumn(seed, cfg, cur.getX(), cur.getZ());
        if (!curCol.isOcean() && !curCol.isRiver()
                && curCol.surfaceY() >= cfg.seaLevel + 1 && curCol.surfaceY() <= cfg.seaLevel + 48) {
            return;
        }

        // Otherwise spiral outward from (0, 0) to find the closest safe dry island/plain!
        int bestX = 0, bestZ = 0;
        double bestScore = Double.MAX_VALUE;
        boolean foundDry = false;

        for (int r = 0; r <= 1280; r += 16) {
            int step = r < 256 ? 16 : 32;
            for (int x = -r; x <= r; x += step) {
                for (int z = -r; z <= r; z += step) {
                    if (r > 0 && Math.abs(x) < r && Math.abs(z) < r) continue;
                    var col = TerrainSimulator.sampleColumn(seed, cfg, x, z);
                    if (!col.isOcean() && !col.isRiver() && col.surfaceY() >= cfg.seaLevel + 1) {
                        int nY = TerrainSimulator.sampleColumn(seed, cfg, x + 6, z).surfaceY();
                        int slope = Math.abs(col.surfaceY() - nY);
                        double elevPenalty = Math.max(0, col.surfaceY() - (cfg.seaLevel + 35)) * 4.0;
                        double score = r + slope * 18.0 + elevPenalty;
                        if (score < bestScore) {
                            bestScore = score;
                            bestX = x;
                            bestZ = z;
                            foundDry = true;
                        }
                    }
                }
            }
            if (foundDry && bestScore < r + 40.0) {
                break;
            }
        }

        if (foundDry) {
            int realY = level.getChunkSource().getGenerator().getFirstFreeHeight(
                    bestX, bestZ, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, level,
                    level.getChunkSource().randomState());
            if (realY <= cfg.seaLevel) {
                realY = TerrainSimulator.sampleColumn(seed, cfg, bestX, bestZ).surfaceY() + 1;
            }
            levelData.setSpawn(new BlockPos(bestX, realY, bestZ), 0.0F);
        }
    }
}
