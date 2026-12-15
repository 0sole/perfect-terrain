package com.perfectterrain.world;

import com.mojang.serialization.MapCodec;
import com.perfectterrain.core.TerrainConfig;
import com.perfectterrain.core.TerrainSimulator;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * High-speed runtime DensityFunction wrapper.
 * Uses TerrainSimulator.computeWorldDensityFast (skips vanilla's slow 3D noise graph completely!).
 */
public final class PerfectTerrainDensityFunction implements DensityFunction.SimpleFunction {

    private final DensityFunction delegate;
    private final long seed;
    private final TerrainConfig config;

    public PerfectTerrainDensityFunction(DensityFunction delegate, long seed, TerrainConfig config) {
        this.delegate = delegate;
        this.seed = seed;
        this.config = config;
    }

    @Override
    public double compute(FunctionContext ctx) {
        if (!config.enabled) {
            return delegate.compute(ctx);
        }
        return TerrainSimulator.computeWorldDensityFast(
                seed, config, ctx.blockX(), ctx.blockY(), ctx.blockZ());
    }

    @Override
    public double minValue() {
        return -3.0;
    }

    @Override
    public double maxValue() {
        return 3.0;
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return KeyDispatchDataCodec.of(MapCodec.unit(this));
    }
}
