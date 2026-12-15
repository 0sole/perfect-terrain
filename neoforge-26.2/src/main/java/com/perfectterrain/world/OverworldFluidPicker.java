package com.perfectterrain.world;

import com.perfectterrain.core.TerrainConfig;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;

public final class OverworldFluidPicker implements Aquifer.FluidPicker {

    private final long seed;
    private final TerrainConfig config;
    private final int seaLevel;
    private final Aquifer.FluidStatus lava;
    private final Aquifer.FluidStatus water;

    public OverworldFluidPicker(long seed, TerrainConfig config, BlockState defaultFluid) {
        this.seed = seed;
        this.config = config;
        this.seaLevel = config.seaLevel;
        this.lava = new Aquifer.FluidStatus(-54, Blocks.LAVA.defaultBlockState());
        this.water = new Aquifer.FluidStatus(this.seaLevel, defaultFluid);
    }

    @Override
    public Aquifer.FluidStatus computeFluid(int x, int y, int z) {
        return y < Math.min(-54, this.seaLevel) ? this.lava : this.water;
    }

    public long seed() { return seed; }
    public TerrainConfig config() { return config; }
}
