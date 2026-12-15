package com.perfectterrain.mixin;

import com.perfectterrain.core.TerrainConfig;
import com.perfectterrain.world.PerfectTerrainDensityFunction;
import com.perfectterrain.world.PerfectTerrainPreliminaryDensityFunction;
import com.perfectterrain.world.TerrainWorldState;
import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RandomState.class)
public abstract class RandomStateMixin {

    @Shadow
    @Final
    @Mutable
    private NoiseRouter router;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void perfectterrain$wrapOverworldRouter(
            NoiseGeneratorSettings settings,
            HolderGetter<NormalNoise.NoiseParameters> noiseParameters,
            long levelSeed,
            CallbackInfo ci) {
        if (!TerrainWorldState.isActive()) {
            return;
        }
        if (!settings.defaultBlock().is(Blocks.STONE)) {
            return;
        }
        TerrainConfig cfg = TerrainWorldState.getActiveConfig();
        NoiseRouter old = this.router;
        PerfectTerrainPreliminaryDensityFunction prelim = new PerfectTerrainPreliminaryDensityFunction(
                old.initialDensityWithoutJaggedness(), levelSeed, cfg);
        PerfectTerrainDensityFunction sculpted = new PerfectTerrainDensityFunction(
                old.finalDensity(), levelSeed, cfg);

        this.router = new NoiseRouter(
                old.barrierNoise(),
                old.fluidLevelFloodednessNoise(),
                old.fluidLevelSpreadNoise(),
                old.lavaNoise(),
                old.temperature(),
                old.vegetation(),
                old.continents(),
                old.erosion(),
                old.depth(),
                old.ridges(),
                prelim,
                sculpted,
                old.veinToggle(),
                old.veinRidged(),
                old.veinGap()
        );
    }
}
