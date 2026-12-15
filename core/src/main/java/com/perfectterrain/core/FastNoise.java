package com.perfectterrain.core;

/**
 * Deterministic, fast 2D & 3D gradient noise (Perlin/FBM/Ridged) with zero heap allocations per sample.
 */
public final class FastNoise {

    private FastNoise() {}

    public static long mixSeed(long seed, long salt) {
        long z = seed ^ salt;
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    private static int hash2(int x, int z, long seed) {
        long h = seed ^ (x * 0x27d4eb2dL) ^ (z * 0x165667b1L);
        h = (h ^ (h >>> 15)) * 0x85ebca6bL;
        h = (h ^ (h >>> 13)) * 0xc2b2ae35L;
        return (int) (h ^ (h >>> 16));
    }

    private static int hash3(int x, int y, int z, long seed) {
        long h = seed ^ (x * 0x27d4eb2dL) ^ (y * 0x165667b1L) ^ (z * 0x9e3779b9L);
        h = (h ^ (h >>> 15)) * 0x85ebca6bL;
        h = (h ^ (h >>> 13)) * 0xc2b2ae35L;
        return (int) (h ^ (h >>> 16));
    }

    private static double fade(double t) {
        return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
    }

    private static double lerp(double a, double b, double t) {
        return a + t * (b - a);
    }

    private static double grad2(int hash, double x, double z) {
        return switch (hash & 7) {
            case 0 -> x + z;
            case 1 -> -x + z;
            case 2 -> x - z;
            case 3 -> -x - z;
            case 4 -> x * 1.41421356;
            case 5 -> -x * 1.41421356;
            case 6 -> z * 1.41421356;
            default -> -z * 1.41421356;
        };
    }

    private static double grad3(int hash, double x, double y, double z) {
        int h = hash & 15;
        double u = h < 8 ? x : y;
        double v = h < 4 ? y : (h == 12 || h == 14 ? x : z);
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }

    public static double noise2D(double x, double z, long seed) {
        int x0 = (int) Math.floor(x);
        int z0 = (int) Math.floor(z);
        double xf = x - x0;
        double zf = z - z0;
        double u = fade(xf);
        double v = fade(zf);

        double n00 = grad2(hash2(x0, z0, seed), xf, zf);
        double n10 = grad2(hash2(x0 + 1, z0, seed), xf - 1.0, zf);
        double n01 = grad2(hash2(x0, z0 + 1, seed), xf, zf - 1.0);
        double n11 = grad2(hash2(x0 + 1, z0 + 1, seed), xf - 1.0, zf - 1.0);

        double nx0 = lerp(n00, n10, u);
        double nx1 = lerp(n01, n11, u);
        return lerp(nx0, nx1, v) * 0.70710678;
    }

    public static double noise3D(double x, double y, double z, long seed) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        int z0 = (int) Math.floor(z);
        double xf = x - x0;
        double yf = y - y0;
        double zf = z - z0;
        double u = fade(xf);
        double v = fade(yf);
        double w = fade(zf);

        double n000 = grad3(hash3(x0, y0, z0, seed), xf, yf, zf);
        double n100 = grad3(hash3(x0 + 1, y0, z0, seed), xf - 1, yf, zf);
        double n010 = grad3(hash3(x0, y0 + 1, z0, seed), xf, yf - 1, zf);
        double n110 = grad3(hash3(x0 + 1, y0 + 1, z0, seed), xf - 1, yf - 1, zf);
        double n001 = grad3(hash3(x0, y0, z0 + 1, seed), xf, yf, zf - 1);
        double n101 = grad3(hash3(x0 + 1, y0, z0 + 1, seed), xf - 1, yf, zf - 1);
        double n011 = grad3(hash3(x0, y0 + 1, z0 + 1, seed), xf, yf - 1, zf - 1);
        double n111 = grad3(hash3(x0 + 1, y0 + 1, z0 + 1, seed), xf - 1, yf - 1, zf - 1);

        double nx00 = lerp(n000, n100, u);
        double nx10 = lerp(n010, n110, u);
        double nx01 = lerp(n001, n101, u);
        double nx11 = lerp(n011, n111, u);

        double nxy0 = lerp(nx00, nx10, v);
        double nxy1 = lerp(nx01, nx11, v);
        return lerp(nxy0, nxy1, w);
    }

    public static double fbm2D(double x, double z, long seed, int octaves) {
        double sum = 0.0;
        double amp = 1.0;
        double norm = 0.0;
        double freq = 1.0;
        for (int i = 0; i < octaves; i++) {
            sum += noise2D(x * freq, z * freq, seed + i * 1013L) * amp;
            norm += amp;
            amp *= 0.5;
            freq *= 2.03;
        }
        return sum / norm;
    }

    public static double ridged2D(double x, double z, long seed, int octaves) {
        double sum = 0.0;
        double amp = 1.0;
        double norm = 0.0;
        double freq = 1.0;
        for (int i = 0; i < octaves; i++) {
            double n = 1.0 - Math.abs(noise2D(x * freq, z * freq, seed + i * 1619L));
            sum += n * n * amp;
            norm += amp;
            amp *= 0.5;
            freq *= 2.05;
        }
        return sum / norm;
    }

    /**
     * C-infinity smooth ridged noise using hyperbolic abs: sqrt(v^2 + k^2) - k.
     * Eliminates artificial paper-crease knife edges at zero crossings while letting
     * softness control broad natural alpine summits vs crisp jagged ridges.
     */
    public static double smoothRidged2D(double x, double z, long seed, int octaves, double softness) {
        double k = Math.max(0.015, softness);
        double invSpan = 1.0 / Math.max(0.25, 1.0 - k * 0.35);
        double sum = 0.0;
        double amp = 1.0;
        double norm = 0.0;
        double freq = 1.0;
        for (int i = 0; i < octaves; i++) {
            double v = noise2D(x * freq, z * freq, seed + i * 1619L);
            double smoothAbs = Math.sqrt(v * v + k * k) - k;
            double n = Math.max(0.0, 1.0 - smoothAbs * invSpan);
            // Smooth C1 bell-crest curve -> natural rounded summits instead of sharp ^ cusps!
            double shaped = n * n * (3.0 - 2.0 * n);
            sum += shaped * amp;
            norm += amp;
            amp *= 0.48;
            freq *= 2.05;
        }
        return sum / norm;
    }

    /** Deterministic pseudo-random [0, 1) from integer coords. */
    public static double cellRandom(int x, int y, int z, long seed) {
        int h = hash3(x, y, z, seed);
        return ((h >>> 1) & 0x7FFFFFFF) / (double) 0x80000000L;
    }
}
