package io.ticticboom.mods.mm.client.fx;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

public final class BeamLayer implements FxLayer {
    private static final int MAX_SEGMENTS = 64;
    private static final double ENDLESS_LENGTH = 1024;
    static final double ENDLESS_VIEW = 256;
    private static final double SPIN = Math.PI / 4;
    private static final double SHELL = 1.25 * Math.sqrt(2);
    private static final double SHELL_ALPHA = 32 / 255.0;

    private final Identifier texture;
    private final String from;
    private final String to;
    private final FxValue width;
    private final FxValue alpha;
    private final FxTint color;
    private final boolean portColor;
    private final boolean additive;
    private final boolean glow;
    private final int segments;
    private final double arc;
    private final double arcAngle;
    private final double jitter;
    private final double jitterRate;
    private final double scroll;
    private final double textureLength;
    private final double pulse;
    private final double pulseSpeed;
    private final double flicker;
    private final double taper;
    private final boolean endless;
    private final boolean beacon;
    @Nullable
    private final int[] links;

    private final int[] skip;
    @Nullable
    private final FxTurn turn;

    private BeamLayer(JsonObject json) {
        skip = FxSkip.parse(json);
        turn = FxTurn.parse(json);
        texture = FxTexture.required(json, "beam");
        from = json.has("from") ? json.get("from").getAsString() : "from";
        to = json.has("to") ? json.get("to").getAsString() : "to";
        width = FxValue.parse(json, "width", 0.15);
        alpha = FxValue.parse(json, "alpha", 1.0);
        color = FxTint.parse(json, "color", 0xFFFFFF);
        portColor = FxColor.port(json);
        String blend = json.has("blend") ? json.get("blend").getAsString() : "additive";
        if (!blend.equals("translucent") && !blend.equals("additive")) {
            throw new IllegalArgumentException("beam 'blend' must be translucent or additive");
        }
        additive = blend.equals("additive");
        glow = !json.has("glow") || json.get("glow").getAsBoolean();
        segments = Math.max(1, Math.min(MAX_SEGMENTS, json.has("segments") ? json.get("segments").getAsInt() : 16));
        arc = number(json, "arc", 0);
        arcAngle = Math.toRadians(number(json, "arc_angle", 0));
        jitter = Math.max(0, number(json, "jitter", 0));
        jitterRate = Math.max(0, number(json, "jitter_rate", 12));
        scroll = number(json, "scroll", 1.0);
        textureLength = Math.max(0.01, number(json, "texture_length", 1.0));
        pulse = number(json, "pulse", 0);
        pulseSpeed = number(json, "pulse_speed", 2.0);
        flicker = FxNoise.clamp(number(json, "flicker", 0));
        String shape = json.has("shape") ? json.get("shape").getAsString() : "flat";
        if (!shape.equals("flat") && !shape.equals("beacon")) {
            throw new IllegalArgumentException("beam 'shape' must be flat or beacon");
        }
        beacon = shape.equals("beacon");
        endless = json.has("endless") && json.get("endless").getAsBoolean();
        taper = endless ? 0 : FxNoise.clamp(number(json, "taper", 0));
        if (json.has("links")) {
            var list = json.getAsJsonArray("links");
            boolean flat = !list.isEmpty() && list.get(0).isJsonPrimitive();
            if (flat && list.size() % 2 != 0) {
                throw new IllegalArgumentException("beam 'links' must be a list of [from, to] point numbers");
            }
            links = new int[flat ? list.size() : list.size() * 2];
            for (int i = 0; i < list.size(); i++) {
                if (flat) {
                    links[i] = list.get(i).getAsInt();
                    continue;
                }
                var pair = list.get(i).getAsJsonArray();
                if (pair.size() != 2) {
                    throw new IllegalArgumentException("beam 'links' must be a list of [from, to] point numbers");
                }
                links[i * 2] = pair.get(0).getAsInt();
                links[i * 2 + 1] = pair.get(1).getAsInt();
            }
        } else {
            links = null;
        }
    }

    public static BeamLayer parse(JsonObject json) {
        return new BeamLayer(json);
    }

    private static double number(JsonObject json, String key, double fallback) {
        return json.has(key) ? json.get(key).getAsDouble() : fallback;
    }

    private boolean skipped(int fromIndex, int toIndex) {
        return FxSkip.has(skip, fromIndex) || (from.equals(to) && FxSkip.has(skip, toIndex));
    }

    @Override
    @Nullable
    public State create(FxShared shared) {
        double[] a = shared.points(from);
        double[] b = shared.points(to);
        if (a == null || b == null || a.length < 3 || b.length < 3) {
            FxLog.warnOnce("Beam layer: needs non-empty point anchors '{}' and '{}'", from, to);
            return null;
        }
        int n = a.length / 3;
        int m = b.length / 3;
        if (links != null) {
            int valid = 0;
            for (int k = 0; k < links.length; k += 2) {
                if (links[k] >= 0 && links[k] < n && links[k + 1] >= 0 && links[k + 1] < m && !skipped(links[k], links[k + 1])) {
                    valid++;
                }
            }
            Beam[] beams = new Beam[valid];
            int i = 0;
            for (int k = 0; k < links.length; k += 2) {
                if (links[k] < 0 || links[k] >= n || links[k + 1] < 0 || links[k + 1] >= m || skipped(links[k], links[k + 1])) {
                    continue;
                }
                int ia = links[k] * 3;
                int ib = links[k + 1] * 3;
                beams[i] = beam(shared, a, ia, b, ib, shared.seed() + (k / 2) * 977L);
                i++;
            }
            return new Beams(shared, beams);
        }
        int count = Math.max(n, m);
        int kept = 0;
        for (int i = 0; i < count; i++) {
            if (!skipped(i % n, i % m)) {
                kept++;
            }
        }
        Beam[] beams = new Beam[kept];
        int slot = 0;
        for (int i = 0; i < count; i++) {
            if (skipped(i % n, i % m)) {
                continue;
            }
            int ia = (i % n) * 3;
            int ib = (i % m) * 3;
            beams[slot++] = beam(shared, a, ia, b, ib, shared.seed() + i * 977L);
        }
        return new Beams(shared, beams);
    }

    private Beam beam(FxShared shared, double[] a, int ia, double[] b, int ib, long seed) {
        double dx = b[ib] - a[ia];
        double dy = b[ib + 1] - a[ia + 1];
        double dz = b[ib + 2] - a[ia + 2];
        if (turn != null) {
            double[] v = turn.turnPlaced(shared, dx, dy, dz);
            dx = v[0];
            dy = v[1];
            dz = v[2];
        }
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (endless && length > 1e-3) {
            double stretch = ENDLESS_LENGTH / length;
            dx *= stretch;
            dy *= stretch;
            dz *= stretch;
        }
        return new Beam(a[ia], a[ia + 1], a[ia + 2], a[ia] + dx, a[ia + 1] + dy, a[ia + 2] + dz, seed);
    }

    private final class Beam {
        final double ax;
        final double ay;
        final double az;
        final double dx;
        final double dy;
        final double dz;
        final double length;
        final double p1x;
        final double p1y;
        final double p1z;
        final double p2x;
        final double p2y;
        final double p2z;
        final double bowX;
        final double bowY;
        final double bowZ;
        final long seed;
        final double phase;
        final double[] px = new double[MAX_SEGMENTS + 1];
        final double[] py = new double[MAX_SEGMENTS + 1];
        final double[] pz = new double[MAX_SEGMENTS + 1];
        final double[] offA = new double[MAX_SEGMENTS + 1];
        final double[] offB = new double[MAX_SEGMENTS + 1];
        final double[] sx = new double[MAX_SEGMENTS + 1];
        final double[] sy = new double[MAX_SEGMENTS + 1];
        final double[] sz = new double[MAX_SEGMENTS + 1];
        double nextJitter;

        Beam(double ax, double ay, double az, double bx, double by, double bz, long seed) {
            this.ax = ax;
            this.ay = ay;
            this.az = az;
            this.dx = bx - ax;
            this.dy = by - ay;
            this.dz = bz - az;
            this.length = Math.sqrt(dx * dx + dy * dy + dz * dz);
            this.seed = seed;
            this.phase = FxNoise.hash(3, seed) * Math.PI * 2;
            double ux = length > 0 ? dx / length : 0;
            double uy = length > 0 ? dy / length : 1;
            double uz = length > 0 ? dz / length : 0;
            double rx = Math.abs(uy) < 0.9 ? 0 : 1;
            double ry = Math.abs(uy) < 0.9 ? 1 : 0;
            double c1x = uy * 0 - uz * ry;
            double c1y = uz * rx - ux * 0;
            double c1z = ux * ry - uy * rx;
            double l1 = Math.sqrt(c1x * c1x + c1y * c1y + c1z * c1z);
            c1x /= l1;
            c1y /= l1;
            c1z /= l1;
            this.p1x = c1x;
            this.p1y = c1y;
            this.p1z = c1z;
            this.p2x = uy * c1z - uz * c1y;
            this.p2y = uz * c1x - ux * c1z;
            this.p2z = ux * c1y - uy * c1x;
            double hx = -uz;
            double hz = ux;
            double hl = Math.sqrt(hx * hx + hz * hz);
            double cos = Math.cos(arcAngle);
            double sin = Math.sin(arcAngle);
            if (hl < 1e-3) {
                this.bowX = p1x * sin;
                this.bowY = cos;
                this.bowZ = p1z * sin;
            } else {
                this.bowX = hx / hl * sin;
                this.bowY = cos;
                this.bowZ = hz / hl * sin;
            }
        }
    }

    private final class Beams implements State {
        private final FxShared shared;
        private final Beam[] beams;
        private RenderType renderType;
        private RenderType shellType;
        private RenderType depthType;

        @Override
        public double reach() {
            return Math.abs(arc) + jitter * 1.5 + Math.max(width.idle(), width.working()) * (1 + Math.abs(pulse));
        }

        @Override
        @Nullable
        public AABB extent() {
            if (turn == null && !endless) {
                return null;
            }
            AABB box = null;
            for (Beam beam : beams) {
                var line = new AABB(beam.ax, beam.ay, beam.az, beam.ax + beam.dx, beam.ay + beam.dy, beam.az + beam.dz);
                box = box == null ? line : box.minmax(line);
            }
            return box;
        }

        @Override
        public boolean endless() {
            return endless;
        }

        Beams(FxShared shared, Beam[] beams) {
            this.shared = shared;
            this.beams = beams;
        }

        @Override
        public void reset() {
            for (Beam beam : beams) {
                beam.nextJitter = 0;
            }
        }

        @Override
        public void update(FxContext ctx) {
            if (jitter <= 0) {
                return;
            }
            for (Beam beam : beams) {
                if (ctx.time < beam.nextJitter) {
                    continue;
                }
                beam.nextJitter = ctx.time + (jitterRate > 0 ? 1.0 / jitterRate : 1e9);
                for (int k = 0; k <= segments; k++) {
                    beam.offA[k] = shared.random.nextDouble() * 2 - 1;
                    beam.offB[k] = shared.random.nextDouble() * 2 - 1;
                }
            }
        }

        private double flicker(FxContext ctx, Beam beam) {
            return flicker > 0 ? 1 - flicker * FxNoise.value(ctx.time * 18 + beam.phase * 10, beam.seed) : 1;
        }

        private double visible(FxContext ctx, Beam beam) {
            if (!endless || ctx.fullBright) {
                return 1;
            }
            double cx = ctx.cameraX - beam.ax, cy = ctx.cameraY - beam.ay, cz = ctx.cameraZ - beam.az;
            double t = FxNoise.clamp((cx * beam.dx + cy * beam.dy + cz * beam.dz) / (beam.length * beam.length));
            cx -= beam.dx * t;
            cy -= beam.dy * t;
            cz -= beam.dz * t;
            return FxNoise.clamp((ENDLESS_VIEW - Math.sqrt(cx * cx + cy * cy + cz * cz)) / (ENDLESS_VIEW * 0.17));
        }

        private int steps(Beam beam) {
            return arc != 0 || jitter != 0 || taper != 0 ? segments : Math.max(1, (int) Math.min(segments, Math.ceil(beam.length / 4)));
        }

        private boolean behind(FxContext ctx, Beam beam, double w) {
            double margin = Math.abs(arc) + jitter * 1.5 + w * (1 + Math.abs(pulse)) * SHELL;
            return ctx.behind(beam.ax, beam.ay, beam.az, margin) && ctx.behind(beam.ax + beam.dx, beam.ay + beam.dy, beam.az + beam.dz, margin);
        }

        private void path(Beam beam, int steps) {
            for (int k = 0; k <= steps; k++) {
                double t = (double) k / steps;
                double sag = arc * 4 * t * (1 - t);
                double amp = jitter * Math.sin(Math.PI * t);
                beam.px[k] = beam.ax + beam.dx * t + beam.bowX * sag + (beam.p1x * beam.offA[k] + beam.p2x * beam.offB[k]) * amp;
                beam.py[k] = beam.ay + beam.dy * t + beam.bowY * sag + (beam.p1y * beam.offA[k] + beam.p2y * beam.offB[k]) * amp;
                beam.pz[k] = beam.az + beam.dz * t + beam.bowZ * sag + (beam.p1z * beam.offA[k] + beam.p2z * beam.offB[k]) * amp;
            }
        }

        private void renderBeacon(FxContext ctx, double w, double a) {
            int tint = FxColor.pick(portColor, color, ctx);
            if (renderType == null) {
                renderType = RenderTypes.beaconBeam(texture, false);
                shellType = RenderTypes.beaconBeam(texture, true);
                depthType = FxRenderTypes.depth(texture, false);
            }
            ctx.buffers.getBuffer(renderType);
            for (int pass = 0; pass < 2; pass++) {
                boolean shell = pass == 1;
                for (Beam beam : beams) {
                    double seen = beam.length < 1e-3 || behind(ctx, beam, w) ? 0 : visible(ctx, beam);
                    if (seen <= 0) {
                        continue;
                    }
                    int steps = arc == 0 && jitter == 0 && taper == 0 ? 1 : segments;
                    if (!shell) {
                        path(beam, steps);
                    }
                    double strength = FxNoise.clamp(a * flicker(ctx, beam) * seen);
                    double radius = Math.max(0, w * 0.5 * (1 + pulse * Math.sin(ctx.time * pulseSpeed * Math.PI * 2 + beam.phase)));
                    int al = (int) (255 * strength * (shell ? SHELL_ALPHA : 1));
                    VertexConsumer vc = ctx.buffers.getBuffer(shell || al < 250 ? shellType : renderType);
                    column(ctx, vc, beam, steps, shell ? radius * SHELL : radius, shell ? SPIN : ctx.time * SPIN,
                            shell ? textureLength * 2.5 : textureLength, FxColor.argb(al, tint, 1.0));
                    if (!shell && al < 250 && FxBuffers.writesDepth(ctx)) {
                        column(ctx, FxBuffers.depth(depthType), beam, steps, radius, ctx.time * SPIN, textureLength, FxColor.argb(al, tint, 1.0));
                    }
                }
            }
        }

        private void column(FxContext ctx, VertexConsumer vc, Beam beam, int steps, double radius, double angle, double length, int col) {
            double shift = ctx.time * scroll / textureLength;
            shift -= Math.floor(shift);
            for (int side = 0; side < 4; side++) {
                double c0 = Math.cos(angle + side * Math.PI / 2), s0 = Math.sin(angle + side * Math.PI / 2);
                double x0 = beam.p1x * c0 + beam.p2x * s0, y0 = beam.p1y * c0 + beam.p2y * s0, z0 = beam.p1z * c0 + beam.p2z * s0;
                double x1 = beam.p2x * c0 - beam.p1x * s0, y1 = beam.p2y * c0 - beam.p1y * s0, z1 = beam.p2z * c0 - beam.p1z * s0;
                for (int k = 0; k < steps; k++) {
                    double t0 = (double) k / steps, t1 = (double) (k + 1) / steps;
                    double r0 = radius * (1 - taper * Math.abs(t0 * 2 - 1)), r1 = radius * (1 - taper * Math.abs(t1 * 2 - 1));
                    double ax = beam.px[k], ay = beam.py[k], az = beam.pz[k];
                    double bx = beam.px[k + 1], by = beam.py[k + 1], bz = beam.pz[k + 1];
                    float v0 = (float) (t0 * beam.length / length - shift);
                    float v1 = (float) (t1 * beam.length / length - shift);
                    FxMesh.facing(vc, ctx.pose,
                            ax + x0 * r0, ay + y0 * r0, az + z0 * r0, 0, v0,
                            bx + x0 * r1, by + y0 * r1, bz + z0 * r1, 0, v1,
                            bx + x1 * r1, by + y1 * r1, bz + z1 * r1, 1, v1,
                            ax + x1 * r0, ay + y1 * r0, az + z1 * r0, 1, v0,
                            col, LightCoordsUtil.FULL_BRIGHT, x0 + x1, y0 + y1, z0 + z1, 0, 1, 0);
                }
            }
        }

        @Override
        public void render(FxContext ctx) {
            double ws = ctx.intensity.now();
            double w = width.at(ws);
            double a = alpha.at(ws) * ctx.fade;
            if (w <= 0.001 || a <= 0.005) {
                return;
            }
            if (beacon) {
                renderBeacon(ctx, w, a);
                return;
            }
            if (renderType == null) {
                renderType = additive ? FxRenderTypes.additive(texture) : FxRenderTypes.translucent(texture);
                depthType = FxRenderTypes.depth(texture, additive);
            }
            VertexConsumer vc = ctx.buffers.getBuffer(renderType);
            VertexConsumer depth = FxBuffers.writesDepth(ctx) ? FxBuffers.depth(depthType) : null;
            double base = Math.floor(ctx.time * scroll / textureLength);
            for (Beam beam : beams) {
                if (beam.length < 1e-3 || behind(ctx, beam, w)) {
                    continue;
                }
                double seen = visible(ctx, beam);
                if (seen <= 0) {
                    continue;
                }
                double flick = flicker(ctx, beam);
                double bw = Math.max(0, w * (1 + pulse * Math.sin(ctx.time * pulseSpeed * Math.PI * 2 + beam.phase)));
                int light = glow || additive ? LightCoordsUtil.FULL_BRIGHT
                        : ctx.light(beam.ax + beam.dx * 0.5, beam.ay + beam.dy * 0.5, beam.az + beam.dz * 0.5);
                int al = (int) (255 * FxNoise.clamp(a * flick * seen));
                int tint = FxColor.pick(portColor, color, ctx);
                int col = additive ? FxColor.additive(al, tint) : FxColor.argb(al, tint, 1.0);
                int steps = steps(beam);
                path(beam, steps);
                double lastX = 0, lastY = 0, lastZ = 0;
                boolean haveSide = false;
                for (int k = 0; k <= steps; k++) {
                    int prev = Math.max(0, k - 1);
                    int next = Math.min(steps, k + 1);
                    double tx = beam.px[next] - beam.px[prev];
                    double ty = beam.py[next] - beam.py[prev];
                    double tz = beam.pz[next] - beam.pz[prev];
                    double cx = beam.px[k] - ctx.cameraX;
                    double cy = beam.py[k] - ctx.cameraY;
                    double cz = beam.pz[k] - ctx.cameraZ;
                    double nx = ty * cz - tz * cy;
                    double ny = tz * cx - tx * cz;
                    double nz = tx * cy - ty * cx;
                    double nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
                    if (nl < 1e-9) {
                        nx = lastX;
                        ny = lastY;
                        nz = lastZ;
                    } else {
                        nx /= nl;
                        ny /= nl;
                        nz /= nl;
                        if (haveSide && nx * lastX + ny * lastY + nz * lastZ < 0) {
                            nx = -nx;
                            ny = -ny;
                            nz = -nz;
                        }
                        lastX = nx;
                        lastY = ny;
                        lastZ = nz;
                        haveSide = true;
                    }
                    beam.sx[k] = nx;
                    beam.sy[k] = ny;
                    beam.sz[k] = nz;
                }
                if (!haveSide) {
                    continue;
                }
                for (int k = 0; k < steps; k++) {
                    double t0 = (double) k / steps;
                    double t1 = (double) (k + 1) / steps;
                    double h0 = bw * 0.5 * (1 - taper * Math.abs(t0 * 2 - 1));
                    double h1 = bw * 0.5 * (1 - taper * Math.abs(t1 * 2 - 1));
                    double x0 = beam.px[k], y0 = beam.py[k], z0 = beam.pz[k];
                    double x1 = beam.px[k + 1], y1 = beam.py[k + 1], z1 = beam.pz[k + 1];
                    double ax0 = beam.sx[k] * h0, ay0 = beam.sy[k] * h0, az0 = beam.sz[k] * h0;
                    double ax1 = beam.sx[k + 1] * h1, ay1 = beam.sy[k + 1] * h1, az1 = beam.sz[k + 1] * h1;
                    float v0 = (float) (t0 * beam.length / textureLength - ctx.time * scroll / textureLength + base);
                    float v1 = (float) (t1 * beam.length / textureLength - ctx.time * scroll / textureLength + base);
                    FxMesh.facing(vc, ctx.pose,
                            x0 + ax0, y0 + ay0, z0 + az0, 0, v0,
                            x1 + ax1, y1 + ay1, z1 + az1, 0, v1,
                            x1 - ax1, y1 - ay1, z1 - az1, 1, v1,
                            x0 - ax0, y0 - ay0, z0 - az0, 1, v0,
                            col, light, ctx.cameraX - (x0 + x1) * 0.5, ctx.cameraY - (y0 + y1) * 0.5, ctx.cameraZ - (z0 + z1) * 0.5, 0, 1, 0);
                    if (depth != null) {
                        FxMesh.facing(depth, ctx.pose,
                                x0 + ax0, y0 + ay0, z0 + az0, 0, v0,
                                x1 + ax1, y1 + ay1, z1 + az1, 0, v1,
                                x1 - ax1, y1 - ay1, z1 - az1, 1, v1,
                                x0 - ax0, y0 - ay0, z0 - az0, 1, v0,
                                col, light, ctx.cameraX - (x0 + x1) * 0.5, ctx.cameraY - (y0 + y1) * 0.5, ctx.cameraZ - (z0 + z1) * 0.5, 0, 1, 0);
                    }
                }
            }
        }
    }
}
