package com.perfectterrain.mixin;

import com.perfectterrain.core.TerrainConfig;
import com.perfectterrain.core.TerrainSimulator;
import com.perfectterrain.world.TerrainWorldState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {

    @Inject(method = "setInitialSpawn", at = @At("TAIL"))
    private static void perfectterrain$smartInitialSpawn(
            ServerLevel level, ServerLevelData levelData, boolean generateBonusChest,
            boolean debug, LevelLoadListener loadListener, CallbackInfo ci) {
        if (debug || !TerrainWorldState.isActive() || level.dimension() != Level.OVERWORLD) {
            return;
        }
        TerrainConfig cfg = TerrainWorldState.getActiveConfig();
        long seed = TerrainWorldState.getActiveSeed();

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
                        levelData.setSpawn(LevelData.RespawnData.of(Level.OVERWORLD, new BlockPos(cx, y, cz), 0.0F, 0.0F));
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
            levelData.setSpawn(LevelData.RespawnData.of(Level.OVERWORLD, new BlockPos(cx, realY, cz), 0.0F, 0.0F));
            return;
        }

        if (cfg.caveWorldMode) {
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
                                levelData.setSpawn(LevelData.RespawnData.of(Level.OVERWORLD, new BlockPos(dx, y, dz), 0.0F, 0.0F));
                                return;
                            }
                        }
                    }
                }
            }
            return;
        }

        BlockPos cur = levelData.getRespawnData().pos();
        var curCol = TerrainSimulator.sampleColumn(seed, cfg, cur.getX(), cur.getZ());
        if (!curCol.isOcean() && !curCol.isRiver()
                && curCol.surfaceY() >= cfg.seaLevel + 1 && curCol.surfaceY() <= cfg.seaLevel + 48) {
            return;
        }

        int[] best = TerrainSimulator.findPreviewSpawnXZ(seed, cfg);
        int realY = level.getChunkSource().getGenerator().getFirstFreeHeight(
                best[0], best[1], Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, level,
                level.getChunkSource().randomState());
        if (realY <= cfg.seaLevel) {
            realY = TerrainSimulator.sampleColumn(seed, cfg, best[0], best[1]).surfaceY() + 1;
        }
        levelData.setSpawn(LevelData.RespawnData.of(Level.OVERWORLD, new BlockPos(best[0], realY, best[1]), 0.0F, 0.0F));
    }
}
