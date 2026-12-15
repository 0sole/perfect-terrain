package com.perfectterrain.mixin;

import com.perfectterrain.core.TerrainConfig;
import com.perfectterrain.core.TerrainSimulator;
import com.perfectterrain.world.TerrainWorldState;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.structures.BuriedTreasureStructure;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentStructure;
import net.minecraft.world.level.levelgen.structure.structures.OceanRuinStructure;
import net.minecraft.world.level.levelgen.structure.structures.ShipwreckStructure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * Hard elevation & coastline guard for ocean/beach structures (Shipwrecks, Ocean Ruins,
 * Ocean Monuments, Buried Treasure).
 *
 * Prevents shipwrecks or underwater ruins from ever spawning on mountains, inland meadows,
 * or cave-world ceilings — even when third-party biome mods (Biomes O' Plenty, Terralith,
 * Regions Unexplored, etc.) inject custom climate/structure tags.
 */
@Mixin(Structure.class)
public abstract class StructureMixin {

    @Inject(method = "findValidGenerationPoint", at = @At("HEAD"), cancellable = true)
    private void perfectterrain$guardOceanStructures(
            Structure.GenerationContext context,
            CallbackInfoReturnable<Optional<Structure.GenerationStub>> cir) {
        if (!TerrainWorldState.isActive()) return;

        Object self = this;
        boolean isShipwreck = self instanceof ShipwreckStructure;
        boolean isOceanRuin = self instanceof OceanRuinStructure;
        boolean isMonument = self instanceof OceanMonumentStructure;
        boolean isTreasure = self instanceof BuriedTreasureStructure;
        if (!isShipwreck && !isOceanRuin && !isMonument && !isTreasure) return;

        if (!(context.chunkGenerator() instanceof NoiseBasedChunkGenerator nbcg)) return;
        if (!nbcg.generatorSettings().value().defaultBlock().is(Blocks.STONE)) return;

        TerrainConfig cfg = TerrainWorldState.getActiveConfig();
        if (cfg.caveWorldMode) {
            cir.setReturnValue(Optional.empty());
            return;
        }

        long seed = TerrainWorldState.getActiveSeed();
        int sea = cfg.seaLevel;
        ChunkPos cp = context.chunkPos();
        int cx = cp.getMiddleBlockX();
        int cz = cp.getMiddleBlockZ();
        int minX = cp.getMinBlockX();
        int minZ = cp.getMinBlockZ();
        int maxX = cp.getMaxBlockX();
        int maxZ = cp.getMaxBlockZ();

        TerrainSimulator.ColumnSample center = TerrainSimulator.sampleColumnCached(seed, cfg, cx, cz);
        int s0 = center.surfaceY();
        int s1 = TerrainSimulator.sampleSurfaceYCached(seed, cfg, minX, minZ);
        int s2 = TerrainSimulator.sampleSurfaceYCached(seed, cfg, maxX, minZ);
        int s3 = TerrainSimulator.sampleSurfaceYCached(seed, cfg, minX, maxZ);
        int s4 = TerrainSimulator.sampleSurfaceYCached(seed, cfg, maxX, maxZ);

        int maxSurf = Math.max(s0, Math.max(Math.max(s1, s2), Math.max(s3, s4)));
        int minSurf = Math.min(s0, Math.min(Math.min(s1, s2), Math.min(s3, s4)));

        if (isShipwreck) {
            ShipwreckStructure ship = (ShipwreckStructure) self;
            if (ship.isBeached) {
                String b = center.biomeId();
                boolean isCoast = center.isOcean()
                        || "minecraft:beach".equals(b)
                        || "minecraft:snowy_beach".equals(b)
                        || "minecraft:stony_shore".equals(b);
                if (!isCoast || maxSurf > sea + 3 || minSurf > sea + 1 || (maxSurf - minSurf) > 4) {
                    cir.setReturnValue(Optional.empty());
                }
            } else {
                if (!center.isOcean() || maxSurf > sea - 3) {
                    cir.setReturnValue(Optional.empty());
                }
            }
            return;
        }

        if (isOceanRuin) {
            if (!center.isOcean() || maxSurf > sea - 2) {
                cir.setReturnValue(Optional.empty());
            }
            return;
        }

        if (isMonument) {
            if (!center.isOcean() || maxSurf > sea - 8) {
                cir.setReturnValue(Optional.empty());
            }
            return;
        }

        if (isTreasure) {
            String b = center.biomeId();
            boolean isBeach = "minecraft:beach".equals(b) || "minecraft:snowy_beach".equals(b);
            if (!isBeach || maxSurf > sea + 4 || minSurf > sea + 2) {
                cir.setReturnValue(Optional.empty());
            }
        }
    }
}
