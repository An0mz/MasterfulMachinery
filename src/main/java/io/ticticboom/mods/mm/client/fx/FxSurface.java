package io.ticticboom.mods.mm.client.fx;

import it.unimi.dsi.fastutil.doubles.DoubleRBTreeSet;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.List;

final class FxSurface {
    private static final double EPSILON = 1e-6;

    @FunctionalInterface
    interface Sink {
        void quad(AABB rect, AABB surface);
    }

    private FxSurface() {
    }

    static void collect(List<AABB> boxes, Direction dir, @Nullable List<AABB> neighbour, Sink sink) {
        Direction.Axis a = dir.getAxis();
        Direction.Axis u = a == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
        Direction.Axis v = a == Direction.Axis.Y ? Direction.Axis.Z : Direction.Axis.Y;
        double[] as = cuts(boxes, a, null);
        double[] us = cuts(boxes, u, neighbour);
        double[] vs = cuts(boxes, v, neighbour);
        int na = as.length - 1, nu = us.length - 1, nv = vs.length - 1;
        boolean[][][] filled = new boolean[na][nu][nv];
        for (AABB box : boxes) {
            for (int i = 0; i < na; i++) {
                if (!spans(box, a, as, i)) {
                    continue;
                }
                fill(filled[i], box, u, us, v, vs);
            }
        }
        boolean positive = dir.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        boolean[][] covered = new boolean[nu][nv];
        if (neighbour != null) {
            for (AABB box : neighbour) {
                if (positive ? box.min(a) <= EPSILON : box.max(a) >= 1 - EPSILON) {
                    fill(covered, box, u, us, v, vs);
                }
            }
        }
        for (int i = 0; i < na; i++) {
            int next = positive ? i + 1 : i - 1;
            double plane = positive ? as[i + 1] : as[i];
            boolean edge = Math.abs(plane - (positive ? 1 : 0)) < EPSILON;
            boolean[][] open = new boolean[nu][nv];
            int minU = nu, maxU = -1, minV = nv, maxV = -1;
            for (int j = 0; j < nu; j++) {
                for (int k = 0; k < nv; k++) {
                    if (!filled[i][j][k] || next >= 0 && next < na && filled[next][j][k]) {
                        continue;
                    }
                    minU = Math.min(minU, j);
                    maxU = Math.max(maxU, j);
                    minV = Math.min(minV, k);
                    maxV = Math.max(maxV, k);
                    open[j][k] = !edge || !covered[j][k];
                }
            }
            if (maxU < 0) {
                continue;
            }
            AABB surface = rect(a, plane, us[minU], us[maxU + 1], vs[minV], vs[maxV + 1]);
            for (int j = 0; j < nu; j++) {
                for (int k = 0; k < nv; k++) {
                    if (!open[j][k]) {
                        continue;
                    }
                    int endV = k + 1;
                    while (endV < nv && open[j][endV]) {
                        endV++;
                    }
                    int endU = j + 1;
                    while (endU < nu && row(open[endU], k, endV)) {
                        endU++;
                    }
                    for (int x = j; x < endU; x++) {
                        for (int y = k; y < endV; y++) {
                            open[x][y] = false;
                        }
                    }
                    sink.quad(rect(a, plane, us[j], us[endU], vs[k], vs[endV]), surface);
                }
            }
        }
    }

    private static boolean row(boolean[] open, int from, int to) {
        for (int k = from; k < to; k++) {
            if (!open[k]) {
                return false;
            }
        }
        return true;
    }

    private static void fill(boolean[][] target, AABB box, Direction.Axis u, double[] us, Direction.Axis v, double[] vs) {
        for (int j = 0; j < us.length - 1; j++) {
            if (!spans(box, u, us, j)) {
                continue;
            }
            for (int k = 0; k < vs.length - 1; k++) {
                target[j][k] |= spans(box, v, vs, k);
            }
        }
    }

    private static boolean spans(AABB box, Direction.Axis axis, double[] cuts, int index) {
        double middle = (cuts[index] + cuts[index + 1]) / 2;
        return box.min(axis) < middle && box.max(axis) > middle;
    }

    private static double[] cuts(List<AABB> boxes, Direction.Axis axis, @Nullable List<AABB> neighbour) {
        var set = new DoubleRBTreeSet();
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (AABB box : boxes) {
            set.add(box.min(axis));
            set.add(box.max(axis));
            min = Math.min(min, box.min(axis));
            max = Math.max(max, box.max(axis));
        }
        if (neighbour != null) {
            for (AABB box : neighbour) {
                if (box.min(axis) > min && box.min(axis) < max) {
                    set.add(box.min(axis));
                }
                if (box.max(axis) > min && box.max(axis) < max) {
                    set.add(box.max(axis));
                }
            }
        }
        return set.toDoubleArray();
    }

    private static AABB rect(Direction.Axis a, double plane, double u0, double u1, double v0, double v1) {
        return switch (a) {
            case X -> new AABB(plane, v0, u0, plane, v1, u1);
            case Y -> new AABB(u0, plane, v0, u1, plane, v1);
            case Z -> new AABB(u0, v0, plane, u1, v1, plane);
        };
    }
}
