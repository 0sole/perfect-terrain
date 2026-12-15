package com.perfectterrain.client;

import com.mojang.blaze3d.shaders.FogShape;
import com.perfectterrain.PerfectTerrainMod;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client-only entrypoint (loaded strictly on Dist.CLIENT so Dedicated Servers never touch client classes).
 * Provides lightweight spherical horizon fog that automatically yields to Distant Horizons if installed.
 */
@Mod(value = PerfectTerrainMod.MOD_ID, dist = Dist.CLIENT)
public final class PerfectTerrainClient {

    private static Boolean distantHorizonsLoaded = null;

    public PerfectTerrainClient(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(PerfectTerrainClient::onRenderFog);
    }

    private static void onRenderFog(ViewportEvent.RenderFog event) {
        if (distantHorizonsLoaded == null) {
            distantHorizonsLoaded = ModList.get().isLoaded("distanthorizons");
        }
        if (distantHorizonsLoaded) return;

        // Only smooth clear-air terrain horizon fog (never alter water, lava, or blindness fog)
        if (event.getMode() != FogRenderer.FogMode.FOG_TERRAIN || event.getType() != FogType.NONE) {
            return;
        }
        float far = event.getFarPlaneDistance();
        if (far > 48.0f) {
            event.setFogShape(FogShape.SPHERE);
            event.setNearPlaneDistance(far * 0.55f);
            event.setFarPlaneDistance(far * 1.18f);
            event.setCanceled(true);
        }
    }
}
