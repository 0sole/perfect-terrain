package com.perfectterrain.client;

import com.perfectterrain.core.TerrainConfig;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;

public final class PerfectTerrainTab extends GridLayoutTab {

    private final PerfectTerrainStudioWidget studio;

    public PerfectTerrainTab(CreateWorldScreen screen, TerrainConfig config) {
        super(Component.translatable("perfectterrain.tab.title"));
        this.studio = new PerfectTerrainStudioWidget(screen, config);
        this.layout.addChild(this.studio, 0, 0);
    }

    @Override
    public void doLayout(ScreenRectangle rectangle) {
        this.studio.setBounds(rectangle.left(), rectangle.top(), rectangle.width(), rectangle.height());
    }

    public void cleanup() {
        this.studio.cleanup();
    }
}
