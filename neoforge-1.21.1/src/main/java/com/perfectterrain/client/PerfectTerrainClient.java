package com.perfectterrain.client;

import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.level.material.FogType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Lightweight client-side horizon fog enhancement:
 * blends distant chunk borders gently and automatically yields to Distant Horizons if installed.
 */
public final class PerfectTerrainClient {

    private static Boolean distantHorizonsLoaded = null;

    private PerfectTerrainClient() {}

    public static void init(IEventBus modBus) {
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
