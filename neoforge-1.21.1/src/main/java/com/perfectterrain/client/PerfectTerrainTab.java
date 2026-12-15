package com.perfectterrain.client;

import com.perfectterrain.core.TerrainConfig;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/**
 * Custom tab placed directly to the right of the "World" tab inside CreateWorldScreen.
 */
public final class PerfectTerrainTab implements Tab {

    private final PerfectTerrainStudioWidget studio;

    public PerfectTerrainTab(CreateWorldScreen screen, TerrainConfig config) {
        this.studio = new PerfectTerrainStudioWidget(screen, config);
    }

    @Override
    public Component getTabTitle() {
        return Component.translatable("perfectterrain.tab.title");
    }

    @Override
    public void visitChildren(Consumer<AbstractWidget> consumer) {
        consumer.accept(this.studio);
    }

    @Override
    public void doLayout(ScreenRectangle rectangle) {
        this.studio.setBounds(rectangle.left(), rectangle.top(), rectangle.width(), rectangle.height());
    }

    public void cleanup() {
        this.studio.cleanup();
    }
}
