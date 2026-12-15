package com.perfectterrain.core;

import java.util.stream.IntStream;

/**
 * Multi-threaded, progressive pixel renderer v5.0 (Ultra-Sharp Cartographic & 3D Studio Edition):
 * - Designed for crisp 640x400 HD output (and instant 220x138 live-drag draft)
 * - TOP_DOWN: Xaero's-grade cartography with ray-marched mountain cast shadows, exposed cliff rock,
 *   climate-accurate snow caps, biome forest/canopy speckles, underwater seabed relief, surf shorelines & contours
 * - SIDE_VIEW: True 1:1 square blocks, parallax distant mountain silhouette behind the cut plane,
 *   biome-accurate subsurface strata (sandstone/terracotta/gravel), shaded caves, glowing deep lava & trees
 * - ORES: True 1:1 underground cross-section with sparkling ore clusters, flooded water caves & deep lava pools
 * - VIEW_3D: Ultra-crisp 168x168 voxel diorama with real cast shadows, exposed rocky cliffs, temperature-accurate
 *   snow, volumetric depth-tinted water, shaded layered 3D trees, cutaway caves/ores/lava & studio clouds!
 */
public final class PreviewRenderer {

    public enum ViewMode {
        TOP_DOWN,
        SIDE_VIEW,
        UNDERGROUND_ORES,
        VIEW_3D
    }

    public record RenderStats(
            int oceanPercent,
            int mountainPercent,
            int peakY,
            int avgLandY,
            int orePixelCount,
            int seaLevel,
            int viewBlocksWide,
            int viewBlocksHigh
    ) {}

    public record RenderResult(
            int width,
            int height,
            int[] abgrPixels,
            RenderStats stats,
            boolean isDraft
    ) {}

    private static final int[] SHADOW_STEPS = {1, 2, 4, 7, 11, 16, 22, 29, 37, 46, 56, 68};

    private PreviewRenderer() {}

    public static RenderResult renderTrueScale(
            ViewMode mode, long seed, TerrainConfig cfg,
            int width, int height,
            double centerX, double centerY, double centerZ,
            double worldSpanX, double worldSpanY,
            double yawRad, double pitch, boolean isDraft) {
        return switch (mode) {
            case TOP_DOWN -> renderTopDown(seed, cfg, width, height, centerX, centerZ, worldSpanX, worldSpanY, isDraft);
            case SIDE_VIEW -> renderSideView(seed, cfg, width, height, centerX, centerY, centerZ, worldSpanX, worldSpanY, isDraft);
            case UNDERGROUND_ORES -> renderUndergroundOres(seed, cfg, width, height, centerX, centerY, centerZ, worldSpanX, worldSpanY, isDraft);
            case VIEW_3D -> render3DDiorama(seed, cfg, width, height, centerX, centerZ, worldSpanX, yawRad, pitch, isDraft);
        };
    }

    // =========================================================================
    // 1. TOP-DOWN CARTOGRAPHIC MAP (Xaero's World Map Quality)
    // =========================================================================

    private static RenderResult renderTopDown(long seed, TerrainConfig cfg,
                                              int width, int height, double centerX, double centerZ,
                                              double worldSpanX, double worldSpanZ, boolean isDraft) {
        int[] pixels = new int[width * height];
        int[] heights = new int[width * height];
        boolean[] waterMask = new boolean[width * height];
        TerrainSimulator.ColumnSample[] samples = new TerrainSimulator.ColumnSample[width * height];

        double bppX = worldSpanX / Math.max(1, width);
        double bppZ = worldSpanZ / Math.max(1, height);
        int gridStep = pickGridStep(worldSpanX);

        IntStream.range(0, height).parallel().forEach(py -> {
            double wz = centerZ + (py - height * 0.5) * bppZ;
            int rowOffset = py * width;
            for (int px = 0; px < width; px++) {
                double wx = centerX + (px - width * 0.5) * bppX;
                TerrainSimulator.ColumnSample col = TerrainSimulator.sampleColumn(seed, cfg, wx, wz);
                int idx = rowOffset + px;
                samples[idx] = col;
                heights[idx] = col.surfaceY();
                waterMask[idx] = col.isOcean() || col.isRiver();
            }
        });

        int midY = height / 2;
        double slopeNorm = Math.max(1.2, bppX * 1.40);
        // Sun elevation rise per pixel along NW ray (-0.82, -0.57)
        double shadowSlopePerPx = bppX * 0.78;
        int contourStep = worldSpanX <= 260 ? 12 : (worldSpanX <= 900 ? 16 : 24);

        IntStream.range(0, height).parallel().forEach(py -> {
            double wz = centerZ + (py - height * 0.5) * bppZ;
            int iwz = (int) Math.floor(wz);
            int gCellZ = Math.floorDiv(iwz, gridStep);
            int gCellZPrev = Math.floorDiv((int) Math.floor(wz - bppZ), gridStep);
            boolean zGridLine = (py > 0 && gCellZ != gCellZPrev);

            int rowOffset = py * width;
            for (int px = 0; px < width; px++) {
                int idx = rowOffset + px;
                double wx = centerX + (px - width * 0.5) * bppX;
                int iwx = (int) Math.floor(wx);
                TerrainSimulator.ColumnSample col = samples[idx];
                int hC = heights[idx];
                int hL = px > 0 ? heights[idx - 1] : hC;
                int hR = px + 1 < width ? heights[idx + 1] : hC;
                int hU = py > 0 ? heights[idx - width] : hC;
                int hD = py + 1 < height ? heights[idx + width] : hC;
                int rgb;

                if (cfg.caveWorldMode) {
                    boolean open45 = TerrainSimulator.isCave(seed, cfg, wx, 45, wz, hC);
                    boolean open15 = TerrainSimulator.isCave(seed, cfg, wx, 15, wz, hC);
                    boolean openNeg20 = TerrainSimulator.isCave(seed, cfg, wx, -20, wz, hC);
                    if (open45) rgb = open15 ? 0x151824 : 0x2F364B;
                    else if (open15) rgb = openNeg20 ? 0x454B5E : 0x5A6173;
                    else rgb = 0x7A808F;
                    rgb = blendRgb(rgb, BiomePalette.get(col.biomeId()).mapRgb(), 0.14);
                } else if (col.isRiver()) {
                    int depth = Math.max(1, col.seaLevel() - hC);
                    double dt = Math.min(1.0, depth / 14.0);
                    rgb = blendRgb(0x52B8FF, 0x1E62BD, dt);
                    // Seamlessly blend river blue into coastal turquoise at ocean estuaries!
                    if (col.landMask() < 0.06) {
                        double estT = 1.0 - smoothstep(0.0, 0.06, Math.max(0.0, col.landMask()));
                        int coastCol = blendRgb(0x62DFE8, 0x2D76CC, Math.min(1.0, depth / 12.0));
                        rgb = blendRgb(rgb, coastCol, estT);
                    }
                    // Subtle underwater riverbed relief
                    double bedShade = Math.max(-0.08, Math.min(0.08, ((hL - hR) + (hU - hD)) * 0.015));
                    rgb = scaleRgb(rgb, 1.0 + bedShade);
                    boolean touchesLand = touchesLand(waterMask, width, height, px, py, idx);
                    if (touchesLand) rgb = blendRgb(rgb, 0x9CEBFF, 0.32);
                } else if (col.isOcean()) {
                    int depth = Math.max(1, col.seaLevel() - hC);
                    double t = Math.min(1.0, depth / 36.0);
                    int baseWater = BiomePalette.get(col.biomeId()).mapRgb();
                    // Crystal turquoise sandy shallows -> sapphire mid-ocean -> deep navy trench
                    int shallow = "minecraft:frozen_ocean".equals(col.biomeId())
                            ? 0xB8DCFA
                            : ("minecraft:warm_ocean".equals(col.biomeId()) ? 0x4BEAD6 : 0x62DFE8);
                    int midSea = blendRgb(0x2D76CC, baseWater, 0.45);
                    int deepSea = scaleRgb(baseWater, 0.42);
                    rgb = (t < 0.28)
                            ? blendRgb(shallow, midSea, t / 0.28)
                            : blendRgb(midSea, deepSea, Math.pow((t - 0.28) / 0.72, 0.80));
                    // Underwater seabed topography relief!
                    double bedLight = Math.max(-0.10, Math.min(0.10, ((hL - hR) * 0.6 + (hU - hD) * 0.4) / (slopeNorm * 2.4)));
                    rgb = scaleRgb(rgb, 1.0 + bedLight);
                    if (depth == 6 || depth == 16 || depth == 26) rgb = scaleRgb(rgb, 0.93);
                    // Soft bright coastal surf foam where ocean meets beach!
                    if (touchesLand(waterMask, width, height, px, py, idx)) {
                        rgb = blendRgb(rgb, 0xD8FAFF, 0.38);
                    }
                } else {
                    // True 3D surface normal + slope magnitude
                    double nx = (hL - hR) / slopeNorm;
                    double nz = (hU - hD) / slopeNorm;
                    double ny = 2.0;
                    double invLen = 1.0 / Math.sqrt(nx * nx + ny * ny + nz * nz);
                    double ndotl = (nx * 0.58 + ny * 0.72 + nz * 0.38) * invLen;
                    double realSlope = Math.hypot(hL - hR, hU - hD) / Math.max(1.0, bppX * 2.0);

                    // Climate-accurate + cliff-aware base biome color!
                    rgb = computeSurfaceRgb(col, realSlope, iwx, iwz, true);

                    // Organic forest/taiga/cherry/flower canopy texture (like Xaero's World Map!)
                    rgb = applyBiomeCanopyDetail(rgb, col, realSlope, iwx, iwz, bppX, seed);

                    // Valley Ambient Occlusion + subtle Minecraft step-height relief
                    double avgN = (hL + hR + hU + hD) * 0.25;
                    double ao = Math.max(-0.14, Math.min(0.10, (hC - avgN) * 0.024));
                    double stepBoost = (hC > hU ? 0.045 : (hC < hU ? -0.040 : 0.0));
                    double shade = Math.max(0.56, Math.min(1.30, 0.48 + ndotl * 0.76 + ao + stepBoost));

                    int microHash = (iwx * 374761393) ^ (iwz * 668265263);
                    double grain = (((microHash >>> 16) & 15) - 7.5) * 0.005;
                    rgb = scaleRgb(rgb, shade + grain);

                    // Ray-marched alpine cast shadows (HD mode) -> dramatic real 3D relief!
                    if (!isDraft) {
                        double shadow = sampleCastShadow(heights, width, height, px, py, hC, shadowSlopePerPx);
                        if (shadow > 0.01) {
                            rgb = blendRgb(scaleRgb(rgb, 1.0 - shadow * 0.26), 0x2A3F68, shadow * 0.22);
                        }
                    }

                    // Clean topographic elevation contour lines
                    int aboveSea = hC - col.seaLevel();
                    if (aboveSea > 8 && px > 0 && py > 0) {
                        int band = aboveSea / contourStep;
                        int bandL = Math.max(0, hL - col.seaLevel()) / contourStep;
                        int bandU = Math.max(0, hU - col.seaLevel()) / contourStep;
                        if (band != bandL || band != bandU) {
                            rgb = scaleRgb(rgb, 0.86);
                        }
                    }

                    // Crisp 1px coastline outline
                    boolean touchesWater = (px > 0 && waterMask[idx - 1])
                            || (px + 1 < width && waterMask[idx + 1])
                            || (py > 0 && waterMask[idx - width])
                            || (py + 1 < height && waterMask[idx + width]);
                    if (touchesWater) rgb = blendRgb(rgb, 0x162634, 0.52);
                }

                int gCellX = Math.floorDiv(iwx, gridStep);
                int gCellXPrev = Math.floorDiv((int) Math.floor(wx - bppX), gridStep);
                if (zGridLine || (px > 0 && gCellX != gCellXPrev)) {
                    rgb = blendRgb(rgb, 0xFFFFFF, 0.11);
                }

                if (py == midY && ((px / 6) % 2 == 0)) {
                    rgb = blendRgb(rgb, 0xFFE866, 0.85);
                }
                pixels[idx] = rgbToAbgr(rgb);
            }
        });

        int oceanCount = 0, mtnCount = 0, peakY = -64, landCount = 0;
        long landYSum = 0;
        for (TerrainSimulator.ColumnSample col : samples) {
            if (col.isOcean()) oceanCount++;
            else {
                landCount++;
                landYSum += col.surfaceY();
                if (col.isMountain()) mtnCount++;
            }
            if (col.surfaceY() > peakY) peakY = col.surfaceY();
        }
        int total = Math.max(1, samples.length);
        RenderStats stats = new RenderStats(
                (int) Math.round(oceanCount * 100.0 / total),
                (int) Math.round(mtnCount * 100.0 / total),
                peakY,
                landCount > 0 ? (int) (landYSum / landCount) : cfg.seaLevel,
                0,
                cfg.seaLevel,
                (int) Math.round(worldSpanX),
                (int) Math.round(worldSpanZ)
        );
        return new RenderResult(width, height, pixels, stats, isDraft);
    }

    private static boolean touchesLand(boolean[] waterMask, int w, int h, int px, int py, int idx) {
        return (px > 0 && !waterMask[idx - 1])
                || (px + 1 < w && !waterMask[idx + 1])
                || (py > 0 && !waterMask[idx - w])
                || (py + 1 < h && !waterMask[idx + w]);
    }

    /** Fast 12-step horizon ray march toward NW sun (-0.82, -0.57) returning shadow factor [0..1]. */
    private static double sampleCastShadow(int[] heights, int w, int h, int px, int py, int hC, double slopePerPx) {
        double maxHit = 0.0;
        for (int step : SHADOW_STEPS) {
            int sx = px - (int) Math.round(step * 0.82);
            int sy = py - (int) Math.round(step * 0.57);
            if (sx < 0 || sy < 0 || sx >= w || sy >= h) break;
            int blockerH = heights[sy * w + sx];
            double rayH = hC + step * slopePerPx;
            if (blockerH > rayH) {
                double pen = Math.min(1.0, (blockerH - rayH) / 10.0);
                if (pen > maxHit) maxHit = pen;
                if (maxHit >= 0.95) return 1.0;
            }
        }
        return maxHit;
    }

    /**
     * Climate-accurate & slope-aware Minecraft surface block color matching in-game SurfaceRules!
     * - Exposed grey cliffstone on steep mountain slopes
     * - Temperature-accurate snow line (no snow on scorching desert peaks!)
     * - Terracotta strata in badlands, limestone/calcite bands on stony peaks
     */
    private static int computeSurfaceRgb(TerrainSimulator.ColumnSample col, double realSlope,
                                         int wx, int wz, boolean mapMode) {
        String bid = col.biomeId();
        BiomePalette.BiomeInfo info = BiomePalette.get(bid);
        int base = mapMode ? info.mapRgb() : info.topRgb();
        int surfY = col.surfaceY();
        int aboveSea = surfY - col.seaLevel();

        if ("minecraft:badlands".equals(bid)) {
            int band = Math.floorMod(surfY / 3, 6);
            int terra = switch (band) {
                case 0 -> 0xD26F38;
                case 1 -> 0xB85328;
                case 2 -> 0xE29E56;
                case 3 -> 0x9E4322;
                case 4 -> 0xC9B48E;
                default -> 0xC46534;
            };
            return blendRgb(base, terra, 0.72);
        }

        if ("minecraft:stony_peaks".equals(bid)) {
            boolean calciteBand = Math.floorMod(surfY, 17) < 3;
            return calciteBand ? 0xDCDCD2 : 0x8A8F96;
        }

        // Climate-accurate snow cover (only when actually cold or snow biome — never on hot desert peaks!)
        boolean isSnowBiome = "minecraft:snowy_plains".equals(bid) || "minecraft:snowy_taiga".equals(bid)
                || "minecraft:snowy_slopes".equals(bid) || "minecraft:frozen_peaks".equals(bid)
                || "minecraft:jagged_peaks".equals(bid) || "minecraft:ice_spikes".equals(bid);
        double snowCover = 0.0;
        if (isSnowBiome) {
            snowCover = "minecraft:snowy_taiga".equals(bid) ? 0.58 : 0.92;
        } else if (col.temp() < -0.16 && aboveSea > 38) {
            double tempFactor = Math.min(1.0, (-0.16 - col.temp()) * 2.2);
            double altFactor = Math.min(1.0, (aboveSea - 38) / 26.0);
            snowCover = Math.min(0.92, tempFactor * altFactor);
        }

        if (snowCover > 0.02) {
            // Steep cliffs shed snow and reveal rugged dark-grey alpine granite just like real Minecraft!
            double rockBreak = smoothstep(0.95, 1.85, realSlope);
            double effectiveSnow = snowCover * (1.0 - rockBreak * 0.85);
            base = blendRgb(base, 0xF3F8FF, effectiveSnow);
            if (rockBreak > 0.05) {
                int rock = ((surfY & 3) == 0) ? 0x6F7580 : 0x828893;
                base = blendRgb(base, rock, rockBreak * 0.88);
            }
            return base;
        }

        // Exposed rock/sandstone cliffs on steep non-snow slopes (matches Minecraft steep surface rule!)
        if (realSlope > 0.95 && aboveSea > 6) {
            double cliffT = smoothstep(0.95, 1.95, realSlope);
            int cliffRgb = "minecraft:desert".equals(bid) ? 0xD6BF7E
                    : ("minecraft:savanna".equals(bid) ? 0x8B8472 : 0x7E828A);
            base = blendRgb(base, cliffRgb, cliffT * 0.82);
        }
        return base;
    }

    /** Adds crisp Xaero's-style biome tree canopies and wildflower specks to Top-Down map! */
    private static int applyBiomeCanopyDetail(int rgb, TerrainSimulator.ColumnSample col, double realSlope,
                                              int iwx, int iwz, double bppX, long seed) {
        if (realSlope > 1.05 || col.surfaceY() > col.seaLevel() + 72) return rgb;
        String bid = col.biomeId();

        // Scale canopy grid cleanly with zoom so trees stay crisp at both Close and Wide zoom
        int cellSize = bppX <= 1.2 ? 4 : (bppX <= 3.0 ? 6 : 10);
        int cx = Math.floorDiv(iwx, cellSize);
        int cz = Math.floorDiv(iwz, cellSize);
        double r = FastNoise.cellRandom(cx, 19, cz, seed);

        int lx = Math.floorMod(iwx, cellSize);
        int lz = Math.floorMod(iwz, cellSize);
        double dx = (lx + 0.5) / cellSize - 0.5;
        double dz = (lz + 0.5) / cellSize - 0.5;
        boolean insideCrown = (dx * dx + dz * dz) < 0.16;

        if (bid.contains("dark_forest")) {
            if (r < 0.62 && insideCrown) return blendRgb(rgb, (r < 0.30 ? 0x24471C : 0x305924), 0.72);
        } else if (bid.contains("taiga")) {
            if (r < 0.48 && insideCrown) {
                int pine = "minecraft:snowy_taiga".equals(bid) ? 0x355C48 : 0x274B32;
                return blendRgb(rgb, pine, 0.72);
            }
        } else if (bid.contains("jungle")) {
            if (r < 0.64 && insideCrown) return blendRgb(rgb, (r < 0.25 ? 0x236E19 : 0x368C22), 0.72);
        } else if (bid.contains("cherry")) {
            if (r < 0.42 && insideCrown) return blendRgb(rgb, (r < 0.20 ? 0xFFBCD4 : 0xF08FB3), 0.80);
        } else if (bid.contains("birch")) {
            if (r < 0.38 && insideCrown) return blendRgb(rgb, 0x5B923B, 0.64);
        } else if (bid.contains("forest")) {
            if (r < 0.44 && insideCrown) return blendRgb(rgb, 0x377225, 0.66);
        } else if (bid.contains("swamp") || bid.contains("mangrove")) {
            if (r < 0.35 && insideCrown) return blendRgb(rgb, 0x35522B, 0.65);
        } else if ("minecraft:sunflower_plains".equals(bid) || "minecraft:meadow".equals(bid)) {
            if (r < 0.10 && insideCrown) return blendRgb(rgb, "minecraft:meadow".equals(bid) ? 0xD8E8FF : 0xF5D442, 0.65);
        }
        return rgb;
    }

    // =========================================================================
    // 2. TRUE 1:1 SIDE CROSS-SECTION (With Parallax Background Hills & Strata)
    // =========================================================================

    private static RenderResult renderSideView(long seed, TerrainConfig cfg,
                                               int width, int height,
                                               double centerX, double centerY, double centerZ,
                                               double worldSpanX, double worldSpanY, boolean isDraft) {
        int[] pixels = new int[width * height];
        double maxY = centerY + worldSpanY * 0.5;
        double bppX = worldSpanX / Math.max(1, width);
        double bppY = worldSpanY / Math.max(1, height);

        TerrainSimulator.ColumnSample[] cols = new TerrainSimulator.ColumnSample[width];
        int[] bgHeights = new int[width];
        int[] bgRgb = new int[width];
        int[] treeTopY = new int[width];
        int[] treeKind = new int[width]; // 0=none, 1=oak/birch, 2=spruce, 3=cherry, 4=jungle
        boolean[] treeTrunkCol = new boolean[width];

        double bgZ = centerZ - Math.max(44.0, Math.min(180.0, worldSpanX * 0.42));

        IntStream.range(0, width).parallel().forEach(px -> {
            double wx = centerX + (px - width * 0.5) * bppX;
            int bx = (int) Math.floor(wx);
            TerrainSimulator.ColumnSample col = TerrainSimulator.sampleColumn(seed, cfg, bx, centerZ);
            cols[px] = col;

            // Sample soft distant mountain silhouette behind the cross-section plane!
            if (!cfg.caveWorldMode) {
                TerrainSimulator.ColumnSample bg = TerrainSimulator.sampleColumn(seed, cfg, bx, bgZ);
                bgHeights[px] = Math.max(bg.seaLevel(), bg.surfaceY());
                int baseBg = computeSurfaceRgb(bg, 0.4, bx, (int) Math.round(bgZ), false);
                bgRgb[px] = blendRgb(baseBg, 0xA8D2FA, 0.62);
            } else {
                bgHeights[px] = Integer.MIN_VALUE;
            }

            String bid = col.biomeId();
            boolean wooded = !cfg.caveWorldMode && !col.isOcean() && !col.isRiver()
                    && col.surfaceY() > col.seaLevel() + 1 && col.surfaceY() < col.seaLevel() + 75
                    && (bid.contains("forest") || bid.contains("taiga") || bid.contains("jungle")
                    || bid.contains("cherry") || bid.contains("swamp") || bid.contains("savanna"));
            int cell = Math.floorDiv(bx, 7);
            int local = bx - cell * 7;
            if (wooded && FastNoise.cellRandom(cell, 7, (int) Math.round(centerZ), seed) < 0.46 && local >= 1 && local <= 5) {
                int h = bid.contains("jungle") ? 13 : (bid.contains("taiga") ? 9 : 6);
                treeTopY[px] = col.surfaceY() + h;
                treeTrunkCol[px] = (local == 3);
                treeKind[px] = bid.contains("cherry") ? 3 : (bid.contains("taiga") ? 2 : (bid.contains("jungle") ? 4 : 1));
            } else {
                treeTopY[px] = Integer.MIN_VALUE;
                treeTrunkCol[px] = false;
                treeKind[px] = 0;
            }
        });

        int gridStep = worldSpanX <= 260 ? 16 : 32;
        boolean showSingleBlocks = (bppX <= 0.34);

        IntStream.range(0, height).parallel().forEach(py -> {
            double wyD = maxY - (py + 0.5) * bppY;
            int worldY = (int) Math.floor(wyD);
            int prevWorldY = (int) Math.floor(wyD + bppY);
            boolean yBlockEdge = showSingleBlocks && py > 0 && worldY != prevWorldY;
            boolean yChunkEdge = py > 0 && Math.floorDiv(worldY, gridStep) != Math.floorDiv(prevWorldY, gridStep);
            boolean isZeroLine = (worldY == 0 && prevWorldY != 0);
            boolean isSeaLine = (worldY == cfg.seaLevel && prevWorldY != cfg.seaLevel);

            int rowOffset = py * width;
            for (int px = 0; px < width; px++) {
                double wxD = centerX + (px - width * 0.5) * bppX;
                int bx = (int) Math.floor(wxD);
                int prevBx = (int) Math.floor(wxD - bppX);
                boolean xBlockEdge = showSingleBlocks && px > 0 && bx != prevBx;
                boolean xChunkEdge = px > 0 && Math.floorDiv(bx, gridStep) != Math.floorDiv(prevBx, gridStep);

                TerrainSimulator.ColumnSample col = cols[px];
                int surf = col.surfaceY();
                int surfL = px > 0 ? cols[px - 1].surfaceY() : surf;
                int surfR = px + 1 < width ? cols[px + 1].surfaceY() : surf;
                double slope = Math.abs(surfR - surfL) / Math.max(1.0, bppX * 2.0);
                int rgb;

                if (worldY < -64) {
                    rgb = 0x090A0F;
                } else if (worldY > surf) {
                    if (!cfg.caveWorldMode && worldY <= col.seaLevel()) {
                        if (worldY == col.seaLevel()) {
                            rgb = ((bx & 3) == 0) ? 0xC6F6FF : 0x8CE2FF;
                        } else {
                            int depth = col.seaLevel() - worldY;
                            rgb = blendRgb(0x42A0FA, 0x154088, Math.min(1.0, depth / 30.0));
                        }
                    } else if (treeTopY[px] != Integer.MIN_VALUE && worldY <= treeTopY[px]) {
                        int dy = worldY - surf;
                        int maxDy = treeTopY[px] - surf;
                        int kind = treeKind[px];
                        int local = Math.floorMod(bx, 7);
                        boolean inLeaf = (kind == 2)
                                ? (dy >= 2 && Math.abs(local - 3) <= Math.max(0, (maxDy - dy) / 2))
                                : (dy >= Math.max(2, maxDy - 3));
                        if (inLeaf) {
                            int leaf = (kind == 3) ? 0xF5A4C4
                                    : (kind == 2 ? 0x295A38 : (kind == 4 ? 0x359624 : 0x3C8E2E));
                            double shade = dy == maxDy ? 1.18 : (dy <= maxDy - 3 ? 0.80 : 1.0);
                            rgb = scaleRgb(leaf, shade);
                        } else if (treeTrunkCol[px]) {
                            rgb = (kind == 3 ? 0x3E262C : (((worldY & 1) == 0) ? 0x644326 : 0x54361E));
                        } else {
                            rgb = sampleSideSkyWithParallax(bx, worldY, col.seaLevel(), centerZ, seed, bgHeights[px], bgRgb[px]);
                        }
                    } else {
                        rgb = sampleSideSkyWithParallax(bx, worldY, col.seaLevel(), centerZ, seed, bgHeights[px], bgRgb[px]);
                    }
                } else {
                    int hTex = ((bx * 73856093) ^ (worldY * 19349663)) & 7;
                    double micro = 0.94 + hTex * 0.015;

                    if (worldY <= -60) {
                        rgb = (hTex < 3) ? 0x1A1A20 : (hTex < 6 ? 0x2D2D35 : 0x3D3D46);
                    } else if (TerrainSimulator.isCave(seed, cfg, bx, worldY, centerZ, surf)) {
                        if (worldY <= -54) {
                            // Glowing subterranean lava lakes below Y = -54 (exact vanilla rule!)
                            rgb = (worldY == -54) ? 0xFF9E2C : (((bx + worldY) & 1) == 0 ? 0xF25C19 : 0xDC4212);
                        } else {
                            rgb = worldY <= 0 ? 0x0C0E15 : 0x151822;
                            if (worldY > -58 && !TerrainSimulator.isCave(seed, cfg, bx, worldY - 1, centerZ, surf)) {
                                rgb = 0x3C4358; // Lit cave floor
                            } else if (worldY < surf - 2 && !TerrainSimulator.isCave(seed, cfg, bx, worldY + 1, centerZ, surf)) {
                                rgb = 0x222634; // Cave ceiling rim
                            }
                        }
                    } else if (worldY == surf) {
                        if (cfg.caveWorldMode) rgb = scaleRgb(0x636874, micro);
                        else if (col.isOcean() || col.isRiver()) {
                            int bed = "minecraft:warm_ocean".equals(col.biomeId()) || "minecraft:beach".equals(col.biomeId())
                                    ? 0xDDD094 : 0x9E9B92;
                            rgb = scaleRgb(bed, micro);
                        } else {
                            rgb = scaleRgb(computeSurfaceRgb(col, slope, bx, (int) Math.round(centerZ), false), 1.12 * micro);
                        }
                    } else if (worldY >= surf - 4 && !cfg.caveWorldMode && slope <= 1.55) {
                        rgb = scaleRgb(computeSubsurfaceRgb(col.biomeId(), surf, worldY, col.isOcean() || col.isRiver()), micro);
                    } else if (worldY > 0) {
                        rgb = scaleRgb(((worldY / 12) & 1) == 0 ? 0x858992 : 0x7A7E87, micro);
                    } else {
                        rgb = scaleRgb(((worldY / 12) & 1) == 0 ? 0x494D59 : 0x3F434F, micro);
                    }

                    if (xBlockEdge || yBlockEdge) rgb = scaleRgb(rgb, 0.89);
                }

                if (xChunkEdge || yChunkEdge) rgb = blendRgb(rgb, 0xFFFFFF, 0.13);
                if (isSeaLine && worldY > surf && (px % 5 < 3)) rgb = blendRgb(rgb, 0xA8F0FF, 0.65);
                else if (isZeroLine && (px % 5 < 2)) rgb = blendRgb(rgb, 0xFFFFFF, 0.42);

                pixels[rowOffset + px] = rgbToAbgr(rgb);
            }
        });

        int oceanCount = 0, mtnCount = 0, peakY = -64, landCount = 0;
        long landYSum = 0;
        for (TerrainSimulator.ColumnSample col : cols) {
            if (col.isOcean()) oceanCount++;
            else {
                landCount++;
                landYSum += col.surfaceY();
                if (col.isMountain()) mtnCount++;
            }
            if (col.surfaceY() > peakY) peakY = col.surfaceY();
        }
        RenderStats stats = new RenderStats(
                (int) Math.round(oceanCount * 100.0 / Math.max(1, width)),
                (int) Math.round(mtnCount * 100.0 / Math.max(1, width)),
                peakY,
                landCount > 0 ? (int) (landYSum / landCount) : cfg.seaLevel,
                0,
                cfg.seaLevel,
                (int) Math.round(worldSpanX),
                (int) Math.round(worldSpanY)
        );
        return new RenderResult(width, height, pixels, stats, isDraft);
    }

    private static int computeSubsurfaceRgb(String biomeId, int surfY, int worldY, boolean submerged) {
        if (submerged) {
            return "minecraft:beach".equals(biomeId) || "minecraft:warm_ocean".equals(biomeId) ? 0xD2C38A : 0x7E7F84;
        }
        if ("minecraft:desert".equals(biomeId) || "minecraft:beach".equals(biomeId)) {
            return worldY >= surfY - 2 ? 0xE2CE8B : 0xCCB674; // Sand -> Sandstone!
        }
        if ("minecraft:badlands".equals(biomeId)) {
            int band = Math.floorMod(worldY / 2, 5);
            return switch (band) {
                case 0 -> 0xCE6A36;
                case 1 -> 0xAA4D24;
                case 2 -> 0xDF9C56;
                case 3 -> 0x8F3C1E;
                default -> 0xC6B28D;
            };
        }
        return 0x8A5F3D;
    }

    private static int sampleSideSkyWithParallax(int bx, int worldY, int seaLevel, double centerZ, long seed,
                                                 int bgHeight, int bgColor) {
        if (worldY <= bgHeight && worldY >= seaLevel - 10) {
            double depthShade = Math.max(0.84, Math.min(1.04, 1.0 - (bgHeight - worldY) * 0.004));
            return scaleRgb(bgColor, depthShade);
        }
        return sampleSkyColor(bx, worldY, seaLevel, centerZ, seed);
    }

    private static int sampleSkyColor(int bx, int worldY, int seaLevel, double centerZ, long seed) {
        double skyT = Math.min(1.0, Math.max(0.0, (worldY - Math.max(20, seaLevel)) / 190.0));
        int rgb = blendRgb(0xD2ECFF, 0x4E88F0, skyT);
        if (worldY >= 186 && worldY <= 196) {
            double cn = FastNoise.noise2D(bx * 0.013, centerZ * 0.002, seed ^ 0xC10D);
            if (cn > 0.12) {
                double edge = Math.min(1.0, (cn - 0.12) * 3.8) * (1.0 - Math.abs(worldY - 191.0) / 5.0);
                rgb = blendRgb(rgb, 0xFFFFFF, Math.max(0.0, edge * 0.88));
            }
        }
        return rgb;
    }

    // =========================================================================
    // 3. UNDERGROUND ORES & CAVES (1:1 Cross-Section with Lava & Sparkling Veins)
    // =========================================================================

    private static RenderResult renderUndergroundOres(long seed, TerrainConfig cfg,
                                                      int width, int height,
                                                      double centerX, double centerY, double centerZ,
                                                      double worldSpanX, double worldSpanY, boolean isDraft) {
        int[] pixels = new int[width * height];
        double maxY = centerY + worldSpanY * 0.5;
        double bppX = worldSpanX / Math.max(1, width);
        double bppY = worldSpanY / Math.max(1, height);

        TerrainSimulator.ColumnSample[] cols = new TerrainSimulator.ColumnSample[width];
        int peakY = -64;
        for (int px = 0; px < width; px++) {
            int bx = (int) Math.floor(centerX + (px - width * 0.5) * bppX);
            TerrainSimulator.ColumnSample col = TerrainSimulator.sampleColumn(seed, cfg, bx, centerZ);
            cols[px] = col;
            if (col.surfaceY() > peakY) peakY = col.surfaceY();
        }

        int cz = (int) Math.round(centerZ);
        int gridStep = 16;
        int[] rowOreCounts = new int[height];

        IntStream.range(0, height).parallel().forEach(py -> {
            double wyD = maxY - (py + 0.5) * bppY;
            int worldY = (int) Math.floor(wyD);
            int prevWorldY = (int) Math.floor(wyD + bppY);
            boolean yChunkEdge = py > 0 && Math.floorDiv(worldY, gridStep) != Math.floorDiv(prevWorldY, gridStep);
            boolean isZeroLine = (worldY == 0 && prevWorldY != 0);
            boolean isDiamondLine = (worldY == 16 && prevWorldY != 16);

            int rowOffset = py * width;
            int localOres = 0;
            for (int px = 0; px < width; px++) {
                double wxD = centerX + (px - width * 0.5) * bppX;
                int bx = (int) Math.floor(wxD);
                int prevBx = (int) Math.floor(wxD - bppX);
                boolean xChunkEdge = px > 0 && Math.floorDiv(bx, gridStep) != Math.floorDiv(prevBx, gridStep);

                TerrainSimulator.ColumnSample col = cols[px];
                int surf = col.surfaceY();
                int rgb;

                if (worldY < -64) {
                    rgb = 0x07080C;
                } else if (worldY > surf) {
                    rgb = (!cfg.caveWorldMode && worldY <= col.seaLevel()) ? 0x1E5499 : 0x202838;
                } else if (worldY <= -60) {
                    rgb = 0x14141A;
                } else if (TerrainSimulator.isCave(seed, cfg, bx, worldY, centerZ, surf)) {
                    if (worldY <= -54) {
                        rgb = (worldY == -54) ? 0xFFA230 : 0xE85016;
                    } else {
                        rgb = 0x090A10;
                        if (worldY > -58 && !TerrainSimulator.isCave(seed, cfg, bx, worldY - 1, centerZ, surf)) {
                            rgb = 0x222636;
                        }
                    }
                } else if (worldY >= surf - 1) {
                    rgb = scaleRgb(BiomePalette.get(col.biomeId()).topRgb(), 0.90);
                } else {
                    int gx = Math.floorDiv(bx, 2) * 2;
                    int gy = Math.floorDiv(worldY, 2) * 2;
                    TerrainSimulator.OreType ore = TerrainSimulator.sampleOre(seed, cfg, gx, gy, cz, col.biomeId());
                    if (ore != TerrainSimulator.OreType.NONE) {
                        boolean spark = ((bx & 1) == 0 && (worldY & 1) == 0);
                        rgb = spark ? blendRgb(ore.rgb, 0xFFFFFF, 0.36) : ore.rgb;
                        localOres++;
                    } else {
                        int hTex = ((bx * 73856093) ^ (worldY * 19349663)) & 3;
                        int rock = worldY > 0 ? 0x454953 : 0x272A35;
                        rgb = scaleRgb(rock, 0.94 + hTex * 0.03);
                    }
                }

                if (xChunkEdge || yChunkEdge) rgb = blendRgb(rgb, 0xFFFFFF, 0.11);
                if (isZeroLine && (px % 4 < 2)) rgb = blendRgb(rgb, 0xE6E6E6, 0.45);
                else if (isDiamondLine && worldY <= surf && (px % 6 < 2)) rgb = blendRgb(rgb, 0x3CF2E6, 0.36);
                pixels[rowOffset + px] = rgbToAbgr(rgb);
            }
            rowOreCounts[py] = localOres;
        });

        int orePixels = 0;
        for (int c : rowOreCounts) orePixels += c;
        RenderStats stats = new RenderStats(0, 0, peakY, cfg.seaLevel, orePixels, cfg.seaLevel,
                (int) Math.round(worldSpanX), (int) Math.round(worldSpanY));
        return new RenderResult(width, height, pixels, stats, isDraft);
    }

    // =========================================================================
    // 4. ULTRA-CRISP 3D ISOMETRIC VOXEL DIORAMA (168x168 HD / 68x68 Draft)
    // =========================================================================

    private static RenderResult render3DDiorama(long seed, TerrainConfig cfg,
                                                int width, int height, double centerX, double centerZ,
                                                double targetSpanBlocks, double yawRad, double pitch, boolean isDraft) {
        int[] pixels = new int[width * height];
        byte[] waterDone = new byte[width * height];

        // 1. Studio atmospheric sky with soft volumetric clouds & subtle sun glow!
        int horizonRgb = cfg.caveWorldMode ? 0x242B40 : 0xD0ECFF;
        int zenithRgb = cfg.caveWorldMode ? 0x0E111A : 0x3A77E4;
        int sunPx = (int) (width * 0.16);
        int sunPy = (int) (height * 0.14);
        IntStream.range(0, height).parallel().forEach(py -> {
            double t = Math.pow(py / (double) Math.max(1, height - 1), 0.78);
            int baseSky = blendRgb(zenithRgb, horizonRgb, t);
            int row = py * width;
            for (int px = 0; px < width; px++) {
                int sky = baseSky;
                if (!cfg.caveWorldMode && py < height * 0.62) {
                    // Warm sun glow in upper-left sky
                    double sdx = (px - sunPx) / (double) width;
                    double sdy = (py - sunPy) / (double) height;
                    double d2 = sdx * sdx + sdy * sdy;
                    if (d2 < 0.08) {
                        double glow = Math.pow(1.0 - d2 / 0.08, 2.2) * 0.34;
                        sky = blendRgb(sky, 0xFFF8D8, glow);
                    }
                    // Soft horizon cloud puffs
                    if (!isDraft && py < height * 0.44) {
                        double cn = FastNoise.fbm2D(px * 0.011 + yawRad * 2.4, py * 0.026, seed ^ 0xC10D5L, 2);
                        if (cn > 0.14) {
                            double fade = Math.min(1.0, (cn - 0.14) * 3.2) * (1.0 - py / (height * 0.44));
                            sky = blendRgb(sky, 0xFFFFFF, fade * 0.52);
                        }
                    }
                }
                pixels[row + px] = rgbToAbgr(sky);
            }
        });

        // 2. High-density parallel voxel grid sampling (168x168 HD / 68x68 Draft!)
        int grid = isDraft ? 68 : 168;
        double spanBlocks = Math.max(48.0, Math.min(480.0, targetSpanBlocks));
        double stepBlocks = spanBlocks / grid;

        TerrainSimulator.ColumnSample[] gridSamples = new TerrainSimulator.ColumnSample[grid * grid];
        int[] gridH = new int[grid * grid];
        float[] gridShadow = new float[grid * grid];

        IntStream.range(0, grid).parallel().forEach(gz -> {
            double wz = centerZ + (gz - grid * 0.5) * stepBlocks;
            int row = gz * grid;
            for (int gx = 0; gx < grid; gx++) {
                double wx = centerX + (gx - grid * 0.5) * stepBlocks;
                TerrainSimulator.ColumnSample col = TerrainSimulator.sampleColumn(seed, cfg, wx, wz);
                gridSamples[row + gx] = col;
                gridH[row + gx] = col.surfaceY();
            }
        });

        // Precompute real 3D sun cast shadows across the voxel grid in parallel (<3 ms!)
        if (!isDraft && !cfg.caveWorldMode) {
            double sunRisePerCell = stepBlocks * 0.72;
            IntStream.range(0, grid).parallel().forEach(gz -> {
                int row = gz * grid;
                for (int gx = 0; gx < grid; gx++) {
                    int hC = Math.max(cfg.seaLevel, gridH[row + gx]);
                    double hit = 0.0;
                    for (int s = 1; s <= 26; s += (s < 8 ? 1 : 2)) {
                        int sx = gx - (int) Math.round(s * 0.80);
                        int sz = gz - (int) Math.round(s * 0.60);
                        if (sx < 0 || sz < 0 || sx >= grid || sz >= grid) break;
                        int bh = gridH[sz * grid + sx];
                        double rayH = hC + s * sunRisePerCell;
                        if (bh > rayH) {
                            double p = Math.min(1.0, (bh - rayH) / 8.0);
                            if (p > hit) hit = p;
                            if (hit >= 0.95) break;
                        }
                    }
                    gridShadow[row + gx] = (float) hit;
                }
            });
        }

        int oceanCount = 0, mtnCount = 0, peakY = -64, landCount = 0;
        long landYSum = 0;
        int minSurf = 256;
        for (TerrainSimulator.ColumnSample col : gridSamples) {
            if (col.isOcean()) oceanCount++;
            else {
                landCount++;
                landYSum += col.surfaceY();
                if (col.isMountain()) mtnCount++;
            }
            if (col.surfaceY() > peakY) peakY = col.surfaceY();
            if (col.surfaceY() < minSurf) minSurf = col.surfaceY();
        }
        int centerSurf = gridH[(grid / 2) * grid + (grid / 2)];
        int baseFloorY = cfg.caveWorldMode ? -58 : Math.max(-60, Math.min(cfg.seaLevel - 24, minSurf - 16));

        // 3. Exact 1:1 cube isometric projection filling the wide 640x400 viewport
        double cosY = Math.cos(yawRad);
        double sinY = Math.sin(yawRad);
        double clampedPitch = Math.max(0.28, Math.min(0.86, pitch));

        double pixelsPerBlock = (width * 0.94) / (spanBlocks * 1.15);
        double horizScale = pixelsPerBlock * stepBlocks;
        double vertScale = pixelsPerBlock * Math.sqrt(Math.max(0.16, 1.0 - clampedPitch * clampedPitch * 0.44));

        double originX = width * 0.5;
        int refElevation = Math.max(cfg.seaLevel, (centerSurf + cfg.seaLevel) / 2);
        double originY = height * 0.63 + (refElevation - baseFloorY) * vertScale * 0.48;

        int colHalfW = Math.max(1, (int) Math.ceil(horizScale * 0.80));
        int colTopH = Math.max(1, (int) Math.ceil(horizScale * clampedPitch * 0.78));

        int xStart = sinY >= 0 ? 0 : grid - 1;
        int xEnd = sinY >= 0 ? grid : -1;
        int xStep = sinY >= 0 ? 1 : -1;

        int zStart = cosY >= 0 ? 0 : grid - 1;
        int zEnd = cosY >= 0 ? grid : -1;
        int zStep = cosY >= 0 ? 1 : -1;

        int halfG = grid / 2;
        double slopeDiv = Math.max(1.1, stepBlocks * 1.7);
        double maxRotZ = grid * 0.72;

        for (int gz = zStart; gz != zEnd; gz += zStep) {
            double rz = gz - grid * 0.5;
            double wz = centerZ + rz * stepBlocks;
            int chunkZ = Math.floorDiv((int) Math.floor(wz), 16);
            int chunkZPrev = Math.floorDiv((int) Math.floor(wz - stepBlocks), 16);
            boolean isChunkLineZ = (gz > 0 && chunkZ != chunkZPrev);

            for (int gx = xStart; gx != xEnd; gx += xStep) {
                double rx = gx - grid * 0.5;
                double wx = centerX + rx * stepBlocks;
                int gIdx = gz * grid + gx;
                TerrainSimulator.ColumnSample col = gridSamples[gIdx];

                double rotX = rx * cosY - rz * sinY;
                double rotZ = rx * sinY + rz * cosY;

                int sx = (int) Math.round(originX + rotX * horizScale);
                if (sx + colHalfW < 0 || sx - colHalfW >= width) continue;

                double baseSy = originY + rotZ * horizScale * clampedPitch;
                int surfY = col.surfaceY();
                int topY = (int) Math.round(baseSy - (surfY - baseFloorY) * vertScale);
                int botY = (int) Math.round(baseSy);

                // True 3D surface normal + real slope + Ambient Occlusion!
                int hL = gx > 0 ? gridH[gIdx - 1] : surfY;
                int hR = gx + 1 < grid ? gridH[gIdx + 1] : surfY;
                int hU = gz > 0 ? gridH[gIdx - grid] : surfY;
                int hD = gz + 1 < grid ? gridH[gIdx + grid] : surfY;

                double nx = (hL - hR) / slopeDiv;
                double nz = (hU - hD) / slopeDiv;
                double ny = 2.0;
                double invLen = 1.0 / Math.sqrt(nx * nx + ny * ny + nz * nz);
                double ndotl = (nx * 0.58 + ny * 0.72 + nz * 0.38) * invLen;
                double realSlope = Math.hypot(hL - hR, hU - hD) / Math.max(1.0, stepBlocks * 2.0);
                double ao = Math.max(-0.18, Math.min(0.10, (surfY - (hL + hR + hU + hD) * 0.25) * 0.032));
                double light = Math.max(0.56, Math.min(1.30, 0.45 + ndotl * 0.78 + ao));

                // Subtle atmospheric aerial perspective on far back edge (depth haze!)
                double distNorm = Math.max(0.0, Math.min(1.0, (maxRotZ - rotZ) / (maxRotZ * 2.0)));
                double haze = Math.pow(distNorm, 2.3) * 0.24;

                int iwx = (int) Math.floor(wx);
                int iwz = (int) Math.floor(wz);
                int topRgb;
                if (cfg.caveWorldMode) {
                    topRgb = 0x666C78;
                } else if (col.isOcean() || col.isRiver()) {
                    topRgb = ("minecraft:beach".equals(col.biomeId()) || "minecraft:warm_ocean".equals(col.biomeId()))
                            ? 0xDDD098 : 0x9C9A90;
                } else {
                    topRgb = scaleRgb(computeSurfaceRgb(col, realSlope, iwx, iwz, false), 1.08);
                }

                int microH = (iwx * 73856093) ^ (iwz * 19349663);
                double grain = (((microH >>> 12) & 7) - 3.5) * 0.011;
                topRgb = scaleRgb(topRgb, light + grain);

                // Apply real cast sun shadow across mountains & valleys!
                float castSh = gridShadow[gIdx];
                if (castSh > 0.01f) {
                    topRgb = blendRgb(scaleRgb(topRgb, 1.0 - castSh * 0.28), 0x2B416B, castSh * 0.22);
                }

                int chunkX = Math.floorDiv(iwx, 16);
                int chunkXPrev = Math.floorDiv((int) Math.floor(wx - stepBlocks), 16);
                if (isChunkLineZ || (gx > 0 && chunkX != chunkXPrev)) {
                    topRgb = blendRgb(topRgb, 0xFFFFFF, 0.16);
                }
                if (haze > 0.01) topRgb = blendRgb(topRgb, horizonRgb, haze);

                boolean isFrontX = (gx == xEnd - xStep);
                boolean isFrontZ = (gz == zEnd - zStep);
                boolean isFrontEdge = isFrontX || isFrontZ;
                int x0 = Math.max(0, sx - colHalfW);
                int x1 = Math.min(width - 1, sx + colHalfW);

                int drawBotY;
                if (isFrontEdge) {
                    drawBotY = Math.min(height - 1, botY);
                } else {
                    int n1 = gridH[gz * grid + (gx + xStep)];
                    int n2 = gridH[(gz + zStep) * grid + gx];
                    int minNeighbor = Math.min(surfY - 1, Math.min(n1, n2) - 1);
                    drawBotY = Math.min(height - 1, (int) Math.round(baseSy - (minNeighbor - baseFloorY) * vertScale) + 2);
                }

                int drawTopY = Math.max(0, topY);
                int topBandH = Math.max(1, colTopH);

                for (int py = drawTopY; py <= drawBotY; py++) {
                    int worldY = (int) Math.round(baseFloorY + (baseSy - py) / Math.max(0.01, vertScale));
                    int sideRgb;
                    boolean isTopFace = (py <= topY + topBandH);

                    if (isTopFace) {
                        sideRgb = topRgb;
                    } else if (isFrontEdge && worldY < surfY - 2 && worldY > -59
                            && TerrainSimulator.isCave(seed, cfg, wx, worldY, wz, surfY)) {
                        if (worldY <= -54) {
                            sideRgb = (worldY == -54) ? 0xFFA230 : 0xE64B14;
                        } else {
                            sideRgb = worldY <= 0 ? 0x0B0D14 : 0x131620;
                        }
                    } else if (worldY <= -58) {
                        sideRgb = ((py + gx) & 1) == 0 ? 0x1D1D24 : 0x2E2E38;
                    } else if (worldY >= surfY - 5 && !cfg.caveWorldMode && (isFrontEdge || realSlope <= 1.35)) {
                        sideRgb = computeSubsurfaceRgb(col.biomeId(), surfY, worldY, col.isOcean() || col.isRiver());
                    } else {
                        TerrainSimulator.OreType ore = (isFrontEdge && !isDraft)
                                ? TerrainSimulator.sampleOre(seed, cfg, Math.floorDiv(iwx, 2) * 2, Math.floorDiv(worldY, 2) * 2, iwz, col.biomeId())
                                : TerrainSimulator.OreType.NONE;
                        if (ore != TerrainSimulator.OreType.NONE) {
                            sideRgb = blendRgb(ore.rgb, 0xFFFFFF, 0.14);
                        } else if (worldY > 0) {
                            sideRgb = ((worldY / 8) & 1) == 0 ? 0x777B86 : 0x6B6F79;
                        } else {
                            sideRgb = ((worldY / 8) & 1) == 0 ? 0x414552 : 0x373B46;
                        }
                    }

                    // Crisp 2-tone Minecraft isometric wall lighting + subtle bottom cutaway bevel
                    double faceShade = isTopFace ? 1.0 : (isFrontZ && !isFrontX ? 0.90 : 0.74);
                    if (isFrontEdge && py >= botY - 2) faceShade *= 0.78;
                    int row = py * width;
                    for (int px = x0; px <= x1; px++) {
                        int shaded = (px > sx && !isTopFace) ? scaleRgb(sideRgb, faceShade * 0.86) : scaleRgb(sideRgb, faceShade);
                        if (haze > 0.01 && py <= topY + topBandH + 2) shaded = blendRgb(shaded, horizonRgb, haze);
                        pixels[row + px] = rgbToAbgr(shaded);
                        waterDone[row + px] = 0;
                    }
                }

                // Volumetric depth-tinted 3D water with coastal turquoise glow, shoreline foam & sun shimmer!
                // Uses waterDone mask to prevent double-blending overlap seams (100% glass-smooth water!)
                if (!cfg.caveWorldMode && surfY < cfg.seaLevel) {
                    int waterTopY = Math.max(0, (int) Math.round(baseSy - (cfg.seaLevel - baseFloorY) * vertScale));
                    int waterBotY = isFrontEdge
                            ? Math.min(height - 1, Math.max(waterTopY, topY))
                            : Math.min(height - 1, Math.min(Math.max(waterTopY, topY), waterTopY + topBandH + 1));
                    int wDepth = cfg.seaLevel - surfY;
                    double dFrac = Math.min(1.0, wDepth / 22.0);
                    int surfCol = blendRgb(0x6CEAF7, 0x2E86EA, Math.pow(dFrac, 0.72));
                    if (wDepth <= 2) surfCol = blendRgb(surfCol, 0xE2FCFF, 0.30); // crisp shoreline foam edge!
                    if (castSh > 0.01f) surfCol = blendRgb(scaleRgb(surfCol, 1.0 - castSh * 0.22), 0x1D3766, castSh * 0.20);
                    if (((gx * 7 + gz * 13) & 31) == 0 && castSh < 0.2f) surfCol = blendRgb(surfCol, 0xFFFFFF, 0.36);
                    if (haze > 0.01) surfCol = blendRgb(surfCol, horizonRgb, haze);

                    double surfAlpha = 0.56 + dFrac * 0.30; // clear shallow sand -> richer deep sea!
                    double bodyAlpha = 0.48 + dFrac * 0.24;

                    for (int py = waterTopY; py <= waterBotY; py++) {
                        boolean isSurface = (py <= waterTopY + Math.max(1, topBandH / 2));
                        int wCol = isSurface ? surfCol : (isFrontZ && !isFrontX ? 0x2266C4 : 0x1A52A6);
                        double alpha = isSurface ? surfAlpha : bodyAlpha;
                        int row = py * width;
                        for (int px = x0; px <= x1; px++) {
                            int pIdx = row + px;
                            if (waterDone[pIdx] == 0) {
                                int under = abgrToRgb(pixels[pIdx]);
                                pixels[pIdx] = rgbToAbgr(blendRgb(under, wCol, alpha));
                                waterDone[pIdx] = 1;
                            }
                        }
                    }
                }

                // Layered true-scale 3D trees (spruce cones, cherry blossoms, oak/birch/jungle + ground shadows!)
                if (!cfg.caveWorldMode && !col.isOcean() && !col.isRiver()
                        && realSlope < 0.95 && surfY > cfg.seaLevel + 1 && surfY < cfg.seaLevel + 65) {
                    String bid = col.biomeId();
                    if (bid.contains("forest") || bid.contains("taiga") || bid.contains("jungle") || bid.contains("cherry")) {
                        int treeCell = Math.max(5, (int) Math.round(Math.max(5.0, stepBlocks * 2.2)));
                        int tcx = Math.floorDiv(iwx, treeCell);
                        int tcz = Math.floorDiv(iwz, treeCell);
                        boolean cellCenter = (Math.floorMod(iwx, treeCell) < Math.max(1, (int) Math.ceil(stepBlocks))
                                && Math.floorMod(iwz, treeCell) < Math.max(1, (int) Math.ceil(stepBlocks)));
                        if (cellCenter && FastNoise.cellRandom(tcx, 13, tcz, seed) < 0.36) {
                            boolean isTaiga = bid.contains("taiga");
                            boolean isCherry = bid.contains("cherry");
                            boolean isJungle = bid.contains("jungle");
                            int realTreePx = Math.max(4, (int) Math.round((isJungle ? 12.0 : (isTaiga ? 8.5 : 6.0)) * vertScale));
                            int canopyR = Math.max(1, (int) Math.round((isJungle ? 2.6 : 1.9) * pixelsPerBlock));
                            int leafRgb = isCherry ? 0xF5A0C2
                                    : (isTaiga ? 0x285A38 : (isJungle ? 0x308E20 : (bid.contains("dark_forest") ? 0x2B5921 : 0x3A8C2E)));
                            if (castSh > 0.01f) leafRgb = scaleRgb(leafRgb, 1.0 - castSh * 0.24);
                            if (haze > 0.01) leafRgb = blendRgb(leafRgb, horizonRgb, haze);

                            // Subtle ground shadow directly under tree
                            drawRectRgb(pixels, width, height, sx - canopyR, topY, sx + canopyR, topY + 1, scaleRgb(topRgb, 0.72));
                            // Trunk
                            drawRectRgb(pixels, width, height, sx, topY - realTreePx / 2, sx, topY, isCherry ? 0x3E262C : 0x5A3B22);
                            if (isTaiga) {
                                // Pointed tiered spruce silhouette
                                drawRectRgb(pixels, width, height, sx - canopyR, topY - realTreePx / 2, sx + canopyR, topY - realTreePx / 4, scaleRgb(leafRgb, 0.84));
                                int midR = Math.max(1, (canopyR * 2) / 3);
                                drawRectRgb(pixels, width, height, sx - midR, topY - (realTreePx * 3) / 4, sx + midR, topY - realTreePx / 2, leafRgb);
                                drawRectRgb(pixels, width, height, sx, topY - realTreePx - 1, sx, topY - (realTreePx * 3) / 4, scaleRgb(leafRgb, 1.18));
                            } else {
                                // Rounded sunlit crown
                                drawRectRgb(pixels, width, height, sx - canopyR, topY - realTreePx + 1, sx + canopyR, topY - realTreePx / 2, scaleRgb(leafRgb, 0.82));
                                drawRectRgb(pixels, width, height, sx - Math.max(1, canopyR - 1), topY - realTreePx - 1, sx + Math.max(1, canopyR - 1), topY - realTreePx + 1, scaleRgb(leafRgb, 1.18));
                            }
                        }
                    }
                }

                // True-scale 1.85-block 3D Steve at center
                if (gx == halfG && gz == halfG) {
                    int standY = (!cfg.caveWorldMode && surfY < cfg.seaLevel)
                            ? (int) Math.round(baseSy - (cfg.seaLevel - baseFloorY) * vertScale)
                            : topY;
                    drawTrueScaleSteve3D(pixels, width, height, sx, standY, vertScale);
                }
            }
        }

        int total = Math.max(1, gridSamples.length);
        RenderStats stats = new RenderStats(
                (int) Math.round(oceanCount * 100.0 / total),
                (int) Math.round(mtnCount * 100.0 / total),
                peakY,
                landCount > 0 ? (int) (landYSum / landCount) : cfg.seaLevel,
                0,
                cfg.seaLevel,
                (int) Math.round(spanBlocks),
                (int) Math.round(spanBlocks)
        );
        return new RenderResult(width, height, pixels, stats, isDraft);
    }

    private static void drawTrueScaleSteve3D(int[] pixels, int w, int h, int footX, int footY, double vertScale) {
        int steveH = Math.max(4, (int) Math.round(1.85 * vertScale));
        int halfW = Math.max(1, (int) Math.round(0.35 * vertScale));
        // Thin dotted golden vertical locator pin above Steve's head
        for (int y = footY - steveH - 22; y < footY - steveH - 3; y++) {
            if ((y & 1) == 0) drawRectRgb(pixels, w, h, footX, y, footX, y, 0xFFE84A);
        }
        drawRectRgb(pixels, w, h, footX - 2, footY - steveH - 25, footX + 2, footY - steveH - 22, 0xFFE84A);

        int legH = Math.max(1, (int) Math.round(steveH * 0.38));
        int torsoH = Math.max(1, (int) Math.round(steveH * 0.34));
        drawRectRgb(pixels, w, h, footX - halfW, footY - legH, footX + halfW, footY, 0x2C47A8);
        drawRectRgb(pixels, w, h, footX - halfW, footY - legH - torsoH, footX + halfW, footY - legH, 0x28C8DA);
        drawRectRgb(pixels, w, h, footX - halfW, footY - steveH, footX + halfW, footY - legH - torsoH, 0xE6B08A);
    }

    public static int pickGridStep(double worldSpan) {
        if (worldSpan <= 180) return 16;
        if (worldSpan <= 450) return 64;
        if (worldSpan <= 1100) return 128;
        return 256;
    }

    private static double smoothstep(double edge0, double edge1, double x) {
        double t = Math.max(0.0, Math.min(1.0, (x - edge0) / (edge1 - edge0)));
        return t * t * (3.0 - 2.0 * t);
    }

    private static void drawRectRgb(int[] pixels, int w, int h, int x0, int y0, int x1, int y1, int rgb) {
        int abgr = rgbToAbgr(rgb);
        int cx0 = Math.max(0, x0), cx1 = Math.min(w - 1, x1);
        int cy0 = Math.max(0, y0), cy1 = Math.min(h - 1, y1);
        for (int y = cy0; y <= cy1; y++) {
            int row = y * w;
            for (int x = cx0; x <= cx1; x++) pixels[row + x] = abgr;
        }
    }

    public static int rgbToAbgr(int rgb) {
        int r = (rgb >>> 16) & 0xFF;
        int g = (rgb >>> 8) & 0xFF;
        int b = rgb & 0xFF;
        return (0xFF << 24) | (b << 16) | (g << 8) | r;
    }

    private static int abgrToRgb(int abgr) {
        int r = abgr & 0xFF;
        int g = (abgr >>> 8) & 0xFF;
        int b = (abgr >>> 16) & 0xFF;
        return (r << 16) | (g << 8) | b;
    }

    private static int scaleRgb(int rgb, double factor) {
        int r = Math.max(0, Math.min(255, (int) (((rgb >>> 16) & 0xFF) * factor)));
        int g = Math.max(0, Math.min(255, (int) (((rgb >>> 8) & 0xFF) * factor)));
        int b = Math.max(0, Math.min(255, (int) ((rgb & 0xFF) * factor)));
        return (r << 16) | (g << 8) | b;
    }

    private static int blendRgb(int rgbA, int rgbB, double t) {
        double inv = 1.0 - t;
        int r = (int) (((rgbA >>> 16) & 0xFF) * inv + ((rgbB >>> 16) & 0xFF) * t);
        int g = (int) (((rgbA >>> 8) & 0xFF) * inv + ((rgbB >>> 8) & 0xFF) * t);
        int b = (int) ((rgbA & 0xFF) * inv + (rgbB & 0xFF) * t);
        return (r << 16) | (g << 8) | b;
    }
}
