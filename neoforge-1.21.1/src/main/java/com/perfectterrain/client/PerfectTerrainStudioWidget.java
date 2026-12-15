package com.perfectterrain.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.perfectterrain.PerfectTerrainMod;
import com.perfectterrain.core.BiomePalette;
import com.perfectterrain.core.PresetLibrary;
import com.perfectterrain.core.PreviewRenderer;
import com.perfectterrain.core.TerrainConfig;
import com.perfectterrain.core.TerrainSimulator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.DoubleConsumer;
import java.util.function.Function;

/**
 * Perfect Terrain v3.0 Studio Widget (1.21.1 NeoForge — True 1:1 Block Proportions Edition):
 * - Exact 1:1 square block scale in Side View, Ores View, Top-Down Map, and wide 3D Diorama
 * - True-to-scale draggable Steve (1.8 blocks tall) with golden pointer pin & live measurements
 * - Dynamic metric/chunk scale bar + Close / Mid / Wide instant zoom presets
 */
public final class PerfectTerrainStudioWidget extends AbstractWidget {

    private static final int DRAFT_W = 220;
    private static final int DRAFT_H = 138;
    private static final int HD_W = 640;
    private static final int HD_H = 400;

    private static final ResourceLocation DRAFT_TEX_ID =
            ResourceLocation.fromNamespaceAndPath(PerfectTerrainMod.MOD_ID, "dynamic_preview_draft");
    private static final ResourceLocation HD_TEX_ID =
            ResourceLocation.fromNamespaceAndPath(PerfectTerrainMod.MOD_ID, "dynamic_preview_hd");

    private static final int ACCENT_GENERAL = 0xFFD8D8D8;
    private static final int ACCENT_WATER = 0xFF4AA8FF;
    private static final int ACCENT_LAND = 0xFF66D15A;
    private static final int ACCENT_CLIMATE = 0xFFFFCF6E;
    private static final int ACCENT_UNDERGROUND = 0xFF6CE6D8;
    private static final int ACCENT_ABSURD = 0xFFFF9B30;

    private enum LeftMode { SETTINGS, BIOMES, PRESETS }

    private record SectionLabel(int y, Component text, int accentColor) {}

    private final CreateWorldScreen parentScreen;
    private final TerrainConfig config;

    private LeftMode leftMode = LeftMode.SETTINGS;
    private PreviewRenderer.ViewMode viewMode = PreviewRenderer.ViewMode.TOP_DOWN;

    // True-scale camera state per view mode
    private double centerX = 0.0;
    private double centerZ = 0.0;
    private double sideCenterY = 82.0;
    private double oresCenterY = 10.0;

    // Horizontal span in real Minecraft blocks across the canvas
    private double topDownSpanX = 640.0;
    private double sideSpanX = 144.0;
    private double oresSpanX = 112.0;
    private double view3DSpan = 128.0;

    // 3D rotation & smooth camera control
    private double cameraYaw = 0.68;
    private double cameraPitch = 0.52;
    private boolean autoRotate3D = false;
    private long lastAutoTickMs = 0L;

    private boolean draggingPreview = false;
    private boolean panning3D = false;
    private double lastDragMouseX;
    private double lastDragMouseY;

    // True-scale draggable Steve state
    private double playerFracX = 0.50;
    private double playerFracZ = 0.50;
    private boolean playerFreeY = false;
    private int playerCustomY = 70;
    private boolean draggingPlayer = false;
    private int lastSteveHitX = -1000;
    private int lastSteveHitY = -1000;
    private boolean draggingSpawn = false;
    private int lastSpawnHitX = -1000;
    private int lastSpawnHitY = -1000;

    private double leftScroll = 0.0;
    private double leftMaxScroll = 0.0;
    private boolean draggingScrollbar = false;

    private EditBox topInputBox;
    private EditBox shareCodeBox;
    private String settingsSearch = "";
    private String biomesSearch = "";
    private String presetNameInput = "";
    private String shareCodeInput = "";
    private List<PresetLibrary.SavedPreset> savedPresets = new ArrayList<>();

    private int leftX, leftY, leftW, leftH;
    private int leftListTop, leftListBottom;
    private int rightX, rightY, rightW, rightH;
    private int canvasX, canvasY, canvasW, canvasH;

    private final List<AbstractWidget> fixedWidgets = new ArrayList<>();
    private final List<AbstractWidget> scrollableWidgets = new ArrayList<>();
    private final List<SectionLabel> sectionLabels = new ArrayList<>();
    private final List<String> allBiomeIds = new ArrayList<>();
    private AbstractWidget focusedChild = null;
    private int canvasOverlayStartIdx = 0;

    private String statusText = "";
    private long statusExpireMs = 0L;

    // Real Random Seed roller + undo history
    private final Random seedRng = new Random();
    private final Deque<String> seedHistory = new ArrayDeque<>();

    // Coalesced multi-threaded progressive renderer
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "PerfectTerrain-Preview");
        t.setDaemon(true);
        return t;
    });
    private final AtomicBoolean workerScheduled = new AtomicBoolean(false);
    private volatile boolean dirtyDraft = true;
    private volatile boolean needHdPass = true;
    private volatile long lastChangeMs = 0L;
    private volatile RenderRequest latestRequest;
    private volatile PreviewRenderer.RenderResult pendingResult = null;

    private PreviewRenderer.RenderStats lastStats = new PreviewRenderer.RenderStats(35, 15, 140, 72, 0, 63, 144, 90);
    private long lastKnownSeed = Long.MIN_VALUE;
    private volatile int spawnX = 0;
    private volatile int spawnZ = 0;
    private volatile long lastSpawnKey = Long.MIN_VALUE;

    private DynamicTexture draftTexture;
    private DynamicTexture hdTexture;
    private boolean showingHd = false;

    private record RenderRequest(
            PreviewRenderer.ViewMode mode,
            long seed,
            TerrainConfig config,
            double cx,
            double cy,
            double cz,
            double spanX,
            double spanY,
            double yaw,
            double pitch
    ) {}

    public PerfectTerrainStudioWidget(CreateWorldScreen parentScreen, TerrainConfig config) {
        super(0, 0, 100, 100, Component.translatable("perfectterrain.tab.title"));
        this.parentScreen = parentScreen;
        this.config = config;
        collectAvailableBiomes();
        reloadSavedPresets();
    }

    private Path getConfigDir() {
        try {
            return FMLPaths.CONFIGDIR.get();
        } catch (Exception e) {
            return Minecraft.getInstance().gameDirectory.toPath().resolve("config");
        }
    }

    private void reloadSavedPresets() {
        this.savedPresets = PresetLibrary.loadAll(getConfigDir());
    }

    private void collectAvailableBiomes() {
        Set<String> ids = new LinkedHashSet<>();
        for (BiomePalette.BiomeInfo info : BiomePalette.getAllBuiltIn()) {
            ids.add(info.id());
        }
        try {
            var registry = parentScreen.getUiState().getSettings().worldgenLoadContext()
                    .registryOrThrow(Registries.BIOME);
            registry.registryKeySet().forEach(key -> {
                String id = key.location().toString();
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
        this.width = Math.max(240, width);
        this.height = Math.max(140, height);

        int pad = 6;
        int gap = 7;
        int usableW = this.width - pad * 2;
        int usableH = this.height - pad * 2;

        // Slightly slimmer left panel (37%) so the right preview & 3D diorama get maximum wide screen space!
        this.leftW = Math.max(166, Math.min(242, (int) (usableW * 0.37)));
        this.leftX = this.getX() + pad;
        this.leftY = this.getY() + pad;
        this.leftH = usableH;

        this.rightX = this.leftX + this.leftW + gap;
        this.rightY = this.leftY;
        this.rightW = Math.max(210, usableW - this.leftW - gap);
        this.rightH = usableH;

        this.leftListTop = this.leftY + 48;
        this.leftListBottom = this.leftY + this.leftH - 4;

        // Dedicated top control toolbar row (rightY + 21 .. rightY + 38) separated cleanly ABOVE the canvas
        // so scale bar & 3D info badge inside the canvas NEVER overlap Close/Mid/Wide/New Seed/+/- buttons!
        this.canvasX = this.rightX + 3;
        this.canvasY = this.rightY + 40;
        this.canvasW = Math.max(100, this.rightW - 6);
        this.canvasH = Math.max(70, this.rightH - 61);

        rebuildWidgets();
        requestLiveRender();
    }

    private double currentSpanX() {
        return switch (viewMode) {
            case TOP_DOWN -> topDownSpanX;
            case SIDE_VIEW -> sideSpanX;
            case UNDERGROUND_ORES -> oresSpanX;
            case VIEW_3D -> view3DSpan;
        };
    }

    private double currentSpanY() {
        double aspect = canvasH / (double) Math.max(1, canvasW);
        return currentSpanX() * aspect;
    }

    private double currentCenterY() {
        return viewMode == PreviewRenderer.ViewMode.UNDERGROUND_ORES ? oresCenterY : sideCenterY;
    }

    private void setZoomPreset(int level) {
        // level 0 = Close (1:1 detail), 1 = Mid (valley/neighborhood), 2 = Wide (continent/panorama)
        switch (viewMode) {
            case TOP_DOWN -> topDownSpanX = (level == 0) ? 160.0 : (level == 1) ? 640.0 : 2048.0;
            case SIDE_VIEW -> {
                sideSpanX = (level == 0) ? 64.0 : (level == 1) ? 144.0 : 352.0;
                recenterSideYOnTerrain();
            }
            case UNDERGROUND_ORES -> {
                oresSpanX = (level == 0) ? 48.0 : (level == 1) ? 112.0 : 240.0;
                oresCenterY = config.caveWorldMode ? 45.0 : 12.0;
            }
            case VIEW_3D -> view3DSpan = (level == 0) ? 64.0 : (level == 1) ? 144.0 : 300.0;
        }
        requestLiveRender();
    }

    private void adjustZoom(double factor) {
        switch (viewMode) {
            case TOP_DOWN -> topDownSpanX = Math.max(64.0, Math.min(4096.0, topDownSpanX * factor));
            case SIDE_VIEW -> sideSpanX = Math.max(32.0, Math.min(640.0, sideSpanX * factor));
            case UNDERGROUND_ORES -> oresSpanX = Math.max(32.0, Math.min(480.0, oresSpanX * factor));
            case VIEW_3D -> view3DSpan = Math.max(48.0, Math.min(420.0, view3DSpan * factor));
        }
        requestLiveRender();
    }

    private void recenterSideYOnTerrain() {
        TerrainSimulator.ColumnSample col = TerrainSimulator.sampleColumn(getCurrentWorldSeed(), config, centerX, centerZ);
        if (config.caveWorldMode) {
            sideCenterY = 55.0;
        } else {
            sideCenterY = Math.max(config.seaLevel, col.surfaceY()) + 6.0;
        }
    }

    /** Centers the camera on Steve's current Top-Down position so 3D View / Side View opens right where Steve stands! */
    private void syncCameraToTopDownSteve() {
        if (viewMode == PreviewRenderer.ViewMode.TOP_DOWN) {
            double spanX = topDownSpanX;
            double spanZ = spanX * (canvasH / (double) Math.max(1, canvasW));
            centerX += (playerFracX - 0.5) * spanX;
            centerZ += (playerFracZ - 0.5) * spanZ;
            playerFracX = 0.50;
            playerFracZ = 0.50;
        }
    }

    /** Randomizes all terrain ratios, climate, caves, ores, and a curated mix of biomes in one click! */
    private void randomizeAllSettings() {
        boolean absurd = config.absurdMode;
        config.oceanRatio = 0.08 + seedRng.nextDouble() * 0.72;
        config.islandFrequency = seedRng.nextDouble() * (absurd ? 1.75 : 0.95);
        config.islandSize = (absurd ? 0.15 : 0.20) + seedRng.nextDouble() * (absurd ? 2.0 : 0.80);
        config.riverSize = 0.10 + seedRng.nextDouble() * (absurd ? 1.80 : 0.90);
        config.riverDepth = 0.15 + seedRng.nextDouble() * (absurd ? 1.60 : 0.85);
        config.valleyWidth = 0.20 + seedRng.nextDouble() * (absurd ? 1.40 : 0.80);
        config.seaLevel = absurd
                ? (20 + seedRng.nextInt(100))
                : (48 + seedRng.nextInt(32));
        config.plainsRatio = 0.12 + seedRng.nextDouble() * 0.88;
        config.mountainHeight = 0.18 + seedRng.nextDouble() * (absurd ? 2.30 : 0.82);
        config.mountainWidth = 0.22 + seedRng.nextDouble() * (absurd ? 1.75 : 0.78);
        config.cliffSteepness = 0.12 + seedRng.nextDouble() * (absurd ? 1.55 : 0.85);
        config.climateTemp = -0.85 + seedRng.nextDouble() * 1.70;
        config.climateHumidity = -0.80 + seedRng.nextDouble() * 1.60;
        config.caveDensity = 0.20 + seedRng.nextDouble() * (absurd ? 1.65 : 0.80);
        config.caveSize = 0.55 + seedRng.nextDouble() * (absurd ? 2.80 : 1.00);
        config.oreRichness = 0.25 + seedRng.nextDouble() * (absurd ? 3.50 : 0.75);
        if (absurd) {
            config.terrainScale = 0.55 + seedRng.nextDouble() * 1.85;
            config.terrainChaos = seedRng.nextDouble() * 1.85;
            config.caveWorldMode = seedRng.nextDouble() < 0.14;
        } else {
            config.terrainScale = 1.0;
            config.terrainChaos = 0.20;
            config.caveWorldMode = false;
        }

        // Randomly toggle a fun subset of biomes (disable 0..35% while keeping core land/water biomes playable)
        config.excludedBiomes.clear();
        double dropChance = seedRng.nextDouble() * 0.35;
        List<String> candidates = new ArrayList<>(allBiomeIds);
        int maxExclude = Math.max(0, candidates.size() - 8);
        int excluded = 0;
        for (String bid : candidates) {
            if (excluded >= maxExclude) break;
            if ("minecraft:ocean".equals(bid) || "minecraft:river".equals(bid) || "minecraft:plains".equals(bid)) continue;
            if (seedRng.nextDouble() < dropChance) {
                config.excludedBiomes.add(bid);
                excluded++;
            }
        }
        config.markCustom();
        config.clampAll();
        playerFreeY = false;
        recenterSideYOnTerrain();
        showStatus(Component.translatable("perfectterrain.status.randomized").getString());
        rebuildScrollableOnly();
        requestLiveRender();
    }

    private void applyShareCodeFromInputOrClipboard() {
        String raw = shareCodeInput.trim();
        TerrainConfig parsed = TerrainConfig.fromShareCode(raw);
        if (parsed == null) {
            String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
            parsed = TerrainConfig.fromShareCode(clip);
            if (parsed != null && clip != null) {
                shareCodeInput = clip.trim();
                if (shareCodeBox != null) {
                    shareCodeBox.setValue(shareCodeInput);
                }
            }
        }
        if (parsed != null) {
            config.copyFrom(parsed);
            showStatus(Component.translatable("perfectterrain.status.pasted").getString());
            recenterSideYOnTerrain();
            rebuildScrollableOnly();
            requestLiveRender();
        } else {
            showStatus(Component.translatable("perfectterrain.status.invalid_code").getString());
        }
    }

    private void saveCurrentPresetFromInput() {
        String text = presetNameInput.trim();
        if (text.isEmpty()) {
            showStatus(Component.translatable("perfectterrain.status.enter_name").getString());
            return;
        }
        TerrainConfig fromBox = TerrainConfig.fromShareCode(text);
        if (fromBox != null) {
            config.copyFrom(fromBox);
            presetNameInput = "";
            shareCodeInput = text;
            showStatus(Component.translatable("perfectterrain.status.pasted").getString());
            recenterSideYOnTerrain();
            rebuildWidgets();
            requestLiveRender();
            return;
        }
        if (PresetLibrary.save(getConfigDir(), text, config)) {
            presetNameInput = "";
            reloadSavedPresets();
            showStatus(Component.translatable("perfectterrain.status.saved", text).getString());
            rebuildWidgets();
        }
    }

    private void rebuildWidgets() {
        boolean wasTopFocused = (topInputBox != null && topInputBox.isFocused());
        boolean wasCodeFocused = (shareCodeBox != null && shareCodeBox.isFocused());
        fixedWidgets.clear();
        scrollableWidgets.clear();
        sectionLabels.clear();
        shareCodeBox = null;

        Font font = Minecraft.getInstance().font;
        int tabGap = 2;
        int leftInnerW = leftW - 8;
        int ltW = (leftInnerW - tabGap * 2) / 3;
        int ltX = leftX + 4;

        fixedWidgets.add(new TabStyleButton(ltX, leftY + 3, ltW, 18,
                Component.translatable("perfectterrain.panel.settings"),
                leftMode == LeftMode.SETTINGS, 0xFFFFFFFF, () -> {
            leftMode = LeftMode.SETTINGS;
            leftScroll = 0;
            rebuildWidgets();
        }));
        fixedWidgets.add(new TabStyleButton(ltX + ltW + tabGap, leftY + 3, ltW, 18,
                Component.translatable("perfectterrain.panel.biomes"),
                leftMode == LeftMode.BIOMES, ACCENT_LAND, () -> {
            leftMode = LeftMode.BIOMES;
            leftScroll = 0;
            rebuildWidgets();
        }));
        fixedWidgets.add(new TabStyleButton(ltX + (ltW + tabGap) * 2, leftY + 3, leftInnerW - (ltW + tabGap) * 2, 18,
                Component.translatable("perfectterrain.panel.presets"),
                leftMode == LeftMode.PRESETS, ACCENT_ABSURD, () -> {
            leftMode = LeftMode.PRESETS;
            leftScroll = 0;
            reloadSavedPresets();
            rebuildWidgets();
        }));

        int inputY = leftY + 24;
        if (leftMode == LeftMode.PRESETS) {
            // Dedicated pinned World Share Code (PT3:) bar — paste a code and press Enter (or click Apply)!
            shareCodeBox = new EditBox(font, ltX, inputY, leftInnerW, 17,
                    Component.translatable("perfectterrain.code.placeholder"));
            shareCodeBox.setHint(Component.translatable("perfectterrain.code.placeholder"));
            shareCodeBox.setMaxLength(512);
            shareCodeBox.setValue(shareCodeInput);
            shareCodeBox.setResponder(s -> shareCodeInput = s);
            fixedWidgets.add(shareCodeBox);

            int btnY = inputY + 19;
            int halfW = (leftInnerW - 3) / 2;
            fixedWidgets.add(new AccentButton(ltX, btnY, halfW, 15,
                    Component.translatable("perfectterrain.button.apply_code"), 0xFF88FF99,
                    Component.translatable("perfectterrain.tip.apply_code"),
                    this::applyShareCodeFromInputOrClipboard));

            fixedWidgets.add(new AccentButton(ltX + halfW + 3, btnY, leftInnerW - halfW - 3, 15,
                    Component.translatable("perfectterrain.button.copy_code"), 0xFF9BE8FF,
                    Component.translatable("perfectterrain.tip.copy_code"), () -> {
                String code = config.toShareCode();
                Minecraft.getInstance().keyboardHandler.setClipboard(code);
                shareCodeInput = code;
                if (shareCodeBox != null) {
                    shareCodeBox.setValue(code);
                    shareCodeBox.moveCursorToStart(false);
                }
                showStatus(Component.translatable("perfectterrain.status.copied").getString());
            }));

            int saveY = btnY + 18;
            int saveBtnW = 46;
            topInputBox = new EditBox(font, ltX, saveY, leftInnerW - saveBtnW - 3, 17,
                    Component.translatable("perfectterrain.search.preset_name"));
            topInputBox.setHint(Component.translatable("perfectterrain.search.preset_name"));
            topInputBox.setMaxLength(48);
            topInputBox.setValue(presetNameInput);
            topInputBox.setResponder(s -> presetNameInput = s);
            fixedWidgets.add(topInputBox);

            fixedWidgets.add(Button.builder(Component.translatable("perfectterrain.button.save"),
                    b -> saveCurrentPresetFromInput())
                    .bounds(ltX + leftInnerW - saveBtnW, saveY, saveBtnW, 17).build());

            this.leftListTop = saveY + 21;
        } else {
            this.leftListTop = this.leftY + 48;
            String hintKey = leftMode == LeftMode.SETTINGS
                    ? "perfectterrain.search.settings"
                    : "perfectterrain.search.biomes";
            topInputBox = new EditBox(font, ltX, inputY, leftInnerW, 18, Component.translatable(hintKey));
            topInputBox.setHint(Component.translatable(hintKey));
            topInputBox.setMaxLength(40);
            topInputBox.setValue(leftMode == LeftMode.SETTINGS ? settingsSearch : biomesSearch);
            topInputBox.setResponder(s -> {
                if (leftMode == LeftMode.SETTINGS && !s.equals(settingsSearch)) {
                    settingsSearch = s;
                    leftScroll = 0;
                    rebuildScrollableOnly();
                } else if (leftMode == LeftMode.BIOMES && !s.equals(biomesSearch)) {
                    biomesSearch = s;
                    leftScroll = 0;
                    rebuildScrollableOnly();
                }
            });
            fixedWidgets.add(topInputBox);
        }
        if (wasCodeFocused && shareCodeBox != null) {
            shareCodeBox.setFocused(true);
            focusedChild = shareCodeBox;
        } else if (wasTopFocused && topInputBox != null) {
            topInputBox.setFocused(true);
            focusedChild = topInputBox;
        }

        // --- Right Top 4 Output Sub-Tabs ---
        int subTabW = (rightW - tabGap * 3) / 4;
        fixedWidgets.add(new TabStyleButton(rightX, rightY, subTabW, 20,
                Component.translatable("perfectterrain.view.top_down"),
                viewMode == PreviewRenderer.ViewMode.TOP_DOWN, ACCENT_LAND, () -> {
            viewMode = PreviewRenderer.ViewMode.TOP_DOWN;
            rebuildWidgets();
            requestLiveRender();
        }));
        fixedWidgets.add(new TabStyleButton(rightX + subTabW + tabGap, rightY, subTabW, 20,
                Component.translatable("perfectterrain.view.side"),
                viewMode == PreviewRenderer.ViewMode.SIDE_VIEW, ACCENT_WATER, () -> {
            syncCameraToTopDownSteve();
            viewMode = PreviewRenderer.ViewMode.SIDE_VIEW;
            recenterSideYOnTerrain();
            rebuildWidgets();
            requestLiveRender();
        }));
        fixedWidgets.add(new TabStyleButton(rightX + (subTabW + tabGap) * 2, rightY, subTabW, 20,
                Component.translatable("perfectterrain.view.ores"),
                viewMode == PreviewRenderer.ViewMode.UNDERGROUND_ORES, ACCENT_UNDERGROUND, () -> {
            syncCameraToTopDownSteve();
            viewMode = PreviewRenderer.ViewMode.UNDERGROUND_ORES;
            rebuildWidgets();
            requestLiveRender();
        }));
        fixedWidgets.add(new TabStyleButton(rightX + (subTabW + tabGap) * 3, rightY,
                rightW - (subTabW + tabGap) * 3, 20,
                Component.translatable("perfectterrain.view.3d"),
                viewMode == PreviewRenderer.ViewMode.VIEW_3D, ACCENT_ABSURD, () -> {
            syncCameraToTopDownSteve();
            viewMode = PreviewRenderer.ViewMode.VIEW_3D;
            rebuildWidgets();
            requestLiveRender();
        }));

        // --- Dedicated Top Control Toolbar Row (sits cleanly ABOVE canvasY — zero overlap at any GUI scale!) ---
        canvasOverlayStartIdx = fixedWidgets.size();
        int ctrlY = rightY + 22;
        int availBarW = Math.max(120, rightW - 6);
        boolean is3d = (viewMode == PreviewRenderer.ViewMode.VIEW_3D);
        boolean hasBack = !seedHistory.isEmpty();

        // Dynamically size toolbar buttons so they always fit inside rightW even at GUI Scale 3x/4x
        int zoomW = availBarW < 230 ? 13 : 15;
        int backW = hasBack ? 15 : 0;
        int extra3dW = is3d ? (18 + 2 + 15 + 3) : 0;
        int fixedUsed = zoomW * 2 + 2 + (hasBack ? backW + 2 : 0) + extra3dW + 8;
        int flexSpace = Math.max(96, availBarW - fixedUsed);
        int seedW = Math.max(38, Math.min(56, (int) (flexSpace * 0.34)));
        int presetW = Math.max(22, Math.min(34, (flexSpace - seedW - 6) / 3));
        int rx = rightX + rightW - 3;

        rx -= zoomW;
        fixedWidgets.add(Button.builder(Component.translatable("perfectterrain.button.zoom_out"), b -> adjustZoom(1.32))
                .bounds(rx, ctrlY, zoomW, 15).build());

        rx -= (zoomW + 2);
        fixedWidgets.add(Button.builder(Component.translatable("perfectterrain.button.zoom_in"), b -> adjustZoom(0.75))
                .bounds(rx, ctrlY, zoomW, 15).build());

        rx -= (seedW + 3);
        fixedWidgets.add(new AccentButton(rx, ctrlY, seedW, 15,
                Component.translatable("perfectterrain.button.new_seed"), 0xFF9BE8FF,
                Component.translatable("perfectterrain.tip.new_seed"), () -> {
            String curRaw = parentScreen.getUiState().getSeed();
            if (curRaw == null || curRaw.isBlank()) {
                curRaw = Long.toString(getCurrentWorldSeed());
            }
            seedHistory.push(curRaw);
            while (seedHistory.size() > 30) seedHistory.removeLast();

            long nextSeed = seedRng.nextLong();
            String nextStr = Long.toString(nextSeed);
            parentScreen.getUiState().setSeed(nextStr);
            centerX = 0.0;
            centerZ = 0.0;
            playerFreeY = false;
            recenterSideYOnTerrain();
            showStatus(Component.translatable("perfectterrain.status.new_seed", nextStr).getString());
            rebuildWidgets();
            requestLiveRender();
        }));

        if (hasBack) {
            rx -= (backW + 2);
            fixedWidgets.add(new AccentButton(rx, ctrlY, backW, 15,
                    Component.literal("<"), 0xFFFFE878,
                    Component.translatable("perfectterrain.tip.prev_seed"), () -> {
                if (!seedHistory.isEmpty()) {
                    String prev = seedHistory.pop();
                    parentScreen.getUiState().setSeed(prev);
                    centerX = 0.0;
                    centerZ = 0.0;
                    playerFreeY = false;
                    recenterSideYOnTerrain();
                    showStatus(Component.translatable("perfectterrain.status.prev_seed", prev).getString());
                    rebuildWidgets();
                    requestLiveRender();
                }
            }));
        }

        rx -= (presetW + 3);
        fixedWidgets.add(Button.builder(Component.translatable("perfectterrain.zoom.wide"), b -> setZoomPreset(2))
                .bounds(rx, ctrlY, presetW, 15).build());

        rx -= (presetW + 2);
        fixedWidgets.add(Button.builder(Component.translatable("perfectterrain.zoom.mid"), b -> setZoomPreset(1))
                .bounds(rx, ctrlY, presetW, 15).build());

        rx -= (presetW + 2);
        fixedWidgets.add(Button.builder(Component.translatable("perfectterrain.zoom.close"), b -> setZoomPreset(0))
                .bounds(rx, ctrlY, presetW, 15).build());

        // Extra 3D convenience controls: Auto-Turntable [360] and Reset Camera [R]
        if (is3d) {
            int resetW = 15;
            rx -= (resetW + 3);
            fixedWidgets.add(new AccentButton(rx, ctrlY, resetW, 15,
                    Component.literal("R"), 0xFFE0E0E0,
                    Component.translatable("perfectterrain.tip.reset_3d"), () -> {
                cameraYaw = 0.68;
                cameraPitch = 0.52;
                autoRotate3D = false;
                rebuildWidgets();
                requestLiveRender();
            }));

            int rotW = 18;
            rx -= (rotW + 2);
            fixedWidgets.add(new AccentButton(rx, ctrlY, rotW, 15,
                    Component.literal(autoRotate3D ? "||" : "360"),
                    autoRotate3D ? ACCENT_ABSURD : 0xFFE0E0E0,
                    Component.translatable("perfectterrain.tip.auto_rotate"), () -> {
                autoRotate3D = !autoRotate3D;
                lastAutoTickMs = System.currentTimeMillis();
                rebuildWidgets();
                requestLiveRender();
            }));
        }

        rebuildScrollableOnly();
    }

    private void rebuildScrollableOnly() {
        scrollableWidgets.clear();
        sectionLabels.clear();

        int itemX = leftX + 6;
        int itemW = leftW - 18;
        int curY = leftListTop + 4;
        int rowH = 20;
        int rowGap = 4;

        if (leftMode == LeftMode.SETTINGS) {
            String q = settingsSearch.trim().toLowerCase(Locale.ROOT);

            if (q.isEmpty()) {
                curY = addSectionHeader(curY, "perfectterrain.cat.general", ACCENT_GENERAL);
                scrollableWidgets.add(new AccentButton(
                        itemX, curY, itemW, rowH,
                        Component.translatable(config.enabled
                                ? "perfectterrain.toggle.enabled"
                                : "perfectterrain.toggle.disabled"),
                        config.enabled ? 0xFF7CFC7C : 0xFFFF7777, null,
                        () -> {
                            config.enabled = !config.enabled;
                            rebuildScrollableOnly();
                            requestLiveRender();
                        }
                ));
                curY += rowH + rowGap;

                scrollableWidgets.add(new AccentButton(
                        itemX, curY, itemW, rowH,
                        Component.translatable(config.absurdMode
                                ? "perfectterrain.toggle.absurd_on"
                                : "perfectterrain.toggle.absurd_off"),
                        config.absurdMode ? ACCENT_ABSURD : 0xFFE0E0E0,
                        Component.translatable("perfectterrain.tip.absurd"),
                        () -> {
                            config.absurdMode = !config.absurdMode;
                            config.clampAll();
                            rebuildScrollableOnly();
                            requestLiveRender();
                        }
                ));
                curY += rowH + rowGap;

                scrollableWidgets.add(new AccentButton(
                        itemX, curY, itemW, rowH,
                        Component.translatable(config.customSpawnEnabled
                                ? "perfectterrain.toggle.custom_spawn_on"
                                : "perfectterrain.toggle.custom_spawn_off"),
                        config.customSpawnEnabled ? 0xFF55FF99 : 0xFFD0D8E0,
                        Component.translatable("perfectterrain.tip.custom_spawn"),
                        () -> {
                            config.customSpawnEnabled = !config.customSpawnEnabled;
                            if (config.customSpawnEnabled && config.customSpawnX == 0 && config.customSpawnZ == 0) {
                                config.customSpawnX = spawnX;
                                config.customSpawnZ = spawnZ;
                            }
                            rebuildScrollableOnly();
                            requestLiveRender();
                        }
                ));
                curY += rowH + rowGap;

                scrollableWidgets.add(new AccentButton(
                        itemX, curY, itemW, rowH,
                        Component.translatable("perfectterrain.button.randomize_all"),
                        0xFFFFE47A,
                        Component.translatable("perfectterrain.tip.randomize_all"),
                        this::randomizeAllSettings
                ));
                curY += rowH + rowGap + 4;
            }

            // === OCEANS, ISLANDS & RIVERS ===
            int waterStartCount = scrollableWidgets.size();
            int waterHeaderIdx = sectionLabels.size();
            int waterHeaderY = curY;
            if (q.isEmpty()) curY = addSectionHeader(curY, "perfectterrain.cat.water", ACCENT_WATER);

            curY = maybeAddSlider(q, itemX, curY, itemW, "perfectterrain.slider.ocean_ratio", "perfectterrain.tip.ocean_ratio",
                    "ocean deniz su", 0.0, 1.0, config.oceanRatio, ACCENT_WATER, v -> config.oceanRatio = v);
            curY = maybeAddSlider(q, itemX, curY, itemW, "perfectterrain.slider.island_frequency", "perfectterrain.tip.island_frequency",
                    "island ada", 0.0, config.maxIslandFrequency(), config.islandFrequency, ACCENT_WATER, v -> config.islandFrequency = v);
            curY = maybeAddSlider(q, itemX, curY, itemW, "perfectterrain.slider.island_size", "perfectterrain.tip.island_size",
                    "island land kara genislik", config.absurdMode ? 0.05 : 0.0, config.maxIslandSize(), config.islandSize, ACCENT_WATER, v -> config.islandSize = v);
            curY = maybeAddSlider(q, itemX, curY, itemW, "perfectterrain.slider.river_size", "perfectterrain.tip.river_size",
                    "river nehir dere genislik", 0.0, config.maxRiverSize(), config.riverSize, ACCENT_WATER, v -> config.riverSize = v);
            curY = maybeAddSlider(q, itemX, curY, itemW, "perfectterrain.slider.river_depth", "perfectterrain.tip.river_depth",
                    "river depth nehir derinlik", 0.0, config.maxRiverDepth(), config.riverDepth, ACCENT_WATER, v -> config.riverDepth = v);
            curY = maybeAddSlider(q, itemX, curY, itemW, "perfectterrain.slider.valley_width", "perfectterrain.tip.valley_width",
                    "valley vadi genislik kanyon", 0.0, config.maxValleyWidth(), config.valleyWidth, ACCENT_WATER, v -> config.valleyWidth = v);

            if (matchesQuery(q, "perfectterrain.slider.sea_level", "sea level deniz seviye su")) {
                int minSea = config.minSeaLevel();
                int maxSea = config.maxSeaLevel();
                double norm = clamp01((config.seaLevel - minSea) / (double) Math.max(1, maxSea - minSea));
                scrollableWidgets.add(new ColoredTerrainSlider(
                        itemX, curY, itemW, rowH, norm, ACCENT_WATER,
                        Component.translatable("perfectterrain.tip.sea_level"),
                        v -> {
                            int yVal = minSea + (int) Math.round(v * (maxSea - minSea));
                            return Component.translatable("perfectterrain.slider.sea_level").append(": Y=" + yVal);
                        },
                        v -> {
                            config.seaLevel = minSea + (int) Math.round(v * (maxSea - minSea));
                            config.markCustom();
                            requestLiveRender();
                        }
                ));
                curY += rowH + rowGap;
            }
            if (scrollableWidgets.size() > waterStartCount) curY += 4;
            else if (q.isEmpty() && sectionLabels.size() > waterHeaderIdx) { sectionLabels.remove(waterHeaderIdx); curY = waterHeaderY; }

            // === MOUNTAINS & PLAINS ===
            if (q.isEmpty()) curY = addSectionHeader(curY, "perfectterrain.cat.land", ACCENT_LAND);
            int landStart = scrollableWidgets.size();
            curY = maybeAddSlider(q, itemX, curY, itemW, "perfectterrain.slider.plains_ratio", "perfectterrain.tip.plains_ratio",
                    "plains ova duzluk flat", 0.0, 1.0, config.plainsRatio, ACCENT_LAND, v -> config.plainsRatio = v);
            curY = maybeAddSlider(q, itemX, curY, itemW, "perfectterrain.slider.mountain_height", "perfectterrain.tip.mountain_height",
                    "mountain dag yukseklik peak", 0.0, config.maxMountainHeight(), config.mountainHeight, ACCENT_LAND, v -> config.mountainHeight = v);
            curY = maybeAddSlider(q, itemX, curY, itemW, "perfectterrain.slider.mountain_width", "perfectterrain.tip.mountain_width",
                    "mountain dag genislik", 0.0, config.maxMountainWidth(), config.mountainWidth, ACCENT_LAND, v -> config.mountainWidth = v);
            curY = maybeAddSlider(q, itemX, curY, itemW, "perfectterrain.slider.cliff_steepness", "perfectterrain.tip.cliff_steepness",
                    "cliff ucurum diklik sivrilik sharpness", 0.0, config.absurdMode ? 2.0 : 1.0, config.cliffSteepness, ACCENT_LAND, v -> config.cliffSteepness = v);
            if (scrollableWidgets.size() > landStart) curY += 4;

            // === CLIMATE & FLORA ===
            if (q.isEmpty()) curY = addSectionHeader(curY, "perfectterrain.cat.climate", ACCENT_CLIMATE);
            int climStart = scrollableWidgets.size();
            curY = maybeAddSignedSlider(q, itemX, curY, itemW, "perfectterrain.slider.climate_temp", "perfectterrain.tip.climate_temp",
                    "climate temp sicaklik kar buz col", config.climateTemp, ACCENT_CLIMATE,
                    "perfectterrain.climate.cold", "perfectterrain.climate.balanced", "perfectterrain.climate.hot",
                    v -> config.climateTemp = v);
            curY = maybeAddSignedSlider(q, itemX, curY, itemW, "perfectterrain.slider.climate_humidity", "perfectterrain.tip.climate_humidity",
                    "climate humidity nem orman tropik kurak", config.climateHumidity, ACCENT_CLIMATE,
                    "perfectterrain.climate.dry", "perfectterrain.climate.balanced", "perfectterrain.climate.lush",
                    v -> config.climateHumidity = v);
            if (scrollableWidgets.size() > climStart) curY += 4;

            // === CAVES & ORES ===
            if (q.isEmpty()) curY = addSectionHeader(curY, "perfectterrain.cat.underground", ACCENT_UNDERGROUND);
            int ugStart = scrollableWidgets.size();
            curY = maybeAddSlider(q, itemX, curY, itemW, "perfectterrain.slider.cave_density", "perfectterrain.tip.cave_density",
                    "cave magara siklik", 0.0, config.maxCaveDensity(), config.caveDensity, ACCENT_UNDERGROUND, v -> config.caveDensity = v);
            curY = maybeAddSlider(q, itemX, curY, itemW, "perfectterrain.slider.cave_size", "perfectterrain.tip.cave_size",
                    "cave magara boyut", 0.25, config.absurdMode ? 4.0 : 1.6, config.caveSize, ACCENT_UNDERGROUND, v -> config.caveSize = v);
            curY = maybeAddSlider(q, itemX, curY, itemW, "perfectterrain.slider.ore_richness", "perfectterrain.tip.ore_richness",
                    "ore maden elmas demir", 0.0, config.maxOreRichness(), config.oreRichness, ACCENT_UNDERGROUND, v -> config.oreRichness = v);
            if (scrollableWidgets.size() > ugStart) curY += 4;

            // === ABSURD / UNLIMITED CONTROLS ===
            if (config.absurdMode || !q.isEmpty()) {
                if (q.isEmpty()) curY = addSectionHeader(curY, "perfectterrain.cat.absurd", ACCENT_ABSURD);
                if (config.absurdMode || matchesQuery(q, "perfectterrain.toggle.cave_world_on", "cave world magara dunya")) {
                    scrollableWidgets.add(new AccentButton(
                            itemX, curY, itemW, rowH,
                            Component.translatable(config.caveWorldMode
                                    ? "perfectterrain.toggle.cave_world_on"
                                    : "perfectterrain.toggle.cave_world_off"),
                            config.caveWorldMode ? 0xFF66E8FF : ACCENT_ABSURD,
                            Component.translatable("perfectterrain.tip.cave_world"),
                            () -> {
                                if (!config.absurdMode) config.absurdMode = true;
                                config.caveWorldMode = !config.caveWorldMode;
                                if (config.caveWorldMode && config.caveDensity < 1.35) {
                                    config.caveDensity = 1.60;
                                    config.caveSize = Math.max(config.caveSize, 2.2);
                                }
                                config.markCustom();
                                recenterSideYOnTerrain();
                                rebuildScrollableOnly();
                                requestLiveRender();
                            }
                    ));
                    curY += rowH + rowGap;
                }
                curY = maybeAddSlider(q, itemX, curY, itemW, "perfectterrain.slider.terrain_scale", "perfectterrain.tip.terrain_scale",
                        "scale olcek boyut", 0.25, 4.0, config.terrainScale, ACCENT_ABSURD, v -> config.terrainScale = v);
                curY = maybeAddSlider(q, itemX, curY, itemW, "perfectterrain.slider.terrain_chaos", "perfectterrain.tip.terrain_chaos",
                        "chaos kaos sarkit overhang", 0.0, 3.0, config.terrainChaos, ACCENT_ABSURD, v -> config.terrainChaos = v);
            }

        } else if (leftMode == LeftMode.BIOMES) {
            int halfW = (itemW - 4) / 2;
            scrollableWidgets.add(Button.builder(Component.translatable("perfectterrain.button.biomes_all_on"), b -> {
                config.excludedBiomes.clear();
                rebuildScrollableOnly();
                requestLiveRender();
            }).bounds(itemX, curY, halfW, rowH).build());

            scrollableWidgets.add(Button.builder(Component.translatable("perfectterrain.button.biomes_all_off"), b -> {
                config.excludedBiomes.clear();
                for (String id : allBiomeIds) {
                    if (!"minecraft:plains".equals(id) && !"minecraft:ocean".equals(id)) {
                        config.excludedBiomes.add(id);
                    }
                }
                rebuildScrollableOnly();
                requestLiveRender();
            }).bounds(itemX + halfW + 4, curY, itemW - halfW - 4, rowH).build());
            curY += rowH + rowGap;

            int activeCount = Math.max(0, allBiomeIds.size() - config.excludedBiomes.size());
            sectionLabels.add(new SectionLabel(curY + 2,
                    Component.translatable("perfectterrain.biomes.count", activeCount, allBiomeIds.size()),
                    ACCENT_LAND));
            curY += 15;

            String q = biomesSearch.trim().toLowerCase(Locale.ROOT);
            for (String biomeId : allBiomeIds) {
                BiomePalette.BiomeInfo info = BiomePalette.get(biomeId);
                String displayName = getLocalizedBiomeName(biomeId, info.defaultName());
                if (!q.isEmpty()) {
                    String nameL = displayName.toLowerCase(Locale.ROOT);
                    String defL = info.defaultName().toLowerCase(Locale.ROOT);
                    String idL = biomeId.toLowerCase(Locale.ROOT);
                    if (!nameL.contains(q) && !defL.contains(q) && !idL.contains(q)) continue;
                }
                boolean allowed = config.isBiomeAllowed(biomeId);
                scrollableWidgets.add(new BiomeToggleButton(
                        itemX, curY, itemW, 18, displayName, info.mapRgb(), allowed,
                        () -> {
                            boolean nowAllowed = !config.isBiomeAllowed(biomeId);
                            if (!nowAllowed && (allBiomeIds.size() - config.excludedBiomes.size()) <= 1) return;
                            config.setBiomeAllowed(biomeId, nowAllowed);
                            rebuildScrollableOnly();
                            requestLiveRender();
                        }
                ));
                curY += 20;
            }

        } else {
            scrollableWidgets.add(new AccentButton(itemX, curY, itemW, rowH,
                    Component.translatable("perfectterrain.button.reset"), 0xFFFFB088,
                    Component.translatable("perfectterrain.tip.reset_all"), () -> {
                config.excludedBiomes.clear();
                config.applyPreset(TerrainConfig.Preset.BALANCED);
                centerX = 0; centerZ = 0;
                topDownSpanX = 640.0; sideSpanX = 144.0; oresSpanX = 112.0; view3DSpan = 128.0;
                cameraYaw = 0.68; cameraPitch = 0.52;
                playerFracX = 0.50; playerFracZ = 0.50; playerFreeY = false;
                shareCodeInput = "";
                if (shareCodeBox != null) shareCodeBox.setValue("");
                recenterSideYOnTerrain();
                rebuildScrollableOnly();
                requestLiveRender();
            }));
            curY += rowH + 6;

            curY = addSectionHeader(curY, "perfectterrain.preset.saved_header", ACCENT_UNDERGROUND);
            if (savedPresets.isEmpty()) {
                sectionLabels.add(new SectionLabel(curY, Component.translatable("perfectterrain.preset.none_saved"), 0xFF888888));
                curY += 14;
            } else {
                int delW = 20;
                for (PresetLibrary.SavedPreset sp : savedPresets) {
                    scrollableWidgets.add(Button.builder(Component.literal(sp.name()), b -> {
                        TerrainConfig parsed = TerrainConfig.fromShareCode(sp.shareCode());
                        if (parsed != null) {
                            config.copyFrom(parsed);
                            recenterSideYOnTerrain();
                            showStatus(Component.translatable("perfectterrain.status.loaded", sp.name()).getString());
                            requestLiveRender();
                        }
                    }).bounds(itemX, curY, itemW - delW - 2, 18).build());

                    scrollableWidgets.add(new AccentButton(itemX + itemW - delW, curY, delW, 18,
                            Component.literal("X"), 0xFFFF6666, null, () -> {
                        if (PresetLibrary.delete(getConfigDir(), sp.name())) {
                            reloadSavedPresets();
                            showStatus(Component.translatable("perfectterrain.status.deleted", sp.name()).getString());
                            rebuildScrollableOnly();
                        }
                    }));
                    curY += 20;
                }
            }

            curY += 6;
            curY = addSectionHeader(curY, "perfectterrain.preset.builtin_header", ACCENT_ABSURD);
            for (TerrainConfig.Preset p : TerrainConfig.Preset.values()) {
                if (p == TerrainConfig.Preset.CUSTOM) continue;
                int tint = p.absurdPreset ? ACCENT_ABSURD : 0xFFFFFFFF;
                scrollableWidgets.add(new AccentButton(
                        itemX, curY, itemW, 18,
                        Component.translatable("perfectterrain.preset." + p.id),
                        tint, null,
                        () -> {
                            config.applyPreset(p);
                            playerFreeY = false;
                            recenterSideYOnTerrain();
                            showStatus(Component.translatable("perfectterrain.status.loaded",
                                    Component.translatable("perfectterrain.preset." + p.id).getString()).getString());
                            requestLiveRender();
                        }
                ));
                curY += 20;
            }
        }

        int contentHeight = curY - leftListTop + 8;
        int viewHeight = Math.max(1, leftListBottom - leftListTop);
        this.leftMaxScroll = Math.max(0.0, contentHeight - viewHeight);
        this.leftScroll = Math.max(0.0, Math.min(this.leftScroll, this.leftMaxScroll));
    }

    private int addSectionHeader(int curY, String langKey, int accentColor) {
        sectionLabels.add(new SectionLabel(curY + 2, Component.translatable(langKey), accentColor));
        return curY + 15;
    }

    private boolean matchesQuery(String q, String langKey, String extraKeywords) {
        if (q.isEmpty()) return true;
        String translated = Component.translatable(langKey).getString().toLowerCase(Locale.ROOT);
        return translated.contains(q) || extraKeywords.contains(q);
    }

    private int maybeAddSlider(String q, int x, int y, int w, String langKey, String tipKey, String keywords,
                               double min, double max, double currentVal, int accentColor, DoubleConsumer setter) {
        if (!matchesQuery(q, langKey, keywords)) return y;
        double norm = clamp01((currentVal - min) / Math.max(0.0001, max - min));
        scrollableWidgets.add(new ColoredTerrainSlider(
                x, y, w, 20, norm, accentColor,
                Component.translatable(tipKey),
                v -> {
                    double real = min + v * (max - min);
                    int pct = (int) Math.round(real * 100.0);
                    String lvlKey = pct > 105 ? "perfectterrain.level.extreme"
                            : pct >= 70 ? "perfectterrain.level.high"
                            : pct <= 25 ? "perfectterrain.level.low"
                            : "perfectterrain.level.normal";
                    return Component.translatable(langKey)
                            .append(": " + pct + "% (")
                            .append(Component.translatable(lvlKey))
                            .append(")");
                },
                v -> {
                    double real = min + v * (max - min);
                    setter.accept(real);
                    config.markCustom();
                    requestLiveRender();
                }
        ));
        return y + 24;
    }

    private int maybeAddSignedSlider(String q, int x, int y, int w, String langKey, String tipKey, String keywords,
                                     double currentVal, int accentColor,
                                     String lowKey, String midKey, String highKey, DoubleConsumer setter) {
        if (!matchesQuery(q, langKey, keywords)) return y;
        double norm = clamp01((currentVal + 1.0) * 0.5);
        scrollableWidgets.add(new ColoredTerrainSlider(
                x, y, w, 20, norm, accentColor,
                Component.translatable(tipKey),
                v -> {
                    double real = v * 2.0 - 1.0;
                    int pct = (int) Math.round(real * 100.0);
                    String wordKey = pct <= -25 ? lowKey : (pct >= 25 ? highKey : midKey);
                    String sign = pct > 0 ? "+" : "";
                    return Component.translatable(langKey)
                            .append(": " + sign + pct + "% (")
                            .append(Component.translatable(wordKey))
                            .append(")");
                },
                v -> {
                    double real = v * 2.0 - 1.0;
                    setter.accept(real);
                    config.markCustom();
                    requestLiveRender();
                }
        ));
        return y + 24;
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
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

    private void requestLiveRender() {
        long seed = getCurrentWorldSeed();
        lastKnownSeed = seed;
        double spanX = currentSpanX();
        double spanY = currentSpanY();
        latestRequest = new RenderRequest(viewMode, seed, config.copy(),
                centerX, currentCenterY(), centerZ, spanX, spanY, cameraYaw, cameraPitch);
        lastChangeMs = System.currentTimeMillis();
        dirtyDraft = true;
        needHdPass = true;
        pumpWorker();
    }

    private void pumpWorker() {
        if (!workerScheduled.compareAndSet(false, true)) return;
        worker.execute(() -> {
            try {
                while (true) {
                    RenderRequest req = latestRequest;
                    if (req == null) break;

                    if (dirtyDraft) {
                        dirtyDraft = false;
                        PreviewRenderer.RenderResult res = PreviewRenderer.renderTrueScale(
                                req.mode(), req.seed(), req.config(),
                                DRAFT_W, DRAFT_H, req.cx(), req.cy(), req.cz(),
                                req.spanX(), req.spanY(), req.yaw(), req.pitch(), true);
                        pendingResult = res;
                        continue;
                    }

                    if (needHdPass && (System.currentTimeMillis() - lastChangeMs) >= 90L) {
                        needHdPass = false;
                        // Refresh Spawn Point marker off-thread whenever seed/config changes
                        long sKey = req.seed() ^ ((long) req.config().contentHash() * 0x9E3779B97F4A7C15L);
                        if (sKey != lastSpawnKey) {
                            int[] sp = TerrainSimulator.findPreviewSpawnXZ(req.seed(), req.config());
                            spawnX = sp[0];
                            spawnZ = sp[1];
                            lastSpawnKey = sKey;
                        }
                        PreviewRenderer.RenderResult res = PreviewRenderer.renderTrueScale(
                                req.mode(), req.seed(), req.config(),
                                HD_W, HD_H, req.cx(), req.cy(), req.cz(),
                                req.spanX(), req.spanY(), req.yaw(), req.pitch(), false);
                        if (!dirtyDraft) {
                            pendingResult = res;
                        }
                        continue;
                    }
                    break;
                }
            } finally {
                workerScheduled.set(false);
                if (dirtyDraft) pumpWorker();
            }
        });
    }

    private void uploadPendingTextureIfReady() {
        PreviewRenderer.RenderResult res = pendingResult;
        if (res == null) return;
        pendingResult = null;
        lastStats = res.stats();

        DynamicTexture targetTex;
        if (res.isDraft()) {
            if (draftTexture == null) {
                draftTexture = new DynamicTexture(DRAFT_W, DRAFT_H, false);
                Minecraft.getInstance().getTextureManager().register(DRAFT_TEX_ID, draftTexture);
            }
            targetTex = draftTexture;
            showingHd = false;
        } else {
            if (hdTexture == null) {
                hdTexture = new DynamicTexture(HD_W, HD_H, false);
                Minecraft.getInstance().getTextureManager().register(HD_TEX_ID, hdTexture);
            }
            targetTex = hdTexture;
            showingHd = true;
        }

        NativeImage img = targetTex.getPixels();
        if (img != null) {
            int[] px = res.abgrPixels();
            int w = res.width();
            int h = res.height();
            for (int y = 0; y < h; y++) {
                int row = y * w;
                for (int x = 0; x < w; x++) {
                    img.setPixelRGBA(x, y, px[row + x]);
                }
            }
            targetTex.upload();
        }
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long seed = getCurrentWorldSeed();
        if (seed != lastKnownSeed) {
            recenterSideYOnTerrain();
            requestLiveRender();
        }
        // Smooth 3D turntable showcase spin when enabled
        if (viewMode == PreviewRenderer.ViewMode.VIEW_3D && autoRotate3D && !draggingPreview) {
            long now = System.currentTimeMillis();
            if (lastAutoTickMs > 0 && (now - lastAutoTickMs) >= 35L) {
                double dt = Math.min(0.12, (now - lastAutoTickMs) / 1000.0);
                lastAutoTickMs = now;
                cameraYaw += dt * 0.42;
                requestLiveRender();
            } else if (lastAutoTickMs == 0) {
                lastAutoTickMs = now;
            }
        }
        if (needHdPass && !dirtyDraft && (System.currentTimeMillis() - lastChangeMs) >= 95L) {
            pumpWorker();
        }
        uploadPendingTextureIfReady();

        Font font = Minecraft.getInstance().font;

        drawVanillaPanel(g, leftX, leftY, leftW, leftH);
        drawVanillaPanel(g, rightX, rightY + 20, rightW, rightH - 20);

        for (int i = 0; i < canvasOverlayStartIdx; i++) {
            fixedWidgets.get(i).render(g, mouseX, mouseY, partialTick);
        }

        g.enableScissor(leftX + 2, leftListTop, leftX + leftW - 2, leftListBottom);
        int scrollOffset = (int) Math.round(leftScroll);
        boolean mouseInLeftList = mouseX >= leftX + 2 && mouseX <= leftX + leftW - 10
                && mouseY >= leftListTop && mouseY <= leftListBottom;

        for (SectionLabel lbl : sectionLabels) {
            int ly = lbl.y() - scrollOffset;
            if (ly + 12 >= leftListTop && ly <= leftListBottom) {
                g.fill(leftX + 6, ly, leftX + 8, ly + 10, lbl.accentColor());
                g.fill(leftX + 8, ly + 10, leftX + leftW - 12, ly + 11, 0x44FFFFFF);
                g.drawString(font, lbl.text(), leftX + 12, ly + 1, lbl.accentColor(), false);
            }
        }

        Component activeTooltip = null;
        for (AbstractWidget w : scrollableWidgets) {
            int origY = w.getY();
            w.setY(origY - scrollOffset);
            if (w.getY() + w.getHeight() >= leftListTop && w.getY() <= leftListBottom) {
                w.render(g, mouseInLeftList ? mouseX : -1000, mouseInLeftList ? mouseY : -1000, partialTick);
                if (mouseInLeftList && w.isMouseOver(mouseX, mouseY) && w instanceof HasTooltip ht && ht.getHelpTooltip() != null) {
                    activeTooltip = ht.getHelpTooltip();
                }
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

        // Preview Canvas
        g.fill(canvasX - 1, canvasY - 1, canvasX + canvasW + 1, canvasY + canvasH + 1, 0xFF5A5A5A);
        g.fill(canvasX, canvasY, canvasX + canvasW, canvasY + canvasH, 0xFF10131A);

        if (showingHd && hdTexture != null) {
            g.blit(HD_TEX_ID, canvasX, canvasY, canvasW, canvasH, 0, 0, HD_W, HD_H, HD_W, HD_H);
        } else if (draftTexture != null) {
            g.blit(DRAFT_TEX_ID, canvasX, canvasY, canvasW, canvasH, 0, 0, DRAFT_W, DRAFT_H, DRAFT_W, DRAFT_H);
        }

        // Canvas overlay toolbar buttons (Close / Mid / Wide / Random / + / - / 3D buttons)
        for (int i = canvasOverlayStartIdx; i < fixedWidgets.size(); i++) {
            AbstractWidget w = fixedWidgets.get(i);
            w.render(g, mouseX, mouseY, partialTick);
            if (w.isMouseOver(mouseX, mouseY) && w instanceof HasTooltip ht && ht.getHelpTooltip() != null) {
                activeTooltip = ht.getHelpTooltip();
            }
        }

        lastSteveHitX = -1000;
        lastSteveHitY = -1000;
        lastSpawnHitX = -1000;
        lastSpawnHitY = -1000;

        double spanX = currentSpanX();
        double spanY = currentSpanY();

        if (viewMode == PreviewRenderer.ViewMode.TOP_DOWN) {
            drawScaleBar(g, font, spanX);
            drawTopDownSpawnMarker(g, font, mouseX, mouseY, spanX, spanY);
            drawTopDownSteveMarker(g, font, mouseX, mouseY, seed, spanX, spanY);
            drawTopDownLegendOverlay(g, font);
            if (isMouseInCanvas(mouseX, mouseY) && !draggingPlayer) {
                drawTopDownHoverOverlay(g, font, mouseX, mouseY, seed, spanX, spanY);
            }
        } else if (viewMode == PreviewRenderer.ViewMode.SIDE_VIEW || viewMode == PreviewRenderer.ViewMode.UNDERGROUND_ORES) {
            boolean oreMode = (viewMode == PreviewRenderer.ViewMode.UNDERGROUND_ORES);
            double cy = currentCenterY();
            double minY = cy - spanY * 0.5;
            double maxY = cy + spanY * 0.5;

            drawScaleBar(g, font, spanX);
            drawSideRulerTicks(g, font, minY, maxY);
            drawTrueScaleSideSteve(g, font, mouseX, mouseY, seed, spanX, minY, maxY, oreMode);
            if (oreMode) drawOreLegendOverlay(g, font);
            else drawSideLegendOverlay(g, font);

            if (isMouseInCanvas(mouseX, mouseY) && !draggingPlayer) {
                drawSideHoverOverlay(g, font, mouseX, mouseY, seed, spanX, minY, maxY, oreMode);
            }
        } else {
            // 3D WIDE TRUE-PROPORTION DIORAMA (badge cleanly inside canvas top-left, scrolling if narrow!)
            int spanInt = (int) Math.round(view3DSpan);
            int chunks = Math.max(1, (int) Math.round(view3DSpan / 16.0));
            String badge3d = Component.translatable("perfectterrain.scale.3d_area",
                    spanInt, spanInt, chunks, chunks).getString();
            int maxBadgeW = Math.max(40, canvasW - 12);
            int badgeBoxW = Math.min(maxBadgeW, font.width(badge3d)) + 6;
            g.fill(canvasX + 3, canvasY + 3, canvasX + 3 + badgeBoxW, canvasY + 15, 0xCC0A0C10);
            drawScrollingText(g, font, badge3d, canvasX + 6, canvasY + 5, badgeBoxW - 6, 0xFFFFE878, false);

            String ctrlHint = Component.translatable("perfectterrain.hint.3d").getString();
            int maxHintW = Math.max(40, canvasW - 12);
            int hintBoxW = Math.min(maxHintW, font.width(ctrlHint)) + 6;
            g.fill(canvasX + 3, canvasY + canvasH - 27, canvasX + 3 + hintBoxW, canvasY + canvasH - 16, 0xBB0A0C10);
            drawScrollingText(g, font, ctrlHint, canvasX + 6, canvasY + canvasH - 25, hintBoxW - 6, 0xFFD8E8FF, false);
            draw3DLegendOverlay(g, font);
        }

        if (!config.enabled) {
            String offMsg = Component.translatable("perfectterrain.toggle.disabled").getString();
            int tw = font.width(offMsg) + 12;
            int bx = canvasX + (canvasW - tw) / 2;
            int by = canvasY + (canvasH - 18) / 2;
            g.fill(bx, by, bx + tw, by + 18, 0xDD1A1A1A);
            g.renderOutline(bx, by, tw, 18, 0xFFFF5555);
            g.drawString(font, offMsg, bx + 6, by + 5, 0xFFFF7777, true);
        }

        // Bottom Stats / Status Bar (auto-scrolls smoothly inside panel bounds at any GUI scale!)
        int statsY = canvasY + canvasH + 7;
        Component bottomLine;
        int bottomColor = 0xFFE4E4E4;
        if (!statusText.isEmpty() && System.currentTimeMillis() < statusExpireMs) {
            bottomLine = Component.literal(statusText);
            bottomColor = 0xFF7CFC7C;
        } else {
            bottomLine = switch (viewMode) {
                case TOP_DOWN -> Component.translatable("perfectterrain.stats.top",
                        lastStats.oceanPercent(), 100 - lastStats.oceanPercent(), lastStats.peakY(), lastStats.seaLevel());
                case SIDE_VIEW -> Component.translatable("perfectterrain.stats.side_1to1",
                        (int) Math.round(spanX), (int) Math.round(spanY), lastStats.peakY(), lastStats.seaLevel());
                case UNDERGROUND_ORES -> Component.translatable("perfectterrain.stats.ores",
                        String.format(Locale.ROOT, "%.1f", TerrainSimulator.oreChanceMultiplier(config)),
                        (int) Math.round(config.caveDensity * 100.0));
                case VIEW_3D -> Component.translatable("perfectterrain.stats.3d",
                        lastStats.oceanPercent(), lastStats.peakY(), lastStats.seaLevel());
            };
        }
        drawScrollingText(g, font, bottomLine.getString(), rightX + 6, statsY, Math.max(20, rightW - 12), bottomColor, false);

        if (activeTooltip != null) {
            List<FormattedCharSequence> lines = font.split(activeTooltip, 190);
            g.renderTooltip(font, lines, mouseX, mouseY);
        }
    }

    /** Draws a dynamic architectural Minecraft scale bar (`|=== 16 blok (1 Chunk) ===|`) at top-left of canvas. */
    private void drawScaleBar(GuiGraphics g, Font font, double worldSpanX) {
        double pxPerBlock = canvasW / Math.max(1.0, worldSpanX);
        int[] candidates = {4, 8, 16, 32, 64, 128, 256, 512, 1024};
        int chosen = 16;
        for (int c : candidates) {
            double px = c * pxPerBlock;
            if (px >= 34 && px <= 96) {
                chosen = c;
                break;
            }
            if (px < 34) chosen = c;
        }
        int barPx = Math.max(16, Math.min(110, (int) Math.round(chosen * pxPerBlock)));
        String label = chosen >= 16 && (chosen % 16 == 0)
                ? Component.translatable("perfectterrain.scale.chunks", chosen, chosen / 16).getString()
                : Component.translatable("perfectterrain.scale.blocks", chosen).getString();

        int tw = font.width(label);
        int boxW = Math.max(barPx + 8, tw + 8);
        int bx = canvasX + 3;
        int by = canvasY + 3;
        g.fill(bx, by, bx + boxW, by + 18, 0xBB0A0C10);
        g.drawString(font, label, bx + 4, by + 2, 0xFFFFFFFF, false);
        int ry = by + 13;
        g.fill(bx + 4, ry, bx + 4 + barPx, ry + 2, 0xFFFFE866);
        g.fill(bx + 4, ry - 2, bx + 5, ry + 3, 0xFFFFE866);
        g.fill(bx + 3 + barPx, ry - 2, bx + 4 + barPx, ry + 3, 0xFFFFE866);
    }

    /** Draws dynamic Y elevation labels along left edge for the exact visible [minY, maxY] 1:1 window. */
    private void drawSideRulerTicks(GuiGraphics g, Font font, double minY, double maxY) {
        int step = (maxY - minY) <= 70 ? 16 : ((maxY - minY) <= 160 ? 32 : 64);
        int first = (int) (Math.ceil(minY / step) * step);
        boolean showSea = (config.seaLevel >= minY + 4 && config.seaLevel <= maxY - 4);
        // Prevent "Y=64" from overlapping "Sea 63" on the ruler!
        int seaClearance = Math.max(6, (int) Math.round((maxY - minY) * 0.095));
        for (int y = first; y <= maxY; y += step) {
            if (showSea && Math.abs(y - config.seaLevel) <= seaClearance) continue;
            drawYTick(g, font, "Y=" + y, minY, maxY, y, y == 0 ? 0xFFFFFFFF : 0xFFD0D8E0);
        }
        if (showSea) {
            drawYTick(g, font, Component.translatable("perfectterrain.ruler.sea", config.seaLevel).getString(),
                    minY, maxY, config.seaLevel, 0xFF7CE8FF);
        }
    }

    private void drawYTick(GuiGraphics g, Font font, String text, double minY, double maxY, int targetY, int color) {
        double frac = 1.0 - (targetY - minY) / Math.max(1.0, maxY - minY);
        int py = canvasY + (int) Math.round(frac * canvasH);
        if (py < canvasY + 24 || py > canvasY + canvasH - 22) return;
        int tw = font.width(text);
        g.fill(canvasX + 2, py - 4, canvasX + 6 + tw, py + 5, 0xAA000000);
        g.drawString(font, text, canvasX + 4, py - 3, color, false);
    }

    /**
     * Draws Steve at EXACT 1:1 TRUE BLOCK SCALE (0.65 wide x 1.85 tall blocks!)
     * with a crisp golden pointer arrow right above his head so he's always easy to spot & drag
     * without ever faking his real height!
     */
    private void drawTrueScaleSideSteve(GuiGraphics g, Font font, int mouseX, int mouseY,
                                        long seed, double worldSpanX, double minY, double maxY, boolean oreMode) {
        double wx = centerX + (playerFracX - 0.5) * worldSpanX;
        TerrainSimulator.ColumnSample col = TerrainSimulator.sampleColumn(seed, config, wx, centerZ);

        int defaultY = Math.max(col.surfaceY(), (!config.caveWorldMode && col.isOcean()) ? col.seaLevel() : col.surfaceY());
        int standY = playerFreeY ? playerCustomY : defaultY;

        double pxPerBlock = canvasW / Math.max(1.0, worldSpanX);
        int sx = canvasX + (int) Math.round(playerFracX * canvasW);
        double yFrac = 1.0 - (standY - minY) / Math.max(1.0, maxY - minY);
        int footY = canvasY + (int) Math.round(yFrac * canvasH);

        // True 1:1 proportional Steve pixel size!
        int steveH = Math.max(2, (int) Math.round(1.85 * pxPerBlock));
        int steveHalfW = Math.max(1, (int) Math.round(0.32 * pxPerBlock));

        // Clamp only the grab/pointer overlay if Steve scrolled off top/bottom
        boolean visibleY = (footY >= canvasY + 6 && footY <= canvasY + canvasH - 14);
        int pinY = Math.max(canvasY + 24, Math.min(canvasY + canvasH - 18, footY));

        lastSteveHitX = sx;
        lastSteveHitY = pinY - Math.max(8, steveH / 2);

        boolean hovered = draggingPlayer || (Math.abs(mouseX - lastSteveHitX) <= 18 && Math.abs(mouseY - lastSteveHitY) <= 18);

        if (visibleY) {
            // Draw EXACT true-scale 1.85-block Steve body!
            int topY = footY - steveH;
            if (steveH <= 4) {
                g.fill(sx - steveHalfW, topY, sx + steveHalfW, footY, 0xFF28E0F0);
                g.fill(sx - steveHalfW, topY, sx + steveHalfW, topY + 1, 0xFFE6B08A);
            } else {
                int legH = Math.max(1, (int) Math.round(steveH * 0.38));
                int torsoH = Math.max(1, (int) Math.round(steveH * 0.34));
                int headTop = topY;
                int torsoTop = footY - legH - torsoH;
                g.fill(sx - steveHalfW, footY - legH, sx + steveHalfW, footY, 0xFF2C47A8);       // Blue legs
                g.fill(sx - steveHalfW, torsoTop, sx + steveHalfW, footY - legH, 0xFF28C4D4);    // Cyan shirt
                g.fill(sx - steveHalfW, headTop, sx + steveHalfW, torsoTop, 0xFFE6B08A);         // Head
                g.fill(sx - steveHalfW, headTop, sx + steveHalfW, headTop + Math.max(1, steveH / 8), 0xFF4A2E1A); // Hair
            }
            // Crisp downward golden pointer arrow right above true-scale Steve so you see him at any zoom!
            int arrowTipY = topY - 2;
            g.fill(sx, arrowTipY - 1, sx + 1, arrowTipY, 0xFFFFE855);
            g.fill(sx - 1, arrowTipY - 3, sx + 2, arrowTipY - 1, 0xFFFFE855);
            g.fill(sx - 2, arrowTipY - 5, sx + 3, arrowTipY - 3, 0xFFFFE855);
        }

        // Contextual true-scale measurement badge
        String badge;
        if (standY < col.surfaceY() - 1 && TerrainSimulator.isCave(seed, config, wx, standY, centerZ, col.surfaceY())) {
            int top = standY;
            while (top < col.surfaceY() && top - standY < 180 && TerrainSimulator.isCave(seed, config, wx, top + 1, centerZ, col.surfaceY())) top++;
            int bot = standY;
            while (bot > -58 && standY - bot < 180 && TerrainSimulator.isCave(seed, config, wx, bot - 1, centerZ, col.surfaceY())) bot--;
            int caveH = Math.max(2, top - bot + 1);
            badge = Component.translatable("perfectterrain.steve.cave", standY, caveH, Math.max(1, caveH / 2)).getString();
        } else if (!config.caveWorldMode && standY <= col.seaLevel() && col.surfaceY() < col.seaLevel()) {
            int depth = Math.max(1, col.seaLevel() - col.surfaceY());
            badge = Component.translatable("perfectterrain.steve.water", standY, depth).getString();
        } else {
            int peakDiff = Math.max(0, lastStats.peakY() - standY);
            badge = Component.translatable("perfectterrain.steve.surface", standY, peakDiff).getString();
        }

        int bw = font.width(badge);
        int bx = Math.max(canvasX + 2, Math.min(canvasX + canvasW - bw - 6, sx - bw / 2 - 2));
        int by = Math.max(canvasY + 21, Math.min(canvasY + canvasH - 28, pinY - steveH - 20));
        g.fill(bx, by, bx + bw + 5, by + 11, (draggingPlayer || hovered) ? 0xEE352A00 : 0xCC0D1016);
        g.renderOutline(bx, by, bw + 5, 11, (draggingPlayer || hovered) ? 0xFFFFFF55 : 0xAAFFE878);
        g.drawString(font, badge, bx + 3, by + 2, 0xFFFFF4A8, false);
    }

    /**
     * Draws a draggable emerald beacon marker at the Spawn Point on the Top-Down map.
     * - Custom Spawn OFF: shows the auto-calculated preview spawn (drag it anytime to lock a custom spawn!).
     * - Custom Spawn ON: gold-rimmed emerald pin locked to (customSpawnX, customSpawnZ) — player spawns here in-game!
     */
    private void drawTopDownSpawnMarker(GuiGraphics g, Font font, int mouseX, int mouseY, double spanX, double spanZ) {
        int activeX = config.customSpawnEnabled ? config.customSpawnX : spawnX;
        int activeZ = config.customSpawnEnabled ? config.customSpawnZ : spawnZ;
        double normX = 0.5 + (activeX - centerX) / Math.max(1.0, spanX);
        double normZ = 0.5 + (activeZ - centerZ) / Math.max(1.0, spanZ);
        if (normX < 0.02 || normX > 0.98 || normZ < 0.06 || normZ > 0.92) return;
        int sx = canvasX + (int) Math.round(normX * canvasW);
        int sy = canvasY + (int) Math.round(normZ * canvasH);
        lastSpawnHitX = sx;
        lastSpawnHitY = sy;

        boolean hovered = draggingSpawn || (Math.abs(mouseX - sx) <= 10 && Math.abs(mouseY - sy) <= 10);
        int outerBorder = (draggingSpawn || hovered) ? 0xFFFFFF55 : (config.customSpawnEnabled ? 0xFFFFD84A : 0xCC0A1812);
        int innerFill = config.customSpawnEnabled ? 0xFF28F078 : 0xFF32C87A;
        g.fill(sx - 5, sy - 5, sx + 6, sy + 6, outerBorder);
        g.fill(sx - 3, sy - 3, sx + 4, sy + 4, innerFill);
        g.fill(sx - 1, sy - 1, sx + 2, sy + 2, 0xFFFFFFFF);

        if (hovered) {
            String modeKey = config.customSpawnEnabled ? "perfectterrain.hover.spawn_custom" : "perfectterrain.hover.spawn_auto";
            String tag = Component.translatable(modeKey, activeX, activeZ).getString();
            int tw = font.width(tag);
            int bx = Math.max(canvasX + 2, Math.min(canvasX + canvasW - tw - 6, sx - tw / 2 - 2));
            int by = Math.max(canvasY + 21, sy - 18);
            g.fill(bx, by, bx + tw + 5, by + 11, 0xDD0A1410);
            g.renderOutline(bx, by, tw + 5, 11, config.customSpawnEnabled ? 0xFFFFD84A : 0xFF32E87A);
            g.drawString(font, tag, bx + 3, by + 2, config.customSpawnEnabled ? 0xFFFFF4A8 : 0xFF98FFC0, false);
        }
    }

    private void drawTopDownSteveMarker(GuiGraphics g, Font font, int mouseX, int mouseY,
                                        long seed, double spanX, double spanZ) {
        int sx = canvasX + (int) Math.round(playerFracX * canvasW);
        int sy = canvasY + (int) Math.round(playerFracZ * canvasH);
        sx = Math.max(canvasX + 6, Math.min(canvasX + canvasW - 6, sx));
        sy = Math.max(canvasY + 22, Math.min(canvasY + canvasH - 18, sy));
        lastSteveHitX = sx;
        lastSteveHitY = sy;

        boolean hovered = draggingPlayer || (Math.abs(mouseX - sx) <= 10 && Math.abs(mouseY - sy) <= 10);
        int border = hovered ? 0xFFFFFF55 : 0xFFFFFFFF;
        g.fill(sx - 4, sy - 4, sx + 4, sy + 4, border);
        g.fill(sx - 3, sy - 3, sx + 3, sy + 3, 0xFFD8A27A);
        g.fill(sx - 3, sy - 3, sx + 3, sy - 1, 0xFF4A2E1A);
        g.fill(sx - 2, sy, sx - 1, sy + 1, 0xFF202060);
        g.fill(sx + 1, sy, sx + 2, sy + 1, 0xFF202060);

        if (hovered) {
            double wx = centerX + (playerFracX - 0.5) * spanX;
            double wz = centerZ + (playerFracZ - 0.5) * spanZ;
            TerrainSimulator.ColumnSample col = TerrainSimulator.sampleColumn(seed, config, wx, wz);
            String tag = Component.translatable("perfectterrain.hover.steve",
                    col.surfaceY(),
                    getLocalizedBiomeName(col.biomeId(), BiomePalette.get(col.biomeId()).defaultName())).getString();
            int tw = font.width(tag);
            int bx = Math.max(canvasX + 2, Math.min(canvasX + canvasW - tw - 6, sx - tw / 2 - 2));
            int by = Math.max(canvasY + 21, sy - 17);
            g.fill(bx, by, bx + tw + 5, by + 11, 0xCC0D1016);
            g.renderOutline(bx, by, tw + 5, 11, 0xFFFFE855);
            g.drawString(font, tag, bx + 3, by + 2, 0xFFFFF2A0, false);
        }
    }

    private void drawVanillaPanel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xB4101012);
        g.fill(x, y, x + w, y + 1, 0xFF5A5A5A);
        g.fill(x, y + h - 1, x + w, y + h, 0xFF242424);
        g.fill(x, y, x + 1, y + h, 0xFF5A5A5A);
        g.fill(x + w - 1, y, x + w, y + h, 0xFF242424);
    }

    /**
     * Smooth ping-pong scrolling text inside a scissor clip (matches vanilla AbstractWidget.renderScrollingString)
     * so long labels NEVER get cut off at any GUI scale (2x, 3x, 4x).
     */
    private static void drawScrollingText(GuiGraphics g, Font font, String text,
                                          int x, int y, int maxW, int color, boolean shadow) {
        if (maxW <= 4) return;
        int tw = font.width(text);
        if (tw <= maxW) {
            g.drawString(font, text, x, y, color, shadow);
            return;
        }
        int overflow = tw - maxW;
        double seconds = System.currentTimeMillis() / 1000.0;
        double duration = Math.max(overflow * 0.08, 3.0);
        double phase = Math.sin((Math.PI / 2.0) * Math.cos((Math.PI * 2.0) * seconds / duration)) / 2.0 + 0.5;
        int offset = (int) Math.round(phase * overflow);
        g.enableScissor(x, y - 1, x + maxW, y + 11);
        g.drawString(font, text, x - offset, y, color, shadow);
        g.disableScissor();
    }

    private void drawLegendRow(GuiGraphics g, Font font, int[] colors, String[] labels) {
        int stripH = 14;
        int sy = canvasY + canvasH - stripH;
        g.fill(canvasX, sy, canvasX + canvasW, canvasY + canvasH, 0xD00B0D12);

        int totalW = 0;
        for (int i = 0; i < colors.length; i++) {
            totalW += 13 + font.width(labels[i]);
        }
        int availW = Math.max(20, canvasW - 8);
        int scrollOffset = 0;
        if (totalW > availW) {
            int overflow = totalW - availW;
            double seconds = System.currentTimeMillis() / 1000.0;
            double duration = Math.max(overflow * 0.075, 3.2);
            double phase = Math.sin((Math.PI / 2.0) * Math.cos((Math.PI * 2.0) * seconds / duration)) / 2.0 + 0.5;
            scrollOffset = (int) Math.round(phase * overflow);
        }

        g.enableScissor(canvasX + 2, sy, canvasX + canvasW - 2, sy + stripH);
        int cx = canvasX + 5 - scrollOffset;
        for (int i = 0; i < colors.length; i++) {
            int labelW = font.width(labels[i]);
            g.fill(cx, sy + 4, cx + 6, sy + 10, 0xFF000000 | colors[i]);
            g.drawString(font, labels[i], cx + 8, sy + 3, 0xFFE6E6E6, false);
            cx += 13 + labelW;
        }
        g.disableScissor();
    }

    private void drawTopDownLegendOverlay(GuiGraphics g, Font font) {
        if (config.caveWorldMode) {
            drawLegendRow(g, font,
                    new int[]{0x7A808E, 0x33394D, 0x161924, 0xFFE866},
                    new String[]{
                            Component.translatable("perfectterrain.legend.stone").getString(),
                            Component.translatable("perfectterrain.legend.cave").getString(),
                            Component.translatable("perfectterrain.legend.deep").getString(),
                            Component.translatable("perfectterrain.legend.slice").getString()
                    });
        } else {
            drawLegendRow(g, font,
                    new int[]{0x2658A8, 0x3B8BF0, 0x6AA839, 0xF4F9FC, 0xFFE866},
                    new String[]{
                            Component.translatable("perfectterrain.legend.ocean").getString(),
                            Component.translatable("perfectterrain.legend.river").getString(),
                            Component.translatable("perfectterrain.legend.land").getString(),
                            Component.translatable("perfectterrain.legend.peak").getString(),
                            Component.translatable("perfectterrain.legend.slice").getString()
                    });
        }
    }

    private void drawSideLegendOverlay(GuiGraphics g, Font font) {
        drawLegendRow(g, font,
                new int[]{0x6AA839, 0x2D7BE6, 0x84888F, 0x181B24, 0xFFE84A},
                new String[]{
                        Component.translatable("perfectterrain.legend.surface").getString(),
                        Component.translatable("perfectterrain.legend.water").getString(),
                        Component.translatable("perfectterrain.legend.stone").getString(),
                        Component.translatable("perfectterrain.legend.cave").getString(),
                        Component.translatable("perfectterrain.legend.steve").getString()
                });
    }

    private void draw3DLegendOverlay(GuiGraphics g, Font font) {
        drawLegendRow(g, font,
                new int[]{0x6AA839, 0x58B4FF, 0x6F737B, 0x10121A, 0xFFE84A},
                new String[]{
                        Component.translatable("perfectterrain.legend.surface").getString(),
                        Component.translatable("perfectterrain.legend.water").getString(),
                        Component.translatable("perfectterrain.legend.stone").getString(),
                        Component.translatable("perfectterrain.legend.cave").getString(),
                        Component.translatable("perfectterrain.legend.steve").getString()
                });
    }

    private static String getLocalizedOreName(TerrainSimulator.OreType ore) {
        if (ore == TerrainSimulator.OreType.NONE) return "";
        String key = "perfectterrain.ore." + ore.name().toLowerCase(Locale.ROOT);
        String translated = Component.translatable(key).getString();
        return translated.equals(key) ? ore.label : translated;
    }

    private void drawOreLegendOverlay(GuiGraphics g, Font font) {
        TerrainSimulator.OreType[] ores = {
                TerrainSimulator.OreType.COAL, TerrainSimulator.OreType.COPPER,
                TerrainSimulator.OreType.IRON, TerrainSimulator.OreType.GOLD,
                TerrainSimulator.OreType.LAPIS, TerrainSimulator.OreType.REDSTONE,
                TerrainSimulator.OreType.DIAMOND, TerrainSimulator.OreType.EMERALD
        };
        int[] cols = new int[ores.length];
        String[] names = new String[ores.length];
        for (int i = 0; i < ores.length; i++) {
            cols[i] = ores[i].rgb;
            names[i] = getLocalizedOreName(ores[i]);
        }
        drawLegendRow(g, font, cols, names);
    }

    private static String getLocalizedBiomeName(String biomeId, String fallback) {
        String key = "biome." + biomeId.replace(':', '.');
        String translated = Component.translatable(key).getString();
        return translated.equals(key) ? fallback : translated;
    }

    private void drawTopDownHoverOverlay(GuiGraphics g, Font font, int mouseX, int mouseY,
                                         long seed, double spanX, double spanZ) {
        double normX = (mouseX - canvasX) / (double) Math.max(1, canvasW);
        double normY = (mouseY - canvasY) / (double) Math.max(1, canvasH);
        double wx = centerX + (normX - 0.5) * spanX;
        double wz = centerZ + (normY - 0.5) * spanZ;
        TerrainSimulator.ColumnSample sample = TerrainSimulator.sampleColumn(seed, config, wx, wz);
        String bName = getLocalizedBiomeName(sample.biomeId(), BiomePalette.get(sample.biomeId()).defaultName());
        Component info = Component.translatable("perfectterrain.hover.format",
                (int) Math.round(wx), (int) Math.round(wz), sample.surfaceY(), bName);
        String text = info.getString();
        int maxW = Math.max(30, canvasW - 10);
        int boxW = Math.min(maxW, font.width(text)) + 6;
        int boxY = canvasY + canvasH - 28;
        g.fill(canvasX + 2, boxY, canvasX + 2 + boxW, boxY + 12, 0xCC000000);
        drawScrollingText(g, font, text, canvasX + 5, boxY + 2, boxW - 6, 0xFFFFFFFF, false);
    }

    private void drawSideHoverOverlay(GuiGraphics g, Font font, int mouseX, int mouseY,
                                      long seed, double spanX, double minY, double maxY, boolean oreMode) {
        double normX = (mouseX - canvasX) / (double) Math.max(1, canvasW);
        double normY = (mouseY - canvasY) / (double) Math.max(1, canvasH);
        double wx = centerX + (normX - 0.5) * spanX;
        int wy = (int) Math.floor(maxY - normY * (maxY - minY));
        TerrainSimulator.ColumnSample col = TerrainSimulator.sampleColumn(seed, config, wx, centerZ);

        String what;
        if (wy < -64) what = Component.translatable("perfectterrain.block.void").getString();
        else if (wy > col.surfaceY()) {
            what = (!config.caveWorldMode && wy <= col.seaLevel())
                    ? Component.translatable("perfectterrain.legend.water").getString()
                    : Component.translatable("perfectterrain.block.sky").getString();
        } else if (wy <= -60) {
            what = Component.translatable("perfectterrain.block.bedrock").getString();
        } else if (TerrainSimulator.isCave(seed, config, wx, wy, centerZ, col.surfaceY())) {
            what = Component.translatable("perfectterrain.legend.cave").getString();
        } else if (oreMode) {
            int gx = Math.floorDiv((int) Math.floor(wx), 2) * 2;
            int gy = Math.floorDiv(wy, 2) * 2;
            TerrainSimulator.OreType ore = TerrainSimulator.sampleOre(seed, config,
                    gx, gy, (int) Math.round(centerZ), col.biomeId());
            what = ore != TerrainSimulator.OreType.NONE ? getLocalizedOreName(ore)
                    : Component.translatable(wy > 0 ? "perfectterrain.legend.stone" : "perfectterrain.legend.deepslate").getString();
        } else if (wy >= col.surfaceY() - 1) {
            what = getLocalizedBiomeName(col.biomeId(), BiomePalette.get(col.biomeId()).defaultName());
        } else {
            what = Component.translatable(wy > 0 ? "perfectterrain.legend.stone" : "perfectterrain.legend.deepslate").getString();
        }

        Component info = Component.translatable("perfectterrain.hover.side", (int) Math.floor(wx), wy, what);
        String text = info.getString();
        int maxW = Math.max(30, canvasW - 10);
        int boxW = Math.min(maxW, font.width(text)) + 6;
        int boxY = canvasY + canvasH - 28;
        g.fill(canvasX + 2, boxY, canvasX + 2 + boxW, boxY + 12, 0xCC000000);
        drawScrollingText(g, font, text, canvasX + 5, boxY + 2, boxW - 6, 0xFFFFFFFF, false);
    }

    private boolean isMouseInCanvas(double mouseX, double mouseY) {
        return mouseX >= canvasX && mouseX <= canvasX + canvasW
                && mouseY >= canvasY && mouseY <= canvasY + canvasH;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!this.visible || !this.active) return false;

        if (topInputBox != null && !topInputBox.isMouseOver(mouseX, mouseY)) {
            topInputBox.setFocused(false);
        }
        if (shareCodeBox != null && !shareCodeBox.isMouseOver(mouseX, mouseY)) {
            shareCodeBox.setFocused(false);
        }

        for (int i = fixedWidgets.size() - 1; i >= 0; i--) {
            AbstractWidget w = fixedWidgets.get(i);
            if (w.mouseClicked(mouseX, mouseY, button)) {
                focusedChild = w;
                if (w == topInputBox) topInputBox.setFocused(true);
                if (w == shareCodeBox) shareCodeBox.setFocused(true);
                this.setFocused(true);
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
                boolean hit = w.mouseClicked(mouseX, mouseY, button);
                w.setY(origY);
                if (hit) {
                    focusedChild = w;
                    this.setFocused(true);
                    return true;
                }
            }
        }

        // Grab draggable Spawn Pin on Top-Down map (dragging automatically enables Custom Spawn!)
        if (button == 0 && isMouseInCanvas(mouseX, mouseY) && viewMode == PreviewRenderer.ViewMode.TOP_DOWN) {
            if (Math.abs(mouseX - lastSpawnHitX) <= 13 && Math.abs(mouseY - lastSpawnHitY) <= 13) {
                draggingSpawn = true;
                config.customSpawnEnabled = true;
                focusedChild = null;
                this.setFocused(true);
                return true;
            }
        }

        // Grab draggable true-scale Steve (generous hitbox around Steve + his label so he's always easy to grab!)
        if (button == 0 && isMouseInCanvas(mouseX, mouseY) && viewMode != PreviewRenderer.ViewMode.VIEW_3D) {
            if (Math.abs(mouseX - lastSteveHitX) <= 22 && Math.abs(mouseY - lastSteveHitY) <= 24) {
                draggingPlayer = true;
                focusedChild = null;
                this.setFocused(true);
                return true;
            }
        }

        // Right-click: 3D = Pan across terrain; Top-Down = focus camera on clicked spot (for 3D/Side inspection!); Side/Ores = snap Steve to surface
        if ((button == 1 || button == 2) && isMouseInCanvas(mouseX, mouseY)) {
            if (viewMode == PreviewRenderer.ViewMode.VIEW_3D) {
                draggingPreview = true;
                panning3D = true;
                lastDragMouseX = mouseX;
                lastDragMouseY = mouseY;
                focusedChild = null;
                return true;
            }
            if (viewMode == PreviewRenderer.ViewMode.TOP_DOWN) {
                double normX = (mouseX - canvasX) / Math.max(1.0, canvasW);
                double normY = (mouseY - canvasY) / Math.max(1.0, canvasH);
                centerX += (normX - 0.5) * currentSpanX();
                centerZ += (normY - 0.5) * currentSpanY();
                playerFracX = 0.50;
                playerFracZ = 0.50;
                recenterSideYOnTerrain();
                requestLiveRender();
                return true;
            }
            playerFreeY = false;
            return true;
        }

        if (button == 0 && isMouseInCanvas(mouseX, mouseY)) {
            draggingPreview = true;
            panning3D = (viewMode == PreviewRenderer.ViewMode.VIEW_3D && net.minecraft.client.gui.screens.Screen.hasShiftDown());
            lastDragMouseX = mouseX;
            lastDragMouseY = mouseY;
            focusedChild = null;
            return true;
        }

        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingScrollbar) {
            updateScrollFromMouseY(mouseY);
            return true;
        }
        if (draggingSpawn && viewMode == PreviewRenderer.ViewMode.TOP_DOWN) {
            double normX = Math.max(0.03, Math.min(0.97, (mouseX - canvasX) / Math.max(1.0, canvasW)));
            double normZ = Math.max(0.06, Math.min(0.90, (mouseY - canvasY) / Math.max(1.0, canvasH)));
            config.customSpawnEnabled = true;
            config.customSpawnX = (int) Math.round(centerX + (normX - 0.5) * currentSpanX());
            config.customSpawnZ = (int) Math.round(centerZ + (normZ - 0.5) * currentSpanY());
            return true;
        }
        if (draggingPlayer) {
            playerFracX = Math.max(0.05, Math.min(0.95, (mouseX - canvasX) / Math.max(1.0, canvasW)));
            if (viewMode == PreviewRenderer.ViewMode.TOP_DOWN) {
                playerFracZ = Math.max(0.08, Math.min(0.88, (mouseY - canvasY) / Math.max(1.0, canvasH)));
            } else {
                double spanX = currentSpanX();
                double spanY = currentSpanY();
                double cy = currentCenterY();
                double minY = cy - spanY * 0.5;
                double maxY = cy + spanY * 0.5;
                double normY = Math.max(0.04, Math.min(0.94, (mouseY - canvasY) / Math.max(1.0, canvasH)));
                int targetY = (int) Math.round(maxY - normY * spanY);
                double wx = centerX + (playerFracX - 0.5) * spanX;
                int surfY = TerrainSimulator.sampleColumn(getCurrentWorldSeed(), config, wx, centerZ).surfaceY();
                if (Math.abs(targetY - surfY) <= Math.max(3, (int) (spanY * 0.05))) {
                    playerFreeY = false;
                } else {
                    playerFreeY = true;
                    playerCustomY = Math.max(-62, Math.min(316, targetY));
                }
            }
            return true;
        }
        if (draggingPreview) {
            double dx = mouseX - lastDragMouseX;
            double dy = mouseY - lastDragMouseY;
            lastDragMouseX = mouseX;
            lastDragMouseY = mouseY;

            if (viewMode == PreviewRenderer.ViewMode.VIEW_3D) {
                if (panning3D) {
                    // Camera-aligned 3D panning (dragging right ALWAYS moves terrain right on screen!)
                    double blocksPerPx = (view3DSpan * 1.15) / Math.max(1, canvasW);
                    double moveRight = -dx * blocksPerPx;
                    double moveForward = -dy * blocksPerPx / Math.max(0.35, cameraPitch);
                    double cosY = Math.cos(cameraYaw);
                    double sinY = Math.sin(cameraYaw);
                    centerX += moveRight * cosY + moveForward * sinY;
                    centerZ += -moveRight * sinY + moveForward * cosY;
                } else {
                    cameraYaw += dx * 0.013;
                    cameraPitch = Math.max(0.28, Math.min(0.86, cameraPitch + dy * 0.0055));
                }
            } else if (viewMode == PreviewRenderer.ViewMode.TOP_DOWN) {
                centerX -= dx * (currentSpanX() / Math.max(1, canvasW));
                centerZ -= dy * (currentSpanY() / Math.max(1, canvasH));
            } else {
                // Side View & Ores View: pan BOTH left/right AND up/down in true 1:1 block space!
                double bpp = currentSpanX() / Math.max(1, canvasW);
                centerX -= dx * bpp;
                if (viewMode == PreviewRenderer.ViewMode.UNDERGROUND_ORES) {
                    oresCenterY = Math.max(-45.0, Math.min(240.0, oresCenterY + dy * bpp));
                } else {
                    sideCenterY = Math.max(-40.0, Math.min(280.0, sideCenterY + dy * bpp));
                }
            }
            requestLiveRender();
            return true;
        }
        if (focusedChild != null) {
            int scrollOffset = scrollableWidgets.contains(focusedChild) ? (int) Math.round(leftScroll) : 0;
            int origY = focusedChild.getY();
            focusedChild.setY(origY - scrollOffset);
            boolean handled = focusedChild.mouseDragged(mouseX, mouseY, button, dragX, dragY);
            focusedChild.setY(origY);
            return handled;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (draggingSpawn) {
            draggingSpawn = false;
            showStatus(Component.translatable("perfectterrain.status.custom_spawn",
                    config.customSpawnX, config.customSpawnZ).getString());
            rebuildScrollableOnly();
        }
        draggingScrollbar = false;
        draggingPreview = false;
        panning3D = false;
        draggingPlayer = false;
        if (focusedChild != null && focusedChild != topInputBox && focusedChild != shareCodeBox) {
            int scrollOffset = scrollableWidgets.contains(focusedChild) ? (int) Math.round(leftScroll) : 0;
            int origY = focusedChild.getY();
            focusedChild.setY(origY - scrollOffset);
            focusedChild.mouseReleased(mouseX, mouseY, button);
            focusedChild.setY(origY);
            focusedChild = null;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= leftX && mouseX <= leftX + leftW && mouseY >= leftY && mouseY <= leftY + leftH) {
            leftScroll = Math.max(0.0, Math.min(leftMaxScroll, leftScroll - scrollY * 20.0));
            return true;
        }
        if (isMouseInCanvas(mouseX, mouseY)) {
            if (scrollY > 0) adjustZoom(0.84);
            else if (scrollY < 0) adjustZoom(1.19);
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (shareCodeBox != null && shareCodeBox.isFocused()) {
            if (keyCode == 257 || keyCode == 335) { // Enter / Numpad Enter
                applyShareCodeFromInputOrClipboard();
                return true;
            }
            return shareCodeBox.keyPressed(keyCode, scanCode, modifiers);
        }
        if (topInputBox != null && topInputBox.isFocused()) {
            if (leftMode == LeftMode.PRESETS && (keyCode == 257 || keyCode == 335)) {
                saveCurrentPresetFromInput();
                return true;
            }
            return topInputBox.keyPressed(keyCode, scanCode, modifiers);
        }
        // Easy keyboard navigation in 3D / Map views (Arrow keys or WASD when search box isn't focused!)
        if (viewMode == PreviewRenderer.ViewMode.VIEW_3D) {
            double step = view3DSpan * 0.10;
            double cosY = Math.cos(cameraYaw);
            double sinY = Math.sin(cameraYaw);
            if (keyCode == 263 || keyCode == 65) { // Left / A
                centerX -= step * cosY; centerZ += step * sinY; requestLiveRender(); return true;
            }
            if (keyCode == 262 || keyCode == 68) { // Right / D
                centerX += step * cosY; centerZ -= step * sinY; requestLiveRender(); return true;
            }
            if (keyCode == 265 || keyCode == 87) { // Up / W
                centerX -= step * sinY; centerZ -= step * cosY; requestLiveRender(); return true;
            }
            if (keyCode == 264 || keyCode == 83) { // Down / S
                centerX += step * sinY; centerZ += step * cosY; requestLiveRender(); return true;
            }
            if (keyCode == 81) { cameraYaw -= 0.18; requestLiveRender(); return true; } // Q rotate left
            if (keyCode == 69) { cameraYaw += 0.18; requestLiveRender(); return true; } // E rotate right
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (shareCodeBox != null && shareCodeBox.isFocused()) {
            return shareCodeBox.charTyped(codePoint, modifiers);
        }
        if (topInputBox != null && topInputBox.isFocused()) {
            return topInputBox.charTyped(codePoint, modifiers);
        }
        return super.charTyped(codePoint, modifiers);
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
        var texMgr = Minecraft.getInstance().getTextureManager();
        if (draftTexture != null) {
            texMgr.release(DRAFT_TEX_ID);
            draftTexture.close();
            draftTexture = null;
        }
        if (hdTexture != null) {
            texMgr.release(HD_TEX_ID);
            hdTexture.close();
            hdTexture = null;
        }
    }

    private interface HasTooltip {
        Component getHelpTooltip();
    }

    private static final class TabStyleButton extends Button {
        private final boolean selected;
        private final int accentColor;

        TabStyleButton(int x, int y, int width, int height, Component message,
                       boolean selected, int accentColor, Runnable onPress) {
            super(x, y, width, height, message, b -> onPress.run(), DEFAULT_NARRATION);
            this.selected = selected;
            this.accentColor = accentColor;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.renderWidget(g, mouseX, mouseY, partialTick);
            if (selected) {
                g.fill(this.getX() + 1, this.getY() + 1, this.getX() + this.width - 1, this.getY() + this.height - 1, 0x26FFFFFF);
                g.fill(this.getX() + 2, this.getY() + this.height - 2, this.getX() + this.width - 2, this.getY() + this.height, accentColor);
            }
        }

        @Override
        public void renderString(GuiGraphics g, Font font, int color) {
            this.renderScrollingString(g, font, 2, selected ? 0xFFFFFFFF : 0xFFC0C0C0);
        }
    }

    private static final class ColoredTerrainSlider extends AbstractSliderButton implements HasTooltip {
        private final int accentColor;
        private final Component helpTooltip;
        private final Function<Double, Component> labelFn;
        private final DoubleConsumer onChange;

        ColoredTerrainSlider(int x, int y, int width, int height, double initialValue,
                             int accentColor, Component helpTooltip,
                             Function<Double, Component> labelFn, DoubleConsumer onChange) {
            super(x, y, width, height, labelFn.apply(initialValue), initialValue);
            this.accentColor = accentColor;
            this.helpTooltip = helpTooltip;
            this.labelFn = labelFn;
            this.onChange = onChange;
        }

        @Override
        public Component getHelpTooltip() {
            return helpTooltip;
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.renderWidget(g, mouseX, mouseY, partialTick);
            int fillW = (int) Math.round((this.width - 4) * this.value);
            if (fillW > 0) {
                int tint = (0x48 << 24) | (accentColor & 0x00FFFFFF);
                g.fill(this.getX() + 2, this.getY() + 2, this.getX() + 2 + fillW, this.getY() + this.height - 2, tint);
                g.fill(this.getX() + 2, this.getY() + this.height - 3, this.getX() + 2 + fillW, this.getY() + this.height - 1, accentColor);
            }
            Font font = Minecraft.getInstance().font;
            this.renderScrollingString(g, font, 2, 0xFFFFFFFF);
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

    private static final class AccentButton extends Button implements HasTooltip {
        private final int textColor;
        private final Component helpTooltip;

        AccentButton(int x, int y, int width, int height, Component message,
                     int textColor, Component helpTooltip, Runnable onPress) {
            super(x, y, width, height, message, b -> onPress.run(), DEFAULT_NARRATION);
            this.textColor = textColor;
            this.helpTooltip = helpTooltip;
        }

        @Override
        public Component getHelpTooltip() {
            return helpTooltip;
        }

        @Override
        public void renderString(GuiGraphics g, Font font, int color) {
            this.renderScrollingString(g, font, 2, this.active ? textColor : 0xFFA0A0A0);
        }
    }

    private static final class BiomeToggleButton extends Button {
        private final int swatchRgb;
        private final boolean allowed;

        BiomeToggleButton(int x, int y, int width, int height,
                          String label, int swatchRgb, boolean allowed, Runnable onToggle) {
            super(x, y, width, height, Component.literal(label), b -> onToggle.run(), DEFAULT_NARRATION);
            this.swatchRgb = swatchRgb;
            this.allowed = allowed;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.renderWidget(g, mouseX, mouseY, partialTick);
            int sx = this.getX() + 4;
            int sy = this.getY() + 4;
            g.fill(sx - 1, sy - 1, sx + 11, sy + 11, 0xFF000000);
            g.fill(sx, sy, sx + 10, sy + 10, 0xFF000000 | swatchRgb);

            Font font = Minecraft.getInstance().font;
            String badge = Component.translatable(allowed ? "perfectterrain.state.on" : "perfectterrain.state.off").getString();
            int color = allowed ? 0xFF55FF55 : 0xFFFF5555;
            int bw = font.width(badge);
            g.drawString(font, badge, this.getX() + this.width - bw - 5, this.getY() + 5, color, true);
        }

        @Override
        public void renderString(GuiGraphics g, Font font, int color) {
            int textX = this.getX() + 18;
            String badge = Component.translatable(allowed ? "perfectterrain.state.on" : "perfectterrain.state.off").getString();
            int badgeReserve = font.width(badge) + 26;
            int maxW = Math.max(20, this.width - badgeReserve);
            String clipped = font.plainSubstrByWidth(this.getMessage().getString(), maxW);
            g.drawString(font, clipped, textX, this.getY() + (this.height - 8) / 2,
                    allowed ? color : 0xFF999999, true);
        }
    }
}
