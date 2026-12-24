package io.ticticboom.mods.mm.client.fx;

import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

public final class FxTurn {
    private final double tiltCos;
    private final double tiltSin;
    private final double turnCos;
    private final double turnSin;

    private FxTurn(double tilt, double turn) {
        tiltCos = Math.cos(Math.toRadians(tilt));
        tiltSin = Math.sin(Math.toRadians(tilt));
        turnCos = Math.cos(Math.toRadians(turn));
        turnSin = Math.sin(Math.toRadians(turn));
    }

    @Nullable
    public static FxTurn parse(JsonObject json) {
        double tilt = json.has("tilt") ? json.get("tilt").getAsDouble() : 0;
        double turn = json.has("turn") ? json.get("turn").getAsDouble() : 0;
        return tilt == 0 && turn == 0 ? null : new FxTurn(tilt, turn);
    }

    public double[] apply(double x, double y, double z) {
        double ty = y * tiltCos + z * tiltSin;
        double tz = z * tiltCos - y * tiltSin;
        return new double[]{x * turnCos - tz * turnSin, ty, x * turnSin + tz * turnCos};
    }

    public double[] undo(double x, double y, double z) {
        double tx = x * turnCos + z * turnSin;
        double tz = z * turnCos - x * turnSin;
        return new double[]{tx, y * tiltCos - tz * tiltSin, y * tiltSin + tz * tiltCos};
    }

    double[] placed(FxShared shared, double x, double y, double z) {
        double[] v = apply(x, y, z);
        return new double[]{shared.rotateX(v[0], v[2]), v[1], shared.rotateZ(v[0], v[2])};
    }

    double[] turnPlaced(FxShared shared, double x, double y, double z) {
        double lx = shared.rotateX(1, 0) * x + shared.rotateZ(1, 0) * z;
        double lz = shared.rotateX(0, 1) * x + shared.rotateZ(0, 1) * z;
        return placed(shared, lx, y, lz);
    }
}
