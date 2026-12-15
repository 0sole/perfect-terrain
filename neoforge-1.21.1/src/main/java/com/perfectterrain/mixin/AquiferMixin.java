package com.perfectterrain.mixin;

import com.perfectterrain.core.TerrainConfig;
import com.perfectterrain.core.TerrainSimulator;
import com.perfectterrain.world.OverworldFluidPicker;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Aquifer.NoiseBasedAquifer.class)
public abstract class AquiferMixin {

    @Shadow
    @Final
    private Aquifer.FluidPicker globalFluidPicker;

    @Shadow
    protected boolean shouldScheduleFluidUpdate;

    /**
     * Replaces Vanilla's noisy 3D Voronoi aquifer cells in Perfect Terrain Overworlds with exact,
     * leak-free surface & cavern fluid placement:
     * - Oceans, bays, coves, estuaries, and rivers (surfaceY < seaLevel) are 100% continuously filled
     *   up to seaLevel with ZERO drained basins and ZERO coastal barrier dam walls.
     * - Underground caves & mega-caverns (including extreme Absurd Mode caves) stay clean and dry
     *   with ZERO floating mid-air water curtains pouring down from ceilings, while preserving
     *   deep lava lakes below Y = -54 and natural vanilla 1-block spring features!
     */
    @Inject(method = "computeSubstance", at = @At("HEAD"), cancellable = true)
    private void perfectterrain$cleanSurfaceAndCavernFluids(
            DensityFunction.FunctionContext ctx,
            double substance,
            CallbackInfoReturnable<BlockState> cir) {
        if (substance > 0.0) {
            return;
        }
        if (!(this.globalFluidPicker instanceof OverworldFluidPicker picker)) {
            return;
        }
        TerrainConfig cfg = picker.config();
        if (!cfg.enabled) {
            return;
        }

        int x = ctx.blockX();
        int y = ctx.blockY();
        int z = ctx.blockZ();
        int sea = cfg.seaLevel;

        this.shouldScheduleFluidUpdate = false;

        // 1. Deep subterranean lava lakes below Y = -54 (exact vanilla depth)
        if (y < Math.min(-54, sea)) {
            cir.setReturnValue(Blocks.LAVA.defaultBlockState());
            return;
        }

        // 2. Open-sky surface water ONLY in ocean/bay/estuary/river columns (surfaceY < seaLevel)
        //    and ONLY above the sculpted seabed (y >= surf - 2)!
        if (!cfg.caveWorldMode && y < sea) {
            int surf = TerrainSimulator.sampleSurfaceYCached(picker.seed(), cfg, x, z);
            if (surf < sea && y >= surf - 2) {
                cir.setReturnValue(this.globalFluidPicker.computeFluid(x, y, z).at(y));
                return;
            }
        }

        // 3. Open sky above seaLevel + all underground caves & mega-caverns -> clean dry AIR!
        cir.setReturnValue(Blocks.AIR.defaultBlockState());
    }
}
