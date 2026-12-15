package com.perfectterrain.mixin;

import com.perfectterrain.world.TerrainWorldState;
import net.minecraft.core.Holder;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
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
            int seaLevel = TerrainWorldState.getActiveConfig().seaLevel;
            Aquifer.FluidStatus lava = new Aquifer.FluidStatus(-54, Blocks.LAVA.defaultBlockState());
            Aquifer.FluidStatus water = new Aquifer.FluidStatus(seaLevel, settings.defaultFluid());
            cir.setReturnValue((x, y, z) -> y < Math.min(-54, seaLevel) ? lava : water);
        }
    }
}
