package com.perfectterrain.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.perfectterrain.PerfectTerrainMod;
import com.perfectterrain.core.BiomePalette;
import com.perfectterrain.core.PreviewRenderer;
import com.perfectterrain.core.TerrainConfig;
import com.perfectterrain.core.TerrainSimulator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.WorldOptions;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Function;

/**
 * Vanilla-styled interactive terrain studio for Minecraft 26.2 NeoForge.
 */
public final class PerfectTerrainStudioWidget extends AbstractWidget {

    private static final int PREVIEW_W = 224;
    private static final int PREVIEW_H = 148;
    private static final Identifier PREVIEW_TEX_ID =
            Identifier.fromNamespaceAndPath(PerfectTerrainMod.MOD_ID, "dynamic_terrain_preview");

    private enum LeftMode { SETTINGS, BIOMES }

    private final CreateWorldScreen parentScreen;
    private final TerrainConfig config;

    private LeftMode leftMode = LeftMode.SETTINGS;
    private PreviewRenderer.ViewMode viewMode = PreviewRenderer.ViewMode.TOP_DOWN;

    private double centerX = 0.0;
    private double centerZ = 0.0;
    private double blocksPerPixel = 10.0;
    private boolean draggingPreview = false;
    private double lastDragMouseX;
    private double lastDragMouseY;

    private double leftScroll = 0.0;
    private double leftMaxScroll = 0.0;
    private boolean draggingScrollbar = false;

    private int leftX, leftY, leftW, leftH;
    private int leftListTop, leftListBottom;
    private int rightX, rightY, rightW, rightH;
    private int canvasX, canvasY, canvasW, canvasH;

    private final List<AbstractWidget> fixedWidgets = new ArrayList<>();
    private final List<AbstractWidget> scrollableWidgets = new ArrayList<>();
    private final List<String> allBiomeIds = new ArrayList<>();
    private AbstractWidget focusedChild = null;

    private String statusText = "";
    private long statusExpireMs = 0L;

    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "PerfectTerrain-Preview");
        t.setDaemon(true);
        return t;
    });
    private final AtomicInteger renderSeq = new AtomicInteger(0);
    private volatile PreviewRenderer.RenderResult pendingResult = null;
    private PreviewRenderer.RenderStats lastStats = new PreviewRenderer.RenderStats(35, 15, 140, 72, 0, 63);
    private int lastConfigHash = 0;
    private long lastRenderedSeed = Long.MIN_VALUE;
    private PreviewRenderer.ViewMode lastViewMode = null;
    private double lastCenterX = Double.NaN;
    private double lastCenterZ = Double.NaN;
    private double lastBpp = Double.NaN;

    private DynamicTexture previewTexture;
    private boolean textureRegistered = false;

    public PerfectTerrainStudioWidget(CreateWorldScreen parentScreen, TerrainConfig config) {
        super(0, 0, 100, 100, Component.translatable("perfectterrain.tab.title"));
        this.parentScreen = parentScreen;
        this.config = config;
        collectAvailableBiomes();
    }

    private void collectAvailableBiomes() {
        Set<String> ids = new LinkedHashSet<>();
        for (BiomePalette.BiomeInfo info : BiomePalette.getAllBuiltIn()) {
            ids.add(info.id());
        }
        try {
            var registry = parentScreen.getUiState().getSettings().worldgenLoadContext()
                    .lookupOrThrow(Registries.BIOME);
            registry.registryKeySet().forEach(key -> {
                String id = key.identifier().toString();
                if (!id.contains("nether") && !id.contains("soul_sand") && !id.contains("basalt")
                        && !id.contains("crimson") && !id.contains("warped") && !id.contains("end")
                        && !id.contains("the_void")) {
                    ids.add(id);
                }
            });
        } catch (Exception ignored) {
        }
        allBiomeIds.clear();
        allBiomeIds.addAll(ids);
    }

    public void setBounds(int x, int y, int width, int height) {
        this.setX(x);
        this.setY(y);
        this.width = Math.max(200, width);
        this.height = Math.max(120, height);

        int pad = 10;
        int gap = 10;
        int usableW = this.width - pad * 2;
        int usableH = this.height - pad * 2;

        this.leftW = Math.max(155, Math.min(240, (int) (usableW * 0.40)));
        this.leftX = this.getX() + pad;
        this.leftY = this.getY() + pad;
        this.leftH = usableH;

        this.rightX = this.leftX + this.leftW + gap;
        this.rightY = this.leftY;
        this.rightW = Math.max(180, usableW - this.leftW - gap);
        this.rightH = usableH;

        this.leftListTop = this.leftY + 26;
        this.leftListBottom = this.leftY + this.leftH - 4;

        this.canvasX = this.rightX + 4;
        this.canvasY = this.rightY + 24;
        this.canvasW = Math.max(80, this.rightW - 8);
        this.canvasH = Math.max(60, this.rightH - 46);

        rebuildWidgets();
        scheduleRender(true);
    }

    private void rebuildWidgets() {
        fixedWidgets.clear();
        scrollableWidgets.clear();

        int leftTabW = (leftW - 10) / 2;
        Button settingsTabBtn = Button.builder(
                        Component.translatable("perfectterrain.panel.settings"),
                        b -> {
                            leftMode = LeftMode.SETTINGS;
                            leftScroll = 0;
                            rebuildWidgets();
                        })
                .bounds(leftX + 4, leftY + 3, leftTabW, 19)
                .build();
        settingsTabBtn.active = (leftMode != LeftMode.SETTINGS);
        fixedWidgets.add(settingsTabBtn);

        Button biomesTabBtn = Button.builder(
                        Component.translatable("perfectterrain.panel.biomes"),
                        b -> {
                            leftMode = LeftMode.BIOMES;
                            leftScroll = 0;
                            rebuildWidgets();
                        })
                .bounds(leftX + 6 + leftTabW, leftY + 3, leftW - 10 - leftTabW, 19)
                .build();
        biomesTabBtn.active = (leftMode != LeftMode.BIOMES);
        fixedWidgets.add(biomesTabBtn);

        int tabGap = 2;
        int subTabW = (rightW - tabGap * 2) / 3;
        Button topDownBtn = Button.builder(
                        Component.translatable("perfectterrain.view.top_down"),
                        b -> {
                            viewMode = PreviewRenderer.ViewMode.TOP_DOWN;
                            rebuildWidgets();
                            scheduleRender(true);
                        })
                .bounds(rightX, rightY, subTabW, 20)
                .build();
        topDownBtn.active = (viewMode != PreviewRenderer.ViewMode.TOP_DOWN);
        fixedWidgets.add(topDownBtn);

        Button sideViewBtn = Button.builder(
                        Component.translatable("perfectterrain.view.side"),
                        b -> {
                            viewMode = PreviewRenderer.ViewMode.SIDE_VIEW;
                            rebuildWidgets();
                            scheduleRender(true);
                        })
                .bounds(rightX + subTabW + tabGap, rightY, subTabW, 20)
                .build();
        sideViewBtn.active = (viewMode != PreviewRenderer.ViewMode.SIDE_VIEW);
        fixedWidgets.add(sideViewBtn);

        Button oresViewBtn = Button.builder(
                        Component.translatable("perfectterrain.view.ores"),
                        b -> {
                            viewMode = PreviewRenderer.ViewMode.UNDERGROUND_ORES;
                            rebuildWidgets();
                            scheduleRender(true);
                        })
                .bounds(rightX + (subTabW + tabGap) * 2, rightY, rightW - (subTabW + tabGap) * 2, 20)
                .build();
        oresViewBtn.active = (viewMode != PreviewRenderer.ViewMode.UNDERGROUND_ORES);
        fixedWidgets.add(oresViewBtn);

        int ctrlY = canvasY + 4;
        int randW = 62;
        int zoomW = 18;
        fixedWidgets.add(Button.builder(Component.translatable("perfectterrain.button.random_view"), b -> {
            centerX = (Math.random() - 0.5) * 8000.0;
            centerZ = (Math.random() - 0.5) * 8000.0;
            scheduleRender(true);
        }).bounds(canvasX + canvasW - randW - zoomW * 2 - 8, ctrlY, randW, 16).build());

        fixedWidgets.add(Button.builder(Component.translatable("perfectterrain.button.zoom_in"), b -> {
            blocksPerPixel = Math.max(2.0, blocksPerPixel * 0.72);
            scheduleRender(true);
        }).bounds(canvasX + canvasW - zoomW * 2 - 6, ctrlY, zoomW, 16).build());

        fixedWidgets.add(Button.builder(Component.translatable("perfectterrain.button.zoom_out"), b -> {
            blocksPerPixel = Math.min(40.0, blocksPerPixel * 1.38);
            scheduleRender(true);
        }).bounds(canvasX + canvasW - zoomW - 4, ctrlY, zoomW, 16).build());

        int itemX = leftX + 6;
        int itemW = leftW - 18;
        int curY = leftListTop + 4;
        int rowH = 20;
        int rowGap = 4;

        if (leftMode == LeftMode.SETTINGS) {
            scrollableWidgets.add(Button.builder(
                    Component.translatable(config.enabled
                            ? "perfectterrain.toggle.enabled"
                            : "perfectterrain.toggle.disabled"),
                    b -> {
                        config.enabled = !config.enabled;
                        rebuildWidgets();
                        scheduleRender(true);
                    }).bounds(itemX, curY, itemW, rowH).build());
            curY += rowH + rowGap;

            scrollableWidgets.add(Button.builder(
                    Component.translatable("perfectterrain.preset.label")
                            .append(": ")
                            .append(Component.translatable("perfectterrain.preset." + config.preset.id)),
                    b -> {
                        TerrainConfig.Preset[] presets = TerrainConfig.Preset.values();
                        int next = (config.preset.ordinal() + 1) % presets.length;
                        if (presets[next] == TerrainConfig.Preset.CUSTOM) {
                            next = (next + 1) % presets.length;
                        }
                        config.applyPreset(presets[next]);
                        rebuildWidgets();
                        scheduleRender(true);
                    }).bounds(itemX, curY, itemW, rowH).build());
            curY += rowH + rowGap + 2;

            curY = addPercentSlider(itemX, curY, itemW, "perfectterrain.slider.ocean_ratio",
                    () -> config.oceanRatio, v -> config.oceanRatio = v);
            curY = addPercentSlider(itemX, curY, itemW, "perfectterrain.slider.island_frequency",
                    () -> config.islandFrequency, v -> config.islandFrequency = v);
            curY = addPercentSlider(itemX, curY, itemW, "perfectterrain.slider.island_size",
                    () -> config.islandSize, v -> config.islandSize = v);
            curY = addPercentSlider(itemX, curY, itemW, "perfectterrain.slider.plains_ratio",
                    () -> config.plainsRatio, v -> config.plainsRatio = v);
            curY = addPercentSlider(itemX, curY, itemW, "perfectterrain.slider.mountain_height",
                    () -> config.mountainHeight, v -> config.mountainHeight = v);
            curY = addPercentSlider(itemX, curY, itemW, "perfectterrain.slider.mountain_width",
                    () -> config.mountainWidth, v -> config.mountainWidth = v);
            curY = addPercentSlider(itemX, curY, itemW, "perfectterrain.slider.river_size",
                    () -> config.riverSize, v -> config.riverSize = v);

            scrollableWidgets.add(new TerrainSlider(
                    itemX, curY, itemW, rowH,
                    (config.seaLevel - 32.0) / 64.0,
                    v -> Component.translatable("perfectterrain.slider.sea_level")
                            .append(": Y=" + (32 + (int) Math.round(v * 64.0))),
                    v -> {
                        config.seaLevel = 32 + (int) Math.round(v * 64.0);
                        config.markCustom();
                        scheduleRender(false);
                    }
            ));
            curY += rowH + rowGap;

            curY = addPercentSlider(itemX, curY, itemW, "perfectterrain.slider.cave_density",
                    () -> config.caveDensity, v -> config.caveDensity = v);
            curY = addPercentSlider(itemX, curY, itemW, "perfectterrain.slider.ore_richness",
                    () -> config.oreRichness, v -> config.oreRichness = v);

            curY += 3;
            int thirdW = (itemW - 6) / 3;
            scrollableWidgets.add(Button.builder(Component.translatable("perfectterrain.button.copy_code"), b -> {
                Minecraft.getInstance().keyboardHandler.setClipboard(config.toShareCode());
                showStatus(Component.translatable("perfectterrain.status.copied").getString());
            }).bounds(itemX, curY, thirdW, rowH).build());

            scrollableWidgets.add(Button.builder(Component.translatable("perfectterrain.button.paste_code"), b -> {
                String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
                TerrainConfig parsed = TerrainConfig.fromShareCode(clip);
                if (parsed != null) {
                    applyConfigIntoCurrent(parsed);
                    showStatus(Component.translatable("perfectterrain.status.pasted").getString());
                    rebuildWidgets();
                    scheduleRender(true);
                } else {
                    showStatus(Component.translatable("perfectterrain.status.invalid_code").getString());
                }
            }).bounds(itemX + thirdW + 3, curY, thirdW, rowH).build());

            scrollableWidgets.add(Button.builder(Component.translatable("perfectterrain.button.reset"), b -> {
                config.excludedBiomes.clear();
                config.applyPreset(TerrainConfig.Preset.BALANCED);
                centerX = 0;
                centerZ = 0;
                blocksPerPixel = 10.0;
                rebuildWidgets();
                scheduleRender(true);
            }).bounds(itemX + (thirdW + 3) * 2, curY, itemW - (thirdW + 3) * 2, rowH).build());
            curY += rowH + rowGap;

        } else {
            int halfW = (itemW - 4) / 2;
            scrollableWidgets.add(Button.builder(Component.translatable("perfectterrain.button.biomes_all_on"), b -> {
                config.excludedBiomes.clear();
                rebuildWidgets();
                scheduleRender(true);
            }).bounds(itemX, curY, halfW, rowH).build());

            scrollableWidgets.add(Button.builder(Component.translatable("perfectterrain.button.biomes_all_off"), b -> {
                config.excludedBiomes.clear();
                for (String id : allBiomeIds) {
                    if (!"minecraft:plains".equals(id) && !"minecraft:ocean".equals(id)) {
                        config.excludedBiomes.add(id);
                    }
                }
                rebuildWidgets();
                scheduleRender(true);
            }).bounds(itemX + halfW + 4, curY, itemW - halfW - 4, rowH).build());
            curY += rowH + rowGap + 12;

            for (String biomeId : allBiomeIds) {
                BiomePalette.BiomeInfo info = BiomePalette.get(biomeId);
                boolean allowed = config.isBiomeAllowed(biomeId);
                scrollableWidgets.add(new BiomeToggleButton(
                        itemX, curY, itemW, 18, info.defaultName(), info.mapRgb(), allowed,
                        () -> {
                            boolean nowAllowed = !config.isBiomeAllowed(biomeId);
                            if (!nowAllowed && (allBiomeIds.size() - config.excludedBiomes.size()) <= 1) {
                                return;
                            }
                            config.setBiomeAllowed(biomeId, nowAllowed);
                            rebuildWidgets();
                            scheduleRender(true);
                        }
                ));
                curY += 20;
            }
        }

        int contentHeight = curY - leftListTop + 6;
        int viewHeight = Math.max(1, leftListBottom - leftListTop);
        this.leftMaxScroll = Math.max(0.0, contentHeight - viewHeight);
        this.leftScroll = Math.max(0.0, Math.min(this.leftScroll, this.leftMaxScroll));
    }

    private int addPercentSlider(int x, int y, int w, String langKey, DoubleSupplier getter, DoubleConsumer setter) {
        scrollableWidgets.add(new TerrainSlider(
                x, y, w, 20, getter.getAsDouble(),
                v -> Component.translatable(langKey).append(": " + (int) Math.round(v * 100.0) + "%"),
                v -> {
                    setter.accept(v);
                    config.markCustom();
                    scheduleRender(false);
                }
        ));
        return y + 24;
    }

    private void applyConfigIntoCurrent(TerrainConfig src) {
        config.enabled = src.enabled;
        config.preset = src.preset;
        config.oceanRatio = src.oceanRatio;
        config.islandFrequency = src.islandFrequency;
        config.islandSize = src.islandSize;
        config.plainsRatio = src.plainsRatio;
        config.mountainHeight = src.mountainHeight;
        config.mountainWidth = src.mountainWidth;
        config.riverSize = src.riverSize;
        config.seaLevel = src.seaLevel;
        config.caveDensity = src.caveDensity;
        config.oreRichness = src.oreRichness;
        config.excludedBiomes.clear();
        config.excludedBiomes.addAll(src.excludedBiomes);
    }

    private void showStatus(String msg) {
        this.statusText = msg;
        this.statusExpireMs = System.currentTimeMillis() + 2600L;
    }

    private long getCurrentWorldSeed() {
        try {
            String rawSeed = parentScreen.getUiState().getSeed();
            if (rawSeed != null && !rawSeed.isBlank()) {
                return WorldOptions.parseSeed(rawSeed).orElse(0L);
            }
            return parentScreen.getUiState().getSettings().options().seed();
        } catch (Exception e) {
            return 123456789L;
        }
    }

    private void scheduleRender(boolean force) {
        long seed = getCurrentWorldSeed();
        int cfgHash = config.contentHash();
        if (!force && cfgHash == lastConfigHash && seed == lastRenderedSeed
                && viewMode == lastViewMode && centerX == lastCenterX
                && centerZ == lastCenterZ && blocksPerPixel == lastBpp) {
            return;
        }
        lastConfigHash = cfgHash;
        lastRenderedSeed = seed;
        lastViewMode = viewMode;
        lastCenterX = centerX;
        lastCenterZ = centerZ;
        lastBpp = blocksPerPixel;

        final int seq = renderSeq.incrementAndGet();
        final TerrainConfig snapshot = config.copy();
        final PreviewRenderer.ViewMode modeSnap = viewMode;
        final double cx = centerX;
        final double cz = centerZ;
        final double bpp = blocksPerPixel;

        worker.execute(() -> {
            if (seq != renderSeq.get()) return;
            PreviewRenderer.RenderResult res = PreviewRenderer.render(
                    modeSnap, seed, snapshot, PREVIEW_W, PREVIEW_H, cx, cz, bpp);
            if (seq == renderSeq.get()) {
                pendingResult = res;
            }
        });
    }

    private void uploadPendingTextureIfReady() {
        PreviewRenderer.RenderResult res = pendingResult;
        if (res == null) return;
        pendingResult = null;
        lastStats = res.stats();

        if (previewTexture == null) {
            previewTexture = new DynamicTexture("perfectterrain_preview", res.width(), res.height(), false);
            Minecraft.getInstance().getTextureManager().register(PREVIEW_TEX_ID, previewTexture);
            textureRegistered = true;
        }
        NativeImage img = previewTexture.getPixels();
        if (img != null) {
            int[] px = res.abgrPixels();
            int w = res.width();
            int h = res.height();
            for (int y = 0; y < h; y++) {
                int row = y * w;
                for (int x = 0; x < w; x++) {
                    img.setPixelABGR(x, y, px[row + x]);
                }
            }
            previewTexture.upload();
        }
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        long seed = getCurrentWorldSeed();
        if (seed != lastRenderedSeed) {
            scheduleRender(true);
        }
        uploadPendingTextureIfReady();

        Font font = Minecraft.getInstance().font;

        drawVanillaPanel(g, leftX, leftY, leftW, leftH);
        drawVanillaPanel(g, rightX, rightY + 20, rightW, rightH - 20);

        for (int i = 0; i < Math.min(5, fixedWidgets.size()); i++) {
            fixedWidgets.get(i).extractRenderState(g, mouseX, mouseY, partialTick);
        }

        g.enableScissor(leftX + 2, leftListTop, leftX + leftW - 2, leftListBottom);
        int scrollOffset = (int) Math.round(leftScroll);
        boolean mouseInLeftList = mouseX >= leftX + 2 && mouseX <= leftX + leftW - 2
                && mouseY >= leftListTop && mouseY <= leftListBottom;

        if (leftMode == LeftMode.BIOMES) {
            int activeCount = Math.max(0, allBiomeIds.size() - config.excludedBiomes.size());
            Component countText = Component.translatable("perfectterrain.biomes.count", activeCount, allBiomeIds.size());
            g.text(font, countText, leftX + 8, leftListTop + 28 - scrollOffset, 0xFFB8B8B8, false);
        }

        for (AbstractWidget w : scrollableWidgets) {
            int origY = w.getY();
            w.setY(origY - scrollOffset);
            if (w.getY() + w.getHeight() >= leftListTop && w.getY() <= leftListBottom) {
                w.extractRenderState(g, mouseInLeftList ? mouseX : -1000, mouseInLeftList ? mouseY : -1000, partialTick);
            }
            w.setY(origY);
        }
        g.disableScissor();

        if (leftMaxScroll > 0.5) {
            int barX = leftX + leftW - 8;
            int barTop = leftListTop + 2;
            int barH = Math.max(10, leftListBottom - leftListTop - 4);
            g.fill(barX, barTop, barX + 5, barTop + barH, 0xAA000000);
            int viewH = leftListBottom - leftListTop;
            int thumbH = Math.max(18, (int) (barH * (viewH / (viewH + leftMaxScroll))));
            int thumbY = barTop + (int) ((barH - thumbH) * (leftScroll / leftMaxScroll));
            g.fill(barX, thumbY, barX + 5, thumbY + thumbH, 0xFF888888);
            g.fill(barX, thumbY, barX + 4, thumbY + thumbH - 1, 0xFFC0C0C0);
        }

        g.fill(canvasX - 1, canvasY - 1, canvasX + canvasW + 1, canvasY + canvasH + 1, 0xFF555555);
        g.fill(canvasX, canvasY, canvasX + canvasW, canvasY + canvasH, 0xFF10131A);

        if (textureRegistered && previewTexture != null) {
            g.blit(PREVIEW_TEX_ID, canvasX, canvasY, canvasX + canvasW, canvasY + canvasH, 0.0F, 1.0F, 0.0F, 1.0F);
        }

        for (int i = 5; i < fixedWidgets.size(); i++) {
            fixedWidgets.get(i).extractRenderState(g, mouseX, mouseY, partialTick);
        }

        if (viewMode == PreviewRenderer.ViewMode.SIDE_VIEW) {
            drawYLabel(g, font, "Y=192", -64, 232, 192);
            drawYLabel(g, font, "Y=128", -64, 232, 128);
            drawYLabel(g, font, "Sea " + config.seaLevel, -64, 232, config.seaLevel);
            drawYLabel(g, font, "Y=0", -64, 232, 0);
            drawYLabel(g, font, "Y=-64", -64, 232, -60);
        } else if (viewMode == PreviewRenderer.ViewMode.UNDERGROUND_ORES) {
            drawYLabel(g, font, "Y=96", -64, 128, 96);
            drawYLabel(g, font, "Y=48", -64, 128, 48);
            drawYLabel(g, font, "Y=0", -64, 128, 0);
            drawYLabel(g, font, "Y=-54", -64, 128, -54);
            drawOreLegendOverlay(g, font);
        } else if (isMouseInCanvas(mouseX, mouseY)) {
            drawTopDownHoverOverlay(g, font, mouseX, mouseY, seed);
        }

        if (!config.enabled) {
            String offMsg = Component.translatable("perfectterrain.toggle.disabled").getString();
            int tw = font.width(offMsg) + 12;
            int bx = canvasX + (canvasW - tw) / 2;
            int by = canvasY + (canvasH - 18) / 2;
            g.fill(bx, by, bx + tw, by + 18, 0xCC1A1A1A);
            g.outline(bx, by, tw, 18, 0xFFFF5555);
            g.text(font, offMsg, bx + 6, by + 5, 0xFFFF7777, true);
        }

        int statsY = canvasY + canvasH + 6;
        Component bottomLine;
        int bottomColor = 0xFFD0D0D0;
        if (!statusText.isEmpty() && System.currentTimeMillis() < statusExpireMs) {
            bottomLine = Component.literal(statusText);
            bottomColor = 0xFF7CFC7C;
        } else {
            bottomLine = switch (viewMode) {
                case TOP_DOWN -> Component.translatable("perfectterrain.stats.top",
                        lastStats.oceanPercent(), lastStats.peakY(), lastStats.avgLandY(), lastStats.seaLevel());
                case SIDE_VIEW -> Component.translatable("perfectterrain.stats.side",
                        (int) Math.round(centerZ), lastStats.peakY(), lastStats.seaLevel(),
                        (int) Math.round(config.caveDensity * 100.0));
                case UNDERGROUND_ORES -> Component.translatable("perfectterrain.stats.ores",
                        (int) Math.round(config.oreRichness * 100.0),
                        (int) Math.round(config.caveDensity * 100.0));
            };
        }
        String clipped = font.plainSubstrByWidth(bottomLine.getString(), Math.max(20, rightW - 12));
        g.text(font, clipped, rightX + 6, statsY, bottomColor, false);
    }

    private void drawVanillaPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xA8101010);
        g.fill(x, y, x + w, y + 1, 0xFF555555);
        g.fill(x, y + h - 1, x + w, y + h, 0xFF282828);
        g.fill(x, y, x + 1, y + h, 0xFF555555);
        g.fill(x + w - 1, y, x + w, y + h, 0xFF282828);
    }

    private void drawYLabel(GuiGraphicsExtractor g, Font font, String text, int minY, int maxY, int targetY) {
        double frac = 1.0 - (targetY - minY) / (double) (maxY - minY);
        int py = canvasY + (int) Math.round(frac * (canvasH - 10));
        py = Math.max(canvasY + 2, Math.min(canvasY + canvasH - 11, py));
        int tw = font.width(text);
        g.fill(canvasX + 2, py - 1, canvasX + 6 + tw, py + 9, 0x99000000);
        g.text(font, text, canvasX + 4, py, 0xFFE8E8E8, false);
    }

    private void drawOreLegendOverlay(GuiGraphicsExtractor g, Font font) {
        TerrainSimulator.OreType[] ores = {
                TerrainSimulator.OreType.COAL,
                TerrainSimulator.OreType.COPPER,
                TerrainSimulator.OreType.IRON,
                TerrainSimulator.OreType.GOLD,
                TerrainSimulator.OreType.LAPIS,
                TerrainSimulator.OreType.REDSTONE,
                TerrainSimulator.OreType.DIAMOND,
                TerrainSimulator.OreType.EMERALD
        };
        int stripH = 14;
        int sy = canvasY + canvasH - stripH;
        g.fill(canvasX, sy, canvasX + canvasW, canvasY + canvasH, 0xBB0B0D12);
        int cx = canvasX + 4;
        for (TerrainSimulator.OreType ore : ores) {
            int labelW = font.width(ore.label);
            if (cx + 10 + labelW > canvasX + canvasW - 2) break;
            g.fill(cx, sy + 4, cx + 6, sy + 10, 0xFF000000 | ore.rgb);
            g.text(font, ore.label, cx + 8, sy + 3, 0xFFE0E0E0, false);
            cx += 12 + labelW;
        }
    }

    private void drawTopDownHoverOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY, long seed) {
        double normX = (mouseX - canvasX) / (double) Math.max(1, canvasW);
        double normY = (mouseY - canvasY) / (double) Math.max(1, canvasH);
        double wx = centerX + (normX - 0.5) * PREVIEW_W * blocksPerPixel;
        double wz = centerZ + (normY - 0.5) * PREVIEW_H * blocksPerPixel;
        TerrainSimulator.ColumnSample sample = TerrainSimulator.sampleColumn(seed, config, wx, wz);
        String bName = BiomePalette.get(sample.biomeId()).defaultName();
        Component info = Component.translatable("perfectterrain.hover.format",
                (int) Math.round(wx), (int) Math.round(wz), sample.surfaceY(), bName);
        String text = font.plainSubstrByWidth(info.getString(), canvasW - 8);
        int tw = font.width(text);
        g.fill(canvasX + 2, canvasY + canvasH - 14, canvasX + 8 + tw, canvasY + canvasH - 2, 0xBB000000);
        g.text(font, text, canvasX + 5, canvasY + canvasH - 12, 0xFFFFFFFF, false);
    }

    private boolean isMouseInCanvas(double mouseX, double mouseY) {
        return mouseX >= canvasX && mouseX <= canvasX + canvasW
                && mouseY >= canvasY && mouseY <= canvasY + canvasH;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!this.visible || !this.active) return false;
        double mouseX = event.x();
        double mouseY = event.y();

        for (int i = fixedWidgets.size() - 1; i >= 0; i--) {
            AbstractWidget w = fixedWidgets.get(i);
            if (w.mouseClicked(event, doubleClick)) {
                focusedChild = w;
                return true;
            }
        }

        if (leftMaxScroll > 0.5 && mouseX >= leftX + leftW - 10 && mouseX <= leftX + leftW - 1
                && mouseY >= leftListTop && mouseY <= leftListBottom) {
            draggingScrollbar = true;
            updateScrollFromMouseY(mouseY);
            return true;
        }

        if (mouseX >= leftX + 2 && mouseX <= leftX + leftW - 10
                && mouseY >= leftListTop && mouseY <= leftListBottom) {
            int scrollOffset = (int) Math.round(leftScroll);
            for (AbstractWidget w : scrollableWidgets) {
                int origY = w.getY();
                w.setY(origY - scrollOffset);
                boolean hit = w.mouseClicked(event, doubleClick);
                w.setY(origY);
                if (hit) {
                    focusedChild = w;
                    return true;
                }
            }
        }

        if (event.button() == 0 && isMouseInCanvas(mouseX, mouseY)) {
            draggingPreview = true;
            lastDragMouseX = mouseX;
            lastDragMouseY = mouseY;
            focusedChild = null;
            return true;
        }

        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        double mouseX = event.x();
        double mouseY = event.y();
        if (draggingScrollbar) {
            updateScrollFromMouseY(mouseY);
            return true;
        }
        if (draggingPreview) {
            double dx = mouseX - lastDragMouseX;
            double dy = mouseY - lastDragMouseY;
            lastDragMouseX = mouseX;
            lastDragMouseY = mouseY;
            double scaleX = (PREVIEW_W * blocksPerPixel) / Math.max(1, canvasW);
            double scaleZ = (PREVIEW_H * blocksPerPixel) / Math.max(1, canvasH);
            centerX -= dx * scaleX;
            if (viewMode == PreviewRenderer.ViewMode.TOP_DOWN) {
                centerZ -= dy * scaleZ;
            }
            scheduleRender(true);
            return true;
        }
        if (focusedChild != null) {
            int scrollOffset = scrollableWidgets.contains(focusedChild) ? (int) Math.round(leftScroll) : 0;
            int origY = focusedChild.getY();
            focusedChild.setY(origY - scrollOffset);
            boolean handled = focusedChild.mouseDragged(event, dragX, dragY);
            focusedChild.setY(origY);
            return handled;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        draggingScrollbar = false;
        draggingPreview = false;
        if (focusedChild != null) {
            int scrollOffset = scrollableWidgets.contains(focusedChild) ? (int) Math.round(leftScroll) : 0;
            int origY = focusedChild.getY();
            focusedChild.setY(origY - scrollOffset);
            focusedChild.mouseReleased(event);
            focusedChild.setY(origY);
            focusedChild = null;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= leftX && mouseX <= leftX + leftW && mouseY >= leftY && mouseY <= leftY + leftH) {
            leftScroll = Math.max(0.0, Math.min(leftMaxScroll, leftScroll - scrollY * 18.0));
            return true;
        }
        if (isMouseInCanvas(mouseX, mouseY)) {
            if (scrollY > 0) {
                blocksPerPixel = Math.max(2.0, blocksPerPixel * 0.85);
            } else if (scrollY < 0) {
                blocksPerPixel = Math.min(40.0, blocksPerPixel * 1.18);
            }
            scheduleRender(true);
            return true;
        }
        return false;
    }

    private void updateScrollFromMouseY(double mouseY) {
        double frac = (mouseY - leftListTop) / Math.max(1.0, (leftListBottom - leftListTop));
        leftScroll = Math.max(0.0, Math.min(leftMaxScroll, frac * leftMaxScroll));
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        this.defaultButtonNarrationText(output);
    }

    public void cleanup() {
        worker.shutdownNow();
        if (previewTexture != null) {
            previewTexture.close();
            previewTexture = null;
            textureRegistered = false;
        }
    }

    private static final class TerrainSlider extends AbstractSliderButton {
        private final Function<Double, Component> labelFn;
        private final DoubleConsumer onChange;

        TerrainSlider(int x, int y, int width, int height, double initialValue,
                      Function<Double, Component> labelFn, DoubleConsumer onChange) {
            super(x, y, width, height, labelFn.apply(initialValue), initialValue);
            this.labelFn = labelFn;
            this.onChange = onChange;
        }

        @Override
        protected void updateMessage() {
            this.setMessage(labelFn.apply(this.value));
        }

        @Override
        protected void applyValue() {
            onChange.accept(this.value);
        }
    }

    private static final class BiomeToggleButton extends Button.Plain {
        private final int swatchRgb;
        private final boolean allowed;

        BiomeToggleButton(int x, int y, int width, int height,
                          String label, int swatchRgb, boolean allowed, Runnable onToggle) {
            super(x, y, width, height, Component.literal(label), b -> onToggle.run(), DEFAULT_NARRATION);
            this.swatchRgb = swatchRgb;
            this.allowed = allowed;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
            this.extractDefaultSprite(g);
            int sx = this.getX() + 4;
            int sy = this.getY() + 4;
            g.fill(sx - 1, sy - 1, sx + 11, sy + 11, 0xFF000000);
            g.fill(sx, sy, sx + 10, sy + 10, 0xFF000000 | swatchRgb);

            Font font = Minecraft.getInstance().font;
            int textX = this.getX() + 18;
            int maxW = Math.max(20, this.width - 46);
            String clipped = font.plainSubstrByWidth(this.getMessage().getString(), maxW);
            g.text(font, clipped, textX, this.getY() + (this.height - 8) / 2,
                    allowed ? 0xFFFFFFFF : 0xFF999999, true);

            String badge = allowed ? "ON" : "OFF";
            int badgeColor = allowed ? 0xFF55FF55 : 0xFFFF5555;
            int bw = font.width(badge);
            g.text(font, badge, this.getX() + this.width - bw - 5, this.getY() + 5, badgeColor, true);
        }
    }
}
