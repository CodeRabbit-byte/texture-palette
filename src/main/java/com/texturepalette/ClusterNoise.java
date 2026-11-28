package com.texturepalette;

import net.minecraft.util.math.BlockPos;

/** Smooth 3D value noise. Neighbouring blocks get similar values, so palette picks form patches. */
public final class ClusterNoise {
    private ClusterNoise() {}

    private static double hash(int x, int y, int z, long seed) {
        long h = seed;
        h ^= x * 0x9E3779B97F4A7C15L;
        h = Long.rotateLeft(h, 27) * 0xC2B2AE3D27D4EB4FL;
        h ^= y * 0x165667B19E3779F9L;
        h = Long.rotateLeft(h, 31) * 0x9E3779B97F4A7C15L;
        h ^= z * 0xD6E8FEB86659FD93L;
        h = Long.rotateLeft(h, 29) * 0xC2B2AE3D27D4EB4FL;
        h ^= (h >>> 32);
        return (h & 0xFFFFFFL) / (double) 0x1000000;
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** Returns 0..1. */
    public static double sample(BlockPos pos, int scale, long seed) {
        double fx = pos.getX() / (double) scale;
        double fy = pos.getY() / (double) scale;
        double fz = pos.getZ() / (double) scale;
        int x0 = (int) Math.floor(fx), y0 = (int) Math.floor(fy), z0 = (int) Math.floor(fz);
        double tx = smooth(fx - x0), ty = smooth(fy - y0), tz = smooth(fz - z0);

        double c000 = hash(x0, y0, z0, seed),         c100 = hash(x0 + 1, y0, z0, seed);
        double c010 = hash(x0, y0 + 1, z0, seed),     c110 = hash(x0 + 1, y0 + 1, z0, seed);
        double c001 = hash(x0, y0, z0 + 1, seed),     c101 = hash(x0 + 1, y0, z0 + 1, seed);
        double c011 = hash(x0, y0 + 1, z0 + 1, seed), c111 = hash(x0 + 1, y0 + 1, z0 + 1, seed);

        double x00 = lerp(c000, c100, tx), x10 = lerp(c010, c110, tx);
        double x01 = lerp(c001, c101, tx), x11 = lerp(c011, c111, tx);
        double y0v = lerp(x00, x10, ty), y1v = lerp(x01, x11, ty);
        double n = lerp(y0v, y1v, tz);

        // Value noise bunches around 0.5, so stretch it to use the full range
        return Math.max(0, Math.min(1, (n - 0.5) * 1.8 + 0.5));
    }
}
