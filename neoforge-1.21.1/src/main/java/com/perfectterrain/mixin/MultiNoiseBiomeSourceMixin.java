package com.perfectterrain.mixin;

import com.perfectterrain.core.TerrainConfig;
import com.perfectterrain.core.TerrainSimulator;
import com.perfectterrain.world.TerrainWorldState;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashMap;
import java.util.Map;

@Mixin(value = MultiNoiseBiomeSource.class, priority = 2000)
public abstract class MultiNoiseBiomeSourceMixin extends BiomeSource {

    @Unique
    private volatile Map<String, Holder<Biome>> perfectterrain$biomeMap;

    @Unique
    private volatile Boolean perfectterrain$isOverworld;

    @Unique
    private boolean perfectterrain$checkOverworld() {
        Boolean cached = this.perfectterrain$isOverworld;
        if (cached != null) return cached;
        Map<String, Holder<Biome>> map = new HashMap<>();
        boolean hasPlains = false;
        boolean hasOcean = false;
        for (Holder<Biome> holder : this.possibleBiomes()) {
            holder.unwrapKey().ifPresent(key -> map.put(key.location().toString(), holder));
            if (holder.unwrapKey().isPresent()) {
                String id = holder.unwrapKey().get().location().toString();
                if ("minecraft:plains".equals(id)) hasPlains = true;
                if ("minecraft:ocean".equals(id)) hasOcean = true;
            }
        }
        this.perfectterrain$biomeMap = map;
        boolean overworld = hasPlains || hasOcean;
        this.perfectterrain$isOverworld = overworld;
        return overworld;
    }

    @Unique
    private static boolean perfectterrain$isUndergroundBiome(String id) {
        return "minecraft:deep_dark".equals(id)
                || "minecraft:lush_caves".equals(id)
                || "minecraft:dripstone_caves".equals(id);
    }

    @Inject(
            method = "getNoiseBiome(IIILnet/minecraft/world/level/biome/Climate$Sampler;)Lnet/minecraft/core/Holder;",
            at = @At("RETURN"),
            cancellable = true
    )
    private void perfectterrain$applyBiomes(
            int quartX, int quartY, int quartZ, Climate.Sampler sampler,
            CallbackInfoReturnable<Holder<Biome>> cir) {
        if (!TerrainWorldState.isActive()) return;
        if (!perfectterrain$checkOverworld()) return;

        TerrainConfig cfg = TerrainWorldState.getActiveConfig();
        long seed = TerrainWorldState.getActiveSeed();
        int blockX = quartX * 4;
        int blockY = quartY * 4;
        int blockZ = quartZ * 4;

        TerrainSimulator.ColumnSample col = TerrainSimulator.sampleColumnCached(seed, cfg, blockX, blockZ);
        Map<String, Holder<Biome>> map = this.perfectterrain$biomeMap;
        if (map == null || map.isEmpty()) return;

        Holder<Biome> vanillaResult = cir.getReturnValue();
        String vanillaId = vanillaResult.unwrapKey().map(k -> k.location().toString()).orElse("");

        // Preserve 3D underground cave biomes (Deep Dark / Ancient Cities, Lush Caves, Dripstone Caves)
        // whenever underground and allowed by the player's biome filter!
        if (blockY < col.surfaceY() - 10 && perfectterrain$isUndergroundBiome(vanillaId)) {
            boolean deepDarkValid = !"minecraft:deep_dark".equals(vanillaId)
                    || (blockY < 0 && (col.isMountain() || cfg.caveWorldMode));
            if (deepDarkValid && cfg.isBiomeAllowed(vanillaId)) {
                return;
            }
        }

        // Keep modded LAND biomes ONLY when they match our terrain elevation & climate temperature!
        // Prevents:
        //  - Modded ocean/beach biomes spawning Shipwrecks & Ocean Ruins on mountains
        //  - Warm modded forests (e.g. BoP Lavender/Jacaranda) overwriting snowy Jagged/Frozen Peaks!
        //  - Cold modded biomes overwriting hot deserts/badlands!
        boolean isModdedBiome = !vanillaId.isEmpty() && !vanillaId.startsWith("minecraft:");
        if (isModdedBiome && !col.isOcean() && !col.isRiver() && cfg.isBiomeAllowed(vanillaId)) {
            boolean hasWaterTag = vanillaResult.is(BiomeTags.IS_OCEAN)
                    || vanillaResult.is(BiomeTags.IS_DEEP_OCEAN)
                    || vanillaResult.is(BiomeTags.IS_BEACH)
                    || vanillaResult.is(BiomeTags.IS_RIVER)
                    || vanillaResult.is(BiomeTags.HAS_SHIPWRECK)
                    || vanillaResult.is(BiomeTags.HAS_SHIPWRECK_BEACHED)
                    || vanillaResult.is(BiomeTags.HAS_OCEAN_RUIN_WARM)
                    || vanillaResult.is(BiomeTags.HAS_OCEAN_RUIN_COLD)
                    || vanillaResult.is(BiomeTags.HAS_OCEAN_MONUMENT)
                    || vanillaResult.is(BiomeTags.HAS_BURIED_TREASURE);
            String lower = vanillaId.toLowerCase(java.util.Locale.ROOT);
            boolean waterOrCaveName = lower.contains("ocean") || lower.contains("beach")
                    || lower.contains("shore") || lower.contains("river") || lower.contains("reef")
                    || lower.contains("kelp") || lower.contains("cave") || lower.contains("cavern")
                    || lower.contains("abyss") || lower.contains("deep_dark");
            if (!hasWaterTag && !waterOrCaveName) {
                float modTemp = vanillaResult.value().getBaseTemperature();
                String targetId = col.biomeId();
                boolean wantSnow = col.temp() < -0.25 || targetId.contains("snow") || targetId.contains("frozen")
                        || targetId.contains("ice") || targetId.contains("jagged");
                boolean wantHot = col.temp() > 0.55 || "minecraft:desert".equals(targetId)
                        || "minecraft:badlands".equals(targetId) || "minecraft:savanna".equals(targetId);
                boolean wantMountain = col.isMountain() || col.surfaceY() > col.seaLevel() + 45;

                boolean climateMatches;
                if (wantSnow) {
                    climateMatches = (modTemp <= 0.15f);
                } else if (wantHot) {
                    climateMatches = (modTemp >= 0.85f);
                } else {
                    climateMatches = (modTemp > 0.10f && modTemp < 1.15f);
                }

                boolean elevMatches = !wantMountain
                        || vanillaResult.is(BiomeTags.IS_MOUNTAIN)
                        || (wantSnow && modTemp <= 0.05f);

                if (climateMatches && elevMatches) {
                    return;
                }
            }
        }

        Holder<Biome> desired = map.get(col.biomeId());
        if (desired != null) {
            cir.setReturnValue(desired);
            return;
        }

        if (!vanillaId.isEmpty() && !cfg.isBiomeAllowed(vanillaId)) {
            for (Map.Entry<String, Holder<Biome>> e : map.entrySet()) {
                if (cfg.isBiomeAllowed(e.getKey()) && !perfectterrain$isUndergroundBiome(e.getKey())) {
                    cir.setReturnValue(e.getValue());
                    return;
                }
            }
        }
    }
}
