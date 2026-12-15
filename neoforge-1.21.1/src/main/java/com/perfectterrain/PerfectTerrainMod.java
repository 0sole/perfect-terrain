package com.perfectterrain;

import com.perfectterrain.world.TerrainWorldState;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Common entrypoint (100% Dedicated Server safe — zero client-class imports!).
 * Client-only hooks are registered separately via @Mod(dist = Dist.CLIENT) on PerfectTerrainClient.
 */
@Mod(PerfectTerrainMod.MOD_ID)
public final class PerfectTerrainMod {

    public static final String MOD_ID = "perfectterrain";

    public PerfectTerrainMod(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(this::onServerAboutToStart);
        NeoForge.EVENT_BUS.addListener(this::onServerStopped);
    }

    private void onServerAboutToStart(ServerAboutToStartEvent event) {
        var server = event.getServer();
        long seed = server.getWorldData().worldGenOptions().seed();
        TerrainWorldState.onServerStart(server.getWorldPath(LevelResource.ROOT), seed);
    }

    private void onServerStopped(ServerStoppedEvent event) {
        TerrainWorldState.onServerStop();
    }
}
