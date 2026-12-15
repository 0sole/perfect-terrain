package com.perfectterrain.core;

/**
 * Shared deterministic terrain, biome, cave, and ore simulation engine v3.1 (Natural Worldgen Edition).
 *
 * Major terrain quality upgrades:
 * - Natural domain-warped meandering rivers with BROAD mountain-parting valleys, smooth floodplains,
 *   and guaranteed flat-bottomed U-shaped water channels (eliminates sharp dry V-trenches!)
 * - Organic domain-warped foothills & weathered mountain ridges (eliminates sudden geometric cone ramps!)
 * - Seafloor & riverbed cave roof protection (prevents ragged crater holes in lakes/rivers!)
 * - Exact preliminary surface density helper so Minecraft's Aquifers & SurfaceRules place 100% continuous
 *   water and lush grass/dirt/sand/snow surfaces everywhere (eliminates water walls & bare stone flats!)
 * - Climate temperature & humidity shift sliders
 */
public final class TerrainSimulator {

    public enum OreType {
        NONE(0x000000, "None"),
        COAL(0x2D2D30, "Coal"),
        COPPER(0xD67A45, "Copper"),
        IRON(0xE0C0A0, "Iron"),
        GOLD(0xFAD64A, "Gold"),
        LAPIS(0x2E5BFF, "Lapis"),
        REDSTONE(0xF02B2B, "Redstone"),
        DIAMOND(0x3CF2E6, "Diamond"),
        EMERALD(0x22E564, "Emerald");

        public final int rgb;
        public final String label;

        OreType(int rgb, String label) {
            this.rgb = rgb;
            this.label = label;
        }
    }

    public record ColumnSample(
            int surfaceY,
            int seaLevel,
            boolean isOcean,
            boolean isRiver,
            boolean isMountain,
            double landMask,
            double temp,
            double humidity,
            String biomeId
    ) {}

    public record HeightSample(
            int surfaceY,
            int seaLevel,
            boolean isOcean,
            boolean isRiver,
            boolean isMountain,
            double landMask,
            double plainsFactor
    ) {}

    public static final class SeedTable {
        public final long seed;
        public final long sCont, sIsl, sIslPeak, sMtn, sMtnReg, sMtnWarp, sPln, sPlnReg, sDetail;
        public final long sRiv, sRivWarpX, sRivWarpZ, sTmp, sHum;
        public final long sCave1, sCave2, sCaveCheese, sChaos;

        public SeedTable(long seed) {
            this.seed = seed;
            this.sCont = FastNoise.mixSeed(seed, 0x11A2B3C4L);
            this.sIsl = FastNoise.mixSeed(seed, 0x22D3E4F5L);
            this.sIslPeak = this.sIsl ^ 0x777L;
            this.sMtn = FastNoise.mixSeed(seed, 0x33F4A5B6L);
            this.sMtnReg = this.sMtn ^ 0x5555L;
            this.sMtnWarp = this.sMtn ^ 0xA5A5L;
            this.sPln = FastNoise.mixSeed(seed, 0x44C5D6E7L);
            this.sPlnReg = this.sPln ^ 0x999L;
            this.sDetail = FastNoise.mixSeed(seed, 0x8833CC11L);
            this.sRiv = FastNoise.mixSeed(seed, 0x55B6C7D8L);
            this.sRivWarpX = this.sRiv ^ 0x13579L;
            this.sRivWarpZ = this.sRiv ^ 0x2468AL;
            this.sTmp = FastNoise.mixSeed(seed, 0x66A7B8C9L);
            this.sHum = FastNoise.mixSeed(seed, 0x7798A9BAL);
            this.sCave1 = FastNoise.mixSeed(seed, 0xCAFE1111L);
            this.sCave2 = FastNoise.mixSeed(seed, 0xCAFE2222L);
            this.sCaveCheese = FastNoise.mixSeed(seed, 0xCAFE3333L);
            this.sChaos = FastNoise.mixSeed(seed, 0xC4A05L);
        }
    }

    private static final class FastThreadCache {
        private static final int SIZE = 1024;
        private static final int MASK = SIZE - 1;
        private long lastSeed = Long.MIN_VALUE;
        private TerrainConfig lastCfgRef = null;
        private SeedTable seeds = null;

        private final int[] hXs = new int[SIZE];
        private final int[] hZs = new int[SIZE];
        private final HeightSample[] hSamples = new HeightSample[SIZE];

        private final int[] bXs = new int[SIZE];
        private final int[] bZs = new int[SIZE];
        private final ColumnSample[] bSamples = new ColumnSample[SIZE];

        private void ensureContext(long seed, TerrainConfig cfg) {
            if (seed != lastSeed || cfg != lastCfgRef) {
                for (int i = 0; i < SIZE; i++) {
                    hSamples[i] = null;
                    bSamples[i] = null;
                }
                lastSeed = seed;
                lastCfgRef = cfg;
                seeds = new SeedTable(seed);
            }
        }

        SeedTable getSeeds(long seed, TerrainConfig cfg) {
            ensureContext(seed, cfg);
            return seeds;
        }

        HeightSample getHeight(long seed, TerrainConfig cfg, int x, int z) {
            ensureContext(seed, cfg);
            int slot = ((x * 73856093) ^ (z * 19349663)) & MASK;
            HeightSample hit = hSamples[slot];
            if (hit != null && hXs[slot] == x && hZs[slot] == z) return hit;
            HeightSample computed = sampleHeightFast(seeds, cfg, x, z);
            hXs[slot] = x;
            hZs[slot] = z;
            hSamples[slot] = computed;
            return computed;
        }

        ColumnSample getColumn(long seed, TerrainConfig cfg, int x, int z) {
            ensureContext(seed, cfg);
            int slot = ((x * 73856093) ^ (z * 19349663)) & MASK;
            ColumnSample hit = bSamples[slot];
            if (hit != null && bXs[slot] == x && bZs[slot] == z) return hit;
            HeightSample hs = getHeight(seed, cfg, x, z);
            ColumnSample computed = completeColumn(seeds, cfg, x, z, hs);
            bXs[slot] = x;
            bZs[slot] = z;
            bSamples[slot] = computed;
            return computed;
        }
    }

    private static final ThreadLocal<FastThreadCache> THREAD_CACHE = ThreadLocal.withInitial(FastThreadCache::new);

    private TerrainSimulator() {}

    public static ColumnSample sampleColumnCached(long seed, TerrainConfig cfg, int x, int z) {
        return THREAD_CACHE.get().getColumn(seed, cfg, x, z);
    }

    /**
     * Ultra-fast O(1) cached surface height lookup (reuses the 1024-slot thread-local cache
     * already populated during chunk density generation — ideal for AquiferMixin!).
     */
    public static int sampleSurfaceYCached(long seed, TerrainConfig cfg, int x, int z) {
        return THREAD_CACHE.get().getHeight(seed, cfg, x, z).surfaceY();
    }

    public static ColumnSample sampleColumn(long seed, TerrainConfig cfg, double rawX, double rawZ) {
        SeedTable st = THREAD_CACHE.get().getSeeds(seed, cfg);
        HeightSample hs = sampleHeightFast(st, cfg, rawX, rawZ);
        return completeColumn(st, cfg, rawX, rawZ, hs);
    }

    private static double computeOceanHeight(SeedTable st, double x, double z, int sea, double oceanDist) {
        double depthT = Math.min(1.0, oceanDist * 2.1);
        double deepShelf = depthT * depthT * (3.0 - 2.0 * depthT);
        // Gentle 0 -> 2.4 block wade-in slope right at the shoreline, then smooth descent to deep ocean
        double shallowSlope = Math.min(1.0, oceanDist / 0.065) * 2.4;
        // Fade seabed undulations cleanly to 0 at shoreline so ocean never spikes above sea level or creates cliffs
        double detailFade = smoothstep(0.02, 0.14, oceanDist);
        double floorDetail = FastNoise.fbm2D(x * 0.007, z * 0.007, st.sPln, 2) * 3.8 * detailFade;
        return sea - shallowSlope - deepShelf * 30.0 + floorDetail;
    }

    private static HeightSample sampleHeightFast(SeedTable st, TerrainConfig cfg, double rawX, double rawZ) {
        double invScale = 1.0 / Math.max(0.25, cfg.terrainScale);
        double x = rawX * invScale;
        double z = rawZ * invScale;

        int sea = cfg.seaLevel;
        int maxWorldY = cfg.absurdMode ? 314 : 256;

        // Full Cave World Mode
        if (cfg.caveWorldMode) {
            double roofWave = FastNoise.fbm2D(x * 0.0025, z * 0.0025, st.sMtn, 2) * (25.0 + cfg.mountainHeight * 28.0);
            int surfaceY = (int) Math.round(Math.max(120, Math.min(maxWorldY, 200.0 + roofWave)));
            return new HeightSample(surfaceY, sea, false, false, true, 0.5, 0.4);
        }

        // 1. Continents & Islands (with gentle domain warp for organic coastlines!)
        double warpX = FastNoise.noise2D(x * 0.0018, z * 0.0018, st.sMtnWarp) * 55.0;
        double warpZ = FastNoise.noise2D(x * 0.0018 + 31.7, z * 0.0018 - 17.3, st.sMtnWarp) * 55.0;
        double wx = x + warpX;
        double wz = z + warpZ;

        double continentScale = 1.0 / (500.0 + cfg.islandSize * 860.0);
        double continent = FastNoise.fbm2D(wx * continentScale, wz * continentScale, st.sCont, 3) * 1.65;

        double rawLand;
        if (cfg.islandFrequency > 0.02) {
            double islandScale = 1.0 / (125.0 + cfg.islandSize * 240.0);
            double islandNoise = FastNoise.fbm2D(wx * islandScale, wz * islandScale, st.sIsl, 2) * 1.70;
            double islandPeaks = Math.max(0.0,
                    FastNoise.ridged2D(wx * (islandScale * 0.85), wz * (islandScale * 0.85), st.sIslPeak, 2) - 0.52) * 1.30;
            double islFreqClamped = Math.min(1.0, cfg.islandFrequency);
            double islExtra = Math.max(0.0, cfg.islandFrequency - 1.0);
            rawLand = continent * (1.0 - islFreqClamped * 0.60)
                    + islandNoise * (islFreqClamped * 0.70 + islExtra * 0.55)
                    + islandPeaks * (cfg.islandFrequency * 0.45);
        } else {
            rawLand = continent;
        }

        double seaThreshold = -0.44 + cfg.oceanRatio * 0.88;
        double landMask = rawLand - seaThreshold;

        // Ultra-fast deep open-ocean path (far outside coastal river estuaries)
        if (landMask <= -0.12) {
            double oceanH = computeOceanHeight(st, x, z, sea, -landMask);
            int surfaceY = (int) Math.floor(Math.max(-54, Math.min(sea - 1, oceanH)));
            return new HeightSample(surfaceY, sea, true, false, false, landMask, 0.5);
        }

        // 2. Domain-Warped Natural River & Valley Field (evaluated BEFORE mountains & coastal shallows
        //    so mountains part smoothly AND rivers carve real estuaries seamlessly into the sea!)
        double riverDist = 10.0;
        double channelHalfW = 0.0;
        double bankOuterW = 0.0;
        double valleyOuterW = 0.0;
        double valleyMountainSuppress = 1.0;

        if (cfg.riverSize >= 0.03) {
            double rwX = FastNoise.fbm2D(x * 0.0022, z * 0.0022, st.sRivWarpX, 2) * 85.0;
            double rwZ = FastNoise.fbm2D(x * 0.0022, z * 0.0022, st.sRivWarpZ, 2) * 85.0;
            // Low-frequency meandering spline (wide graceful curves, never tight zigzags)
            riverDist = Math.abs(FastNoise.fbm2D((x + rwX) * 0.00105, (z + rwZ) * 0.00105, st.sRiv, 2));

            // Actual water channel width (clean navigable channel, ~10..55 blocks wide)
            channelHalfW = 0.011 + cfg.riverSize * 0.044;
            // Floodplain / gentle sloped riverbanks surrounding the water
            double valleyMult = 1.6 + cfg.valleyWidth * 3.0;
            bankOuterW = channelHalfW * (1.85 + cfg.valleyWidth * 1.15);
            valleyOuterW = channelHalfW * (2.6 + valleyMult);

            // Smoothly part mountains well BEFORE the river so rivers flow through scenic valleys, NEVER sharp V-cracks!
            if (riverDist < valleyOuterW) {
                double t = smoothstep(channelHalfW * 1.25, valleyOuterW, riverDist);
                valleyMountainSuppress = t * t; // gentle concave valley walls!
            }
        }

        // 2b. Shallow coastal ocean & river estuaries (-0.12 < landMask <= 0.0)
        //     Continuous at landMask == 0.0 (oceanHeight -> sea) — ZERO shoreline step cliff!
        if (landMask <= 0.0) {
            double height = computeOceanHeight(st, x, z, sea, -landMask);
            if (cfg.riverSize >= 0.03 && riverDist <= channelHalfW) {
                double depthBlocks = 3.5 + cfg.riverDepth * 7.5;
                double u = riverDist / Math.max(0.0001, channelHalfW);
                double uBowl = 1.0 - Math.pow(u, 2.5);
                double estuaryBed = sea - depthBlocks * uBowl;
                double estuaryFade = smoothstep(-0.12, -0.01, landMask);
                height = lerp(height, Math.min(height, estuaryBed), estuaryFade);
            }
            int surfaceY = (int) Math.floor(Math.max(-54, Math.min(sea - 1, height)));
            return new HeightSample(surfaceY, sea, true, false, false, landMask, 0.5);
        }

        // 3. Organic Rolling Plains & Hills
        double gentleRoll = FastNoise.fbm2D(x * 0.0038, z * 0.0038, st.sPln, 3);
        double microUndulation = FastNoise.fbm2D(x * 0.014, z * 0.014, st.sDetail, 2);
        double plainsFactor = smoothstep(-0.22, 0.36,
                FastNoise.noise2D(x * 0.0013, z * 0.0013, st.sPlnReg) + (cfg.plainsRatio - 0.5) * 1.55);

        // 4. Organic Foothills & Alpine Mountains
        //    Uses C-infinity smoothRidged2D + broad massif domes + multi-octave erosion crags
        //    so cliffSteepness genuinely controls broad rounded alps vs crisp jagged peaks (ZERO origami knife-creases!)
        double mtnFreq = 1.0 / (210.0 + cfg.mountainWidth * 460.0);
        double ridgeSoftness = clamp(0.28 - cfg.cliffSteepness * 0.16, 0.04, 0.30);
        // Normalize fbm2D (typical range [-0.55, +0.55]) into full [0, 1] range so broad rounded massifs
        // reach the full mountainHeight slider height without needing sharp knife-edge creases!
        double mtnRegion = clamp(FastNoise.fbm2D(wx * (mtnFreq * 0.55), wz * (mtnFreq * 0.55), st.sMtnReg, 2) * 0.92 + 0.52, 0.0, 1.0);
        double mtnDome = clamp(FastNoise.fbm2D(wx * (mtnFreq * 0.85), wz * (mtnFreq * 0.85), st.sMtnReg ^ 0x333L, 3) * 0.95 + 0.52, 0.0, 1.0);
        double mtnRidge = FastNoise.smoothRidged2D(wx * mtnFreq, wz * mtnFreq, st.sMtn, 3, ridgeSoftness);
        double mtnCrags = FastNoise.fbm2D(x * (mtnFreq * 2.8), z * (mtnFreq * 2.8), st.sDetail, 3);

        // Blend massif dome with smooth ridge according to cliffSteepness (low = broad rounded massifs, high = dramatic spines)
        double ridgeWeight = clamp(0.28 + cfg.cliffSteepness * 0.42, 0.25, 0.78);
        double mtnShape = lerp(mtnDome, mtnRidge, ridgeWeight);

        // High plainsRatio genuinely keeps mountains scenic and rarer instead of awkward cones everywhere
        double mtnThreshold = 0.52 - Math.min(1.3, cfg.mountainWidth) * 0.24 + (cfg.plainsRatio - 0.5) * 0.34;
        double rawMtnMask = smoothstep(mtnThreshold, mtnThreshold + 0.34, mtnShape * 0.56 + mtnRegion * 0.44);
        // Smooth S-curve foothill easing -> gentle grassy slopes leading up to peaks (no artificial sharp ramp walls!)
        double smoothFoothill = rawMtnMask * rawMtnMask * (3.0 - 2.0 * rawMtnMask);

        double mountainLift = 0.0;
        if (smoothFoothill > 0.001 && cfg.mountainHeight > 0.01) {
            double steepExp = Math.max(0.75, 1.32 - cfg.cliffSteepness * 0.28);
            double ridgeBlend = lerp(mtnRegion * 0.55 + mtnDome * 0.45, mtnShape, 0.68);
            double shaped = Math.pow(Math.max(0.0, ridgeBlend), steepExp);
            double baseLift = smoothFoothill * shaped * (12.0 + cfg.mountainHeight * 145.0);
            // Weathered organic alpine spurs & rock detail so slopes look naturally eroded, never folded paper!
            double rockDetail = mtnCrags * Math.min(18.0, baseLift * 0.20);
            mountainLift = Math.max(0.0, (baseLift + rockDetail) * valleyMountainSuppress);
        }

        // 5. Continuous Coast -> Beach -> Plains -> Hills -> Mountains (ZERO jump at landMask == 0.0!)
        //    All hill/undulation amplitudes ease smoothly from 0.0 at landMask == 0.0!
        double beachW = Math.max(0.035, 0.10 - cfg.cliffSteepness * 0.035);
        double coastRise = smoothstep(0.0, beachW, landMask);
        double inlandEase = smoothstep(0.0, Math.max(0.075, 0.28 - cfg.cliffSteepness * 0.09), landMask);

        double beachSlope = Math.min(1.0, landMask / 0.055) * 1.9;
        double baseLand = beachSlope + inlandEase * (8.5 + (1.0 - cfg.plainsRatio) * 8.0);
        // Even at plainsRatio = 1.0, keep soft 3-4 block living rolling meadows (never sterile superflat slabs!)
        double hillAmp = lerp(22.0, 3.8, plainsFactor);
        double hills = (gentleRoll * 0.5 + 0.5) * hillAmp * (0.35 + 0.65 * valleyMountainSuppress) * inlandEase
                + microUndulation * lerp(3.0, 1.0, plainsFactor) * coastRise;
        double height = sea + baseLand + hills + mountainLift * inlandEase;

        // 6. Continuous C0/C1 3-Zone U-Shaped River Channel + Gentle Grassy Banks
        //    At riverDist == channelHalfW: BOTH inside and outside limits equal exact sea level (ZERO bank jump!)
        //    Rivers carve all the way to landMask == 0.0 so they flow freely into ocean estuaries (ZERO sandbar plugs!)
        boolean inRiverChannel = false;
        if (cfg.riverSize >= 0.03 && riverDist < bankOuterW) {
            double depthBlocks = 3.5 + cfg.riverDepth * 7.5; // 3.5 .. 11+ blocks deep!
            if (riverDist <= channelHalfW) {
                // Flat-bottomed U-shaped water channel: u = 0 center -> u = 1 exact waterline (sea)
                double u = riverDist / Math.max(0.0001, channelHalfW);
                double uBowl = 1.0 - Math.pow(u, 2.5);
                double channelTarget = sea - depthBlocks * uBowl + microUndulation * 0.4 * uBowl;
                height = Math.min(height, channelTarget);
                inRiverChannel = true;
            } else {
                // Smooth grassy floodplain banks sloping seamlessly from valley floor down to exact sea level!
                double t = smoothstep(channelHalfW, bankOuterW, riverDist);
                double bankTarget = lerp(sea, height, t);
                height = Math.min(height, bankTarget);
            }
        }

        int surfaceY = (inRiverChannel && height < sea - 0.10)
                ? (int) Math.floor(Math.max(-54, Math.min(sea - 1, height)))
                : (int) Math.round(Math.max(-54, Math.min(maxWorldY, height)));
        boolean isRiver = inRiverChannel && surfaceY < sea;
        boolean isOcean = !isRiver && surfaceY < sea;
        boolean isMountain = !isRiver && !isOcean && (surfaceY > sea + 36 || (smoothFoothill > 0.45 && mountainLift > 28.0));
        return new HeightSample(surfaceY, sea, isOcean, isRiver, isMountain, landMask, plainsFactor);
    }

    private static ColumnSample completeColumn(SeedTable st, TerrainConfig cfg, double rawX, double rawZ, HeightSample hs) {
        double invScale = 1.0 / Math.max(0.25, cfg.terrainScale);
        double x = rawX * invScale;
        double z = rawZ * invScale;

        double temp = FastNoise.fbm2D(x * 0.00080, z * 0.00080, st.sTmp, 2) * 1.20 + cfg.climateTemp * 0.95;
        double humidity = FastNoise.fbm2D(x * 0.00085, z * 0.00085, st.sHum, 2) * 1.20 + cfg.climateHumidity * 0.95;
        if (hs.surfaceY() > hs.seaLevel() + 34) {
            temp -= (hs.surfaceY() - (hs.seaLevel() + 34)) * 0.0065;
        }

        String rawBiome = pickRawBiome(hs.isOcean(), hs.isRiver(), hs.isMountain(),
                hs.surfaceY(), hs.seaLevel(), hs.landMask(), temp, humidity, hs.plainsFactor());
        String finalBiome = BiomePalette.resolveAllowed(rawBiome, cfg, hs.isOcean() || hs.isRiver(), hs.isMountain(), temp, humidity);

        return new ColumnSample(hs.surfaceY(), hs.seaLevel(), hs.isOcean(), hs.isRiver(),
                hs.isMountain(), hs.landMask(), temp, humidity, finalBiome);
    }

    private static String pickRawBiome(boolean isOcean, boolean isRiver, boolean isMountain,
                                       int surfaceY, int sea, double landMask,
                                       double temp, double hum, double plainsFactor) {
        if (isRiver) return "minecraft:river";
        if (isOcean) {
            // Extend beach biome slightly into the 1-2 block shallow surf zone so sand glides seamlessly
            // underwater and Minecraft's 4-block BiomeManager Voronoi never bleeds ocean grass onto dry beaches!
            if (landMask > -0.024 && surfaceY >= sea - 2 && temp > -0.42) {
                return "minecraft:beach";
            }
            if (temp < -0.55) return "minecraft:frozen_ocean";
            if (temp > 0.55) return "minecraft:warm_ocean";
            return surfaceY < sea - 18 ? "minecraft:deep_ocean" : "minecraft:ocean";
        }
        // True ocean beaches ONLY along actual ocean coasts (NEVER bright sand ribbons along inland rivers!)
        if (landMask < 0.070 && surfaceY <= sea + 3 && temp > -0.42) {
            return "minecraft:beach";
        }
        if (isMountain) {
            if (temp < -0.40) return surfaceY > sea + 64 ? "minecraft:frozen_peaks" : "minecraft:snowy_slopes";
            if (temp < 0.05) return surfaceY > sea + 58 ? "minecraft:jagged_peaks" : "minecraft:windswept_hills";
            return surfaceY > sea + 62 ? "minecraft:stony_peaks" : "minecraft:meadow";
        }
        if (temp < -0.50) {
            if (hum > 0.25) return "minecraft:snowy_taiga";
            return temp < -0.78 ? "minecraft:ice_spikes" : "minecraft:snowy_plains";
        }
        if (temp < -0.15) {
            return hum > 0.30 ? "minecraft:old_growth_pine_taiga" : "minecraft:taiga";
        }
        if (temp > 0.50) {
            if (hum < -0.28) return temp > 0.72 ? "minecraft:desert" : "minecraft:badlands";
            if (hum < 0.15) return "minecraft:savanna";
            if (hum > 0.52) return hum > 0.76 ? "minecraft:bamboo_jungle" : "minecraft:jungle";
            return "minecraft:mangrove_swamp";
        }
        if (hum > 0.58 && surfaceY < sea + 10) return "minecraft:swamp";
        if (hum > 0.42) return "minecraft:dark_forest";
        if (hum > 0.18 && plainsFactor < 0.68) {
            return temp > 0.04 && hum < 0.30 ? "minecraft:cherry_grove" : "minecraft:forest";
        }
        if (hum > 0.04 && plainsFactor < 0.58) return "minecraft:birch_forest";
        if (surfaceY > sea + 20) return "minecraft:meadow";
        return temp > 0.22 ? "minecraft:sunflower_plains" : "minecraft:plains";
    }

    public static boolean isCave(long seed, TerrainConfig cfg, double x, int y, double z, int surfaceY) {
        SeedTable st = THREAD_CACHE.get().getSeeds(seed, cfg);
        boolean submerged = !cfg.caveWorldMode && surfaceY < cfg.seaLevel;
        return isCaveFast(st, cfg, x, y, z, surfaceY, submerged);
    }

    /**
     * Short-circuited 3D cave check with seafloor/riverbed roof protection so caves don't blow ragged craters
     * through shallow rivers and lakes!
     */
    private static boolean isCaveFast(SeedTable st, TerrainConfig cfg, double x, int y, double z,
                                      int surfaceY, boolean submerged) {
        if (cfg.caveDensity <= 0.02 || y < -58) return false;

        // Protect ocean floors & riverbeds from ragged surface-breaching craters and ceiling leaks
        // (even in Absurd Mode with caveDensity=2.0 & caveSize=4.0!)
        int roofMargin;
        if (cfg.caveWorldMode) {
            roofMargin = 8;
        } else if (submerged) {
            roofMargin = cfg.caveDensity > 1.25 ? 8 : 10;
        } else {
            roofMargin = cfg.caveDensity > 1.20 ? 2 : (cfg.caveDensity > 0.85 ? 4 : 6);
        }
        if (y > surfaceY - roofMargin) return false;

        double invSize = 1.0 / Math.max(0.25, cfg.caveSize);
        double fx = x * invSize;
        double fy = y * invSize;
        double fz = z * invSize;

        // 1. Cheese / mega-caverns
        int cheeseMargin = cfg.caveWorldMode ? 12 : (submerged ? 14 : (cfg.caveDensity > 1.15 ? 6 : 14));
        if (y < surfaceY - cheeseMargin) {
            double cheese = FastNoise.noise3D(fx * 0.015, fy * 0.020, fz * 0.015, st.sCaveCheese);
            double cheeseThresh = 0.64 - cfg.caveDensity * 0.42;
            if (cheese > cheeseThresh) return true;
        }

        // 2. Short-circuited spaghetti tunnels
        double tunnelThreshold = 0.032 + cfg.caveDensity * 0.105;
        double n1 = FastNoise.noise3D(fx * 0.024, fy * 0.034, fz * 0.024, st.sCave1);
        if (Math.abs(n1) >= tunnelThreshold) return false;
        double n2 = FastNoise.noise3D(fx * 0.024, fy * 0.034, fz * 0.024, st.sCave2);
        return Math.abs(n2) < tunnelThreshold;
    }

    public static OreType sampleOre(long seed, TerrainConfig cfg, int x, int y, int z, String biomeId) {
        if (cfg.oreRichness <= 0.01 || y < -60) return OreType.NONE;

        double mult = oreChanceMultiplier(cfg);
        int vx = Math.floorDiv(x, 2);
        int vy = Math.floorDiv(y, 2);
        int vz = Math.floorDiv(z, 2);
        double r = FastNoise.cellRandom(vx, vy, vz, FastNoise.mixSeed(seed, 0x0AE777L));
        double detail = FastNoise.cellRandom(x, y, z, FastNoise.mixSeed(seed, 0x0AE888L));
        if (detail > Math.min(0.92, 0.65 + cfg.oreRichness * 0.06)) return OreType.NONE;

        double p = 0.0;
        if (y <= 16) {
            double weight = Math.max(0.0, (16 - y) / 76.0);
            p += 0.018 * weight * mult;
            if (r < p) return OreType.DIAMOND;
        }
        if (y <= 15) {
            double weight = Math.max(0.2, (15 - y) / 75.0);
            p += 0.022 * weight * mult;
            if (r < p) return OreType.REDSTONE;
        }
        if (y >= -56 && y <= 60) {
            double weight = Math.max(0.0, 1.0 - Math.abs(y) / 60.0);
            p += 0.015 * weight * mult;
            if (r < p) return OreType.LAPIS;
        }
        boolean badlands = "minecraft:badlands".equals(biomeId);
        if (y <= 32 || (badlands && y <= 120)) {
            double weight = badlands ? 0.9 : Math.max(0.15, 1.0 - Math.abs(y + 16) / 48.0);
            p += 0.020 * weight * mult;
            if (r < p) return OreType.GOLD;
        }
        if (y >= -16 && (biomeId.contains("peaks") || biomeId.contains("slopes") || biomeId.contains("windswept"))) {
            p += 0.014 * mult;
            if (r < p) return OreType.EMERALD;
        }
        if (y >= -56 && y <= 140) {
            double weight = Math.max(0.25, 1.0 - Math.abs(y - 16) / 72.0);
            p += 0.038 * weight * mult;
            if (r < p) return OreType.IRON;
        }
        if (y >= -16 && y <= 112) {
            double weight = Math.max(0.1, 1.0 - Math.abs(y - 48) / 64.0);
            p += 0.034 * weight * mult;
            if (r < p) return OreType.COPPER;
        }
        if (y >= 0 && y <= 192) {
            double weight = Math.max(0.2, 1.0 - Math.abs(y - 72) / 96.0);
            p += 0.044 * weight * mult;
            if (r < p) return OreType.COAL;
        }
        return OreType.NONE;
    }

    /**
     * Preliminary surface density wired into NoiseRouter.initialDensityWithoutJaggedness!
     * NoiseChunk scans downward in 8-block steps, and NoiseBasedAquifer adds +8 to preliminarySurfaceLevel
     * before comparing against seaLevel — offsetting by -9 guarantees:
     * - Every ocean, bay, cove, and shallow river (surfaceY <= sea - 1) satisfies prelimSurf + 8 < sea (100% WATER!)
     * - SurfaceSystem (minSurfaceLevel = prelimSurf + surfaceDepth - 8) places grass/dirt/sand/snow everywhere!
     */
    public static double computePreliminaryDensityFast(long seed, TerrainConfig cfg, int x, int y, int z) {
        HeightSample col = THREAD_CACHE.get().getHeight(seed, cfg, x, z);
        return (y <= col.surfaceY() - 9) ? 1.0 : -1.0;
    }

    /**
     * Ultra-fast 3D final density for real Minecraft chunk generation.
     */
    public static double computeWorldDensityFast(long seed, TerrainConfig cfg, int x, int y, int z) {
        if (y <= -59) return 1.5;

        FastThreadCache cache = THREAD_CACHE.get();
        HeightSample col = cache.getHeight(seed, cfg, x, z);
        int surf = col.surfaceY();

        int skyMargin = cfg.terrainChaos > 0.55 ? 44 : 12;
        if (y > surf + skyMargin) return -1.5;

        // Smooth linear signed distance normalized so 0-crossing matches surfaceY accurately!
        double verticalDiv = Math.max(10.0, 24.0 - cfg.cliffSteepness * 7.0);
        double rawDensity = (surf - y) / verticalDiv;
        // Squash smoothly into Vanilla's [-0.85, +0.64] density range so Minecraft's Beardifier
        // can cleanly flatten Village pads and carve out Ancient Cities, Strongholds & Trial Chambers!
        double density = rawDensity >= 0.0
                ? 0.64 * Math.tanh(rawDensity * 1.35)
                : 0.85 * Math.tanh(rawDensity * 1.25);

        if (cfg.terrainChaos > 0.30 && !col.isOcean() && !col.isRiver()
                && y >= surf - 22 && y <= surf + skyMargin) {
            SeedTable st = cache.getSeeds(seed, cfg);
            double n3 = FastNoise.noise3D(x * 0.018, y * 0.024, z * 0.018, st.sChaos);
            double strength = (cfg.terrainChaos - 0.30) * 0.48 * (1.0 - col.plainsFactor() * 0.65);
            density += n3 * strength;
        }

        if (y < surf - 1 && y > -58) {
            SeedTable st = cache.getSeeds(seed, cfg);
            boolean submerged = !cfg.caveWorldMode && (col.isOcean() || col.isRiver() || surf < col.seaLevel());
            if (isCaveFast(st, cfg, x, y, z, surf, submerged)) {
                density = Math.min(density, -0.58);
            }
        }

        if (cfg.caveWorldMode) {
            if (y <= -57) density = 0.85;
            if (y >= surf - 5 && y <= surf) density = Math.max(density, 0.72);
        }

        return density;
    }

    public static double oreChanceMultiplier(TerrainConfig cfg) {
        if (!cfg.enabled) return 1.0;
        if (cfg.oreRichness <= 0.5) {
            return 0.20 + (cfg.oreRichness / 0.5) * 0.80;
        }
        return Math.min(3.2, 1.0 + (cfg.oreRichness - 0.5) * 1.1);
    }

    /**
     * Finds the exact safe dry spawn (x, z) near (0, 0) using the same heuristic as MinecraftServerMixin,
     * so the live Top-Down preview can display an accurate Spawn Point marker!
     */
    public static int[] findPreviewSpawnXZ(long seed, TerrainConfig cfg) {
        if (cfg.caveWorldMode) {
            return new int[]{0, 0};
        }
        ColumnSample origin = sampleColumn(seed, cfg, 0, 0);
        if (!origin.isOcean() && !origin.isRiver()
                && origin.surfaceY() >= cfg.seaLevel + 1 && origin.surfaceY() <= cfg.seaLevel + 48) {
            return new int[]{0, 0};
        }
        int bestX = 0, bestZ = 0;
        double bestScore = Double.MAX_VALUE;
        boolean found = false;
        for (int r = 16; r <= 1024; r += 16) {
            int step = r < 256 ? 16 : 32;
            for (int x = -r; x <= r; x += step) {
                for (int z = -r; z <= r; z += step) {
                    if (Math.abs(x) < r && Math.abs(z) < r) continue;
                    ColumnSample col = sampleColumn(seed, cfg, x, z);
                    if (!col.isOcean() && !col.isRiver() && col.surfaceY() >= cfg.seaLevel + 1) {
                        int nY = sampleColumn(seed, cfg, x + 6, z).surfaceY();
                        int slope = Math.abs(col.surfaceY() - nY);
                        double elevPenalty = Math.max(0, col.surfaceY() - (cfg.seaLevel + 35)) * 4.0;
                        double score = r + slope * 18.0 + elevPenalty;
                        if (score < bestScore) {
                            bestScore = score;
                            bestX = x;
                            bestZ = z;
                            found = true;
                        }
                    }
                }
            }
            if (found && bestScore < r + 40.0) break;
        }
        return new int[]{bestX, bestZ};
    }

    private static double smoothstep(double edge0, double edge1, double x) {
        double t = clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
