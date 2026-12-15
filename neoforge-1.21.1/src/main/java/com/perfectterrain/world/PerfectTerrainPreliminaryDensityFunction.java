package com.perfectterrain.world;

import com.mojang.serialization.MapCodec;
import com.perfectterrain.core.TerrainConfig;
import com.perfectterrain.core.TerrainSimulator;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * Exact surface-only preliminary DensityFunction wired into NoiseRouter.initialDensityWithoutJaggedness.
 * Keeps Minecraft's NoiseBasedAquifer (river/ocean water filling) and SurfaceSystem (grass/dirt/sand/snow)
 * 100% synchronized with Perfect Terrain's sculpted surface — eliminating dry rivers, water walls, and bare stone flats!
 */
public final class PerfectTerrainPreliminaryDensityFunction implements DensityFunction.SimpleFunction {

    private final DensityFunction delegate;
    private final long seed;
    private final TerrainConfig config;

    public PerfectTerrainPreliminaryDensityFunction(DensityFunction delegate, long seed, TerrainConfig config) {
        this.delegate = delegate;
        this.seed = seed;
        this.config = config;
    }

    @Override
    public double compute(FunctionContext ctx) {
        if (!config.enabled) {
            return delegate.compute(ctx);
        }
        return TerrainSimulator.computePreliminaryDensityFast(
                seed, config, ctx.blockX(), ctx.blockY(), ctx.blockZ());
    }

    @Override
    public double minValue() {
        return -1.5;
    }

    @Override
    public double maxValue() {
        return 1.5;
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return KeyDispatchDataCodec.of(MapCodec.unit(this));
    }
}
