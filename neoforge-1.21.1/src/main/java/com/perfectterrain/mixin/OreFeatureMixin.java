package com.perfectterrain.mixin;

import com.perfectterrain.core.TerrainConfig;
import com.perfectterrain.core.TerrainSimulator;
import com.perfectterrain.world.TerrainWorldState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(OreFeature.class)
public abstract class OreFeatureMixin {

    @Unique
    private static final ThreadLocal<Boolean> PERFECTTERRAIN_REENTRANT = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void perfectterrain$scaleOreHead(
            FeaturePlaceContext<OreConfiguration> context,
            CallbackInfoReturnable<Boolean> cir) {
        if (PERFECTTERRAIN_REENTRANT.get() || !TerrainWorldState.isActive()) return;
        if (context.level().getLevel().dimension() != Level.OVERWORLD) return;

        TerrainConfig cfg = TerrainWorldState.getActiveConfig();
        double mult = TerrainSimulator.oreChanceMultiplier(cfg);
        if (mult < 0.99) {
            if (context.random().nextDouble() > mult) {
                cir.setReturnValue(false);
            }
        }
    }

    @Inject(method = "place", at = @At("RETURN"))
    private void perfectterrain$scaleOreReturn(
            FeaturePlaceContext<OreConfiguration> context,
            CallbackInfoReturnable<Boolean> cir) {
        if (PERFECTTERRAIN_REENTRANT.get() || !TerrainWorldState.isActive()) return;
        if (!Boolean.TRUE.equals(cir.getReturnValue())) return;
        if (context.level().getLevel().dimension() != Level.OVERWORLD) return;

        TerrainConfig cfg = TerrainWorldState.getActiveConfig();
        double mult = TerrainSimulator.oreChanceMultiplier(cfg);
        if (mult <= 1.01) return;

        double extra = mult - 1.0;
        RandomSource random = context.random();
        int guaranteed = (int) Math.floor(extra);
        double remainder = extra - guaranteed;
        int attempts = guaranteed + (random.nextDouble() < remainder ? 1 : 0);
        if (attempts <= 0) return;

        BlockPos origin = context.origin();
        int chunkMinX = origin.getX() & ~15;
        int chunkMinZ = origin.getZ() & ~15;

        PERFECTTERRAIN_REENTRANT.set(Boolean.TRUE);
        try {
            OreFeature self = (OreFeature) (Object) this;
            for (int i = 0; i < attempts; i++) {
                int nx = Math.max(chunkMinX + 1, Math.min(chunkMinX + 14, origin.getX() + random.nextInt(9) - 4));
                int ny = Math.max(-58, Math.min(180, origin.getY() + random.nextInt(7) - 3));
                int nz = Math.max(chunkMinZ + 1, Math.min(chunkMinZ + 14, origin.getZ() + random.nextInt(9) - 4));
                FeaturePlaceContext<OreConfiguration> extraCtx = new FeaturePlaceContext<>(
                        context.topFeature(),
                        context.level(),
                        context.chunkGenerator(),
                        random,
                        new BlockPos(nx, ny, nz),
                        context.config()
                );
                self.place(extraCtx);
            }
        } finally {
            PERFECTTERRAIN_REENTRANT.set(Boolean.FALSE);
        }
    }
}
