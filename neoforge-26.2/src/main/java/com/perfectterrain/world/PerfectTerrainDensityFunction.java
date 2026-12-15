package com.perfectterrain.world;

import com.mojang.serialization.MapCodec;
import com.perfectterrain.core.TerrainConfig;
import com.perfectterrain.core.TerrainSimulator;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

public final class PerfectTerrainDensityFunction implements DensityFunction.SimpleFunction {

    private final DensityFunction delegate;
    private final long seed;
    private final TerrainConfig config;

    private static final class ColumnCache {
        int lastX = Integer.MIN_VALUE;
        int lastZ = Integer.MIN_VALUE;
        TerrainSimulator.ColumnSample sample;
    }

    private final ThreadLocal<ColumnCache> cache = ThreadLocal.withInitial(ColumnCache::new);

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
        int x = ctx.blockX();
        int y = ctx.blockY();
        int z = ctx.blockZ();

        ColumnCache c = cache.get();
        TerrainSimulator.ColumnSample col;
        if (c.sample != null && c.lastX == x && c.lastZ == z) {
            col = c.sample;
        } else {
            col = TerrainSimulator.sampleColumn(seed, config, x, z);
            c.lastX = x;
            c.lastZ = z;
            c.sample = col;
        }

        double targetSurfaceDensity = (col.surfaceY() - y) / 28.0;
        double vanilla = delegate.compute(ctx);
        double detailWeight = (col.isOcean() || col.isRiver())
                ? 0.06
                : (0.18 * (1.0 - config.plainsRatio * 0.72));

        double clampedVanilla = Math.max(-1.0, Math.min(1.0, vanilla));
        double density = targetSurfaceDensity + clampedVanilla * detailWeight;

        if (y < col.surfaceY() - 3 && y > -58) {
            if (TerrainSimulator.isCave(seed, config, x, y, z, col.surfaceY())) {
                density = Math.min(density, -0.45);
            }
        }
        return density;
    }

    @Override
    public double minValue() {
        return -2.5;
    }

    @Override
    public double maxValue() {
        return 2.5;
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return KeyDispatchDataCodec.of(MapCodec.unit(this));
    }
}
