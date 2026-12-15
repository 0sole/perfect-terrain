package com.perfectterrain.mixin;

import com.perfectterrain.client.PerfectTerrainTab;
import com.perfectterrain.core.TerrainConfig;
import com.perfectterrain.world.TerrainWorldState;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Mixin(CreateWorldScreen.class)
public abstract class CreateWorldScreenMixin {

    @Unique
    private TerrainConfig perfectterrain$config;

    @Unique
    private PerfectTerrainTab perfectterrain$tab;

    @ModifyArg(
            method = "init",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/components/tabs/TabNavigationBar$Builder;addTabs([Lnet/minecraft/client/gui/components/tabs/Tab;)Lnet/minecraft/client/gui/components/tabs/TabNavigationBar$Builder;"
            ),
            index = 0
    )
    private Tab[] perfectterrain$insertTerrainTab(Tab[] originalTabs) {
        if (this.perfectterrain$config == null) {
            this.perfectterrain$config = TerrainConfig.createDefault();
        }
        if (this.perfectterrain$tab != null) {
            this.perfectterrain$tab.cleanup();
        }
        CreateWorldScreen self = (CreateWorldScreen) (Object) this;
        this.perfectterrain$tab = new PerfectTerrainTab(self, this.perfectterrain$config);

        List<Tab> list = new ArrayList<>(Arrays.asList(originalTabs));
        // Vanilla order: [Game (0), World (1), More (2)] -> insert right after World (index 2)!
        int insertIndex = Math.min(2, list.size());
        list.add(insertIndex, this.perfectterrain$tab);
        return list.toArray(new Tab[0]);
    }

    @Inject(method = "onCreate", at = @At("HEAD"))
    private void perfectterrain$commitConfigOnCreate(CallbackInfo ci) {
        if (this.perfectterrain$config != null) {
            TerrainWorldState.setPendingCreateConfig(this.perfectterrain$config);
        }
    }

    @Inject(method = "onCreate", at = @At("RETURN"))
    private void perfectterrain$cleanupAfterCreate(CallbackInfo ci) {
        if (this.perfectterrain$tab != null) {
            this.perfectterrain$tab.cleanup();
            this.perfectterrain$tab = null;
        }
    }

    @Inject(method = "popScreen", at = @At("HEAD"))
    private void perfectterrain$cleanupOnCancel(CallbackInfo ci) {
        TerrainWorldState.clearPendingCreateConfig();
        if (this.perfectterrain$tab != null) {
            this.perfectterrain$tab.cleanup();
            this.perfectterrain$tab = null;
        }
    }

    @Inject(method = "onClose", at = @At("HEAD"))
    private void perfectterrain$cleanupOnClose(CallbackInfo ci) {
        if (this.perfectterrain$tab != null) {
            this.perfectterrain$tab.cleanup();
            this.perfectterrain$tab = null;
        }
    }
}
