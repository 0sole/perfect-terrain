package com.perfectterrain.mixin;

import com.perfectterrain.world.OverworldFluidPicker;
import com.perfectterrain.world.TerrainWorldState;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseBasedChunkGeneratorMixin {

    @Shadow
    @Final
    private Holder<NoiseGeneratorSettings> settings;

    @Inject(method = "getSeaLevel", at = @At("HEAD"), cancellable = true)
    private void perfectterrain$customSeaLevel(CallbackInfoReturnable<Integer> cir) {
        if (TerrainWorldState.isActive() && this.settings.value().defaultBlock().is(Blocks.STONE)) {
            cir.setReturnValue(TerrainWorldState.getActiveConfig().seaLevel);
        }
    }

    @Inject(method = "createFluidPicker", at = @At("HEAD"), cancellable = true)
    private static void perfectterrain$customFluidPicker(
            NoiseGeneratorSettings settings,
            CallbackInfoReturnable<Aquifer.FluidPicker> cir) {
        if (TerrainWorldState.isActive() && settings.defaultBlock().is(Blocks.STONE)) {
            cir.setReturnValue(new OverworldFluidPicker(
                    TerrainWorldState.getActiveSeed(),
                    TerrainWorldState.getActiveConfig(),
                    settings.defaultFluid()));
        }
    }

    /**
     * Skip legacy 1.17 canyon/cave carvers in Overworld when Perfect Terrain is active.
     * Our 3D noise caves already handle all tunnels & caverns cleanly respecting Cave Density,
     * Cave Size, and riverbed/ocean-floor roof protection without randomly slashing flat plains!
     */
    @Inject(method = "applyCarvers", at = @At("HEAD"), cancellable = true)
    private void perfectterrain$skipLegacyCarvers(
            WorldGenRegion level, long seed, RandomState random, BiomeManager biomeManager,
            StructureManager structureManager, ChunkAccess chunk, GenerationStep.Carving step,
            CallbackInfo ci) {
        if (TerrainWorldState.isActive() && this.settings.value().defaultBlock().is(Blocks.STONE)) {
            ci.cancel();
        }
    }
}
