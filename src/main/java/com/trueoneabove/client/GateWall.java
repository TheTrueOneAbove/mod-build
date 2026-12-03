package com.trueoneabove.client;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The wall of swords hanging in the sky: a staggered (hex) lattice, 240 blocks wide and 60 high, curving round the
 * caster. The lattice is jittered a little so it reads as a crowd of weapons, not a grid; swords nearest the middle
 * appear first and the ring of them spreads outward. The layout idea and the numbers come from the God Wand mod's
 * Sword Rain (MIT licence, copyright (c) 2026 HyIsNoob and God Wand contributors); the code here is our own.
 */
final class GateWall {
    private GateWall() {}

    static final double HALF_W = 120.0D, H_MIN = -30.0D, H_MAX = 30.0D, UP = 34.0D, BACK = 8.0D, CURVE = 720.0D;
    private static final double REACH = Math.hypot(300.0D, 89.0D);

    /** n cells of {x, h, distance from the middle (0..1)}, nearest the middle first. */
    static double[][] grid(int n) {
        double s = Math.sqrt(14400.0D / (n * 0.866D));
        List<double[]> cells;
        while ((cells = lattice(s)).size() < n) s *= 0.98D;
        double oh = -14.0D;
        cells.sort(Comparator.comparingDouble(c -> Math.hypot(c[0], c[1] - oh)));
        double[][] out = new double[n][];
        for (int i = 0; i < n; i++) {
            double[] c = cells.get(i);
            c[2] = Math.hypot(c[0], c[1] - oh) / REACH;
            out[i] = c;
        }
        return out;
    }

    private static List<double[]> lattice(double s) {
        List<double[]> cells = new ArrayList<>();
        double row = s * 0.866D;
        int j = (int) Math.ceil((H_MIN + 30.0D) / row - 1.0E-9D);
        double h;
        while ((h = -30.0D + j * row) <= H_MAX) {
            double shift = Math.floorMod(j, 2) * s / 2.0D + frac(Math.sin(j * 12.9898D) * 43758.5453D) * s * 0.45D;
            double x0 = -HALF_W + shift;
            for (int i = 0; ; i++) {
                double x = x0 + i * s;
                if (x > HALF_W + 1.0E-9D) break;
                double jx = frac(Math.sin(j * 12.9898D + i * 78.233D) * 43758.5453D), jy = frac(Math.sin(j * 39.346D + i * 11.135D) * 43758.5453D);
                cells.add(new double[]{x + (jx - 0.5D) * s * 0.5D, h + (jy - 0.5D) * s * 0.45D, 0.0D});
            }
            j++;
        }
        return cells;
    }

    private static double frac(double v) { return v - Math.floor(v); }

    /** Where a cell hangs: across the caster's view, curving round them, and a little behind. */
    static Vec3 point(double ox, double oy, double oz, double fx, double fz, double x, double h) {
        double depth = frac(Math.sin(x * 4.1D + h * 7.7D) * 43758.5453D);
        double back = BACK - x * x / CURVE + (depth - 0.5D) * 3.5D;
        double rx = -fz, rz = fx;
        return new Vec3(ox + rx * x - fx * back, oy + UP + h, oz + rz * x - fz * back);
    }
}
