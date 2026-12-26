package io.ticticboom.mods.mm.client.fx;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

public final class EmitterLayer implements FxLayer {
    private final ResourceLocation texture;
    private final String at;
    private final FxValue rate;
    private final int max;
    private final double lifeMin;
    private final double lifeMax;
    private final double[] velocity;
    private final double[] velocitySpread;
    private final double[] box;
    private final double gravity;
    private final double drag;
    private final double sizeStart;
    private final double sizeEnd;
    private final FxTint colorStart;
    private final FxTint colorEnd;
    private final boolean portColor;
    private final double alphaStart;
    private final double alphaEnd;
    private final int frames;
    private final double spinMin;
    private final double spinMax;
    private final boolean glow;
    private final boolean additive;
    private final boolean collide;
    private final boolean smooth;
    private final double fadeIn;
    private final double turbulence;
    private final double sizeSpread;
    private final boolean easeOut;

    private final int[] skip;
    @Nullable
    private final FxTurn turn;

    private EmitterLayer(JsonObject json) {
        skip = FxSkip.parse(json);
        turn = FxTurn.parse(json);
        texture = FxTexture.required(json, "emitter");
        at = json.has("at") ? json.get("at").getAsString() : "emit";
        rate = FxValue.parse(json, "rate", 10);
        max = Math.max(1, Math.min(1024, json.has("max") ? json.get("max").getAsInt() : 128));
        double[] life = pair(json, "life", 1.0, 1.5);
        lifeMin = Math.max(0.05, Math.min(life[0], life[1]));
        lifeMax = Math.max(lifeMin, Math.max(life[0], life[1]));
        velocity = vector(json, "velocity");
        velocitySpread = vector(json, "velocity_spread");
        box = vector(json, "box");
        gravity = number(json, "gravity", 0);
        drag = Math.max(0, number(json, "drag", 0));
        double[] size = pair(json, "size", 0.2, 0.2);
        sizeStart = size[0];
        sizeEnd = size[1];
        JsonElement color = json.get("color");
        boolean split = color != null && color.isJsonObject();
        int[] idle = colors(split ? state(color.getAsJsonObject(), "idle", "working") : color);
        int[] working = colors(split ? state(color.getAsJsonObject(), "working", "idle") : color);
        colorStart = new FxTint(idle[0], working[0]);
        colorEnd = new FxTint(idle[1], working[1]);
        portColor = FxColor.port(json);
        double[] alpha = pair(json, "alpha", 1.0, 0.0);
        alphaStart = alpha[0];
        alphaEnd = alpha[1];
        frames = Math.max(1, json.has("frames") ? json.get("frames").getAsInt() : 1);
        double[] spin = pair(json, "spin", 0, 0);
        spinMin = Math.toRadians(Math.min(spin[0], spin[1]));
        spinMax = Math.toRadians(Math.max(spin[0], spin[1]));
        glow = json.has("glow") && json.get("glow").getAsBoolean();
        String blend = json.has("blend") ? json.get("blend").getAsString() : "translucent";
        if (!blend.equals("translucent") && !blend.equals("additive")) {
            throw new IllegalArgumentException("emitter 'blend' must be translucent or additive");
        }
        additive = blend.equals("additive");
        collide = json.has("collide") && json.get("collide").getAsBoolean();
        smooth = frames == 1 && (!json.has("smooth") || json.get("smooth").getAsBoolean());
        fadeIn = FxNoise.clamp(number(json, "fade_in", 0));
        turbulence = Math.max(0, number(json, "turbulence", 0));
        sizeSpread = FxNoise.clamp(number(json, "size_spread", 0));
        String curve = json.has("size_curve") ? json.get("size_curve").getAsString() : "linear";
        if (!curve.equals("linear") && !curve.equals("ease_out")) {
            throw new IllegalArgumentException("emitter 'size_curve' must be linear or ease_out");
        }
        easeOut = curve.equals("ease_out");
    }

    public static EmitterLayer parse(JsonObject json) {
        return new EmitterLayer(json);
    }

    private static double number(JsonObject json, String key, double fallback) {
        return json.has(key) ? json.get(key).getAsDouble() : fallback;
    }

    private static double[] pair(JsonObject json, String key, double first, double second) {
        if (!json.has(key)) {
            return new double[]{first, second};
        }
        JsonElement el = json.get(key);
        if (el.isJsonArray()) {
            JsonArray a = el.getAsJsonArray();
            if (a.size() != 2) {
                throw new IllegalArgumentException("emitter '" + key + "' must be a number or [start, end]");
            }
            return new double[]{a.get(0).getAsDouble(), a.get(1).getAsDouble()};
        }
        double v = el.getAsDouble();
        return new double[]{v, v};
    }

    private static double[] vector(JsonObject json, String key) {
        if (!json.has(key)) {
            return new double[]{0, 0, 0};
        }
        JsonElement el = json.get(key);
        if (!el.isJsonArray() || el.getAsJsonArray().size() != 3) {
            throw new IllegalArgumentException("emitter '" + key + "' must be [x, y, z]");
        }
        JsonArray a = el.getAsJsonArray();
        return new double[]{a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()};
    }

    private static JsonElement state(JsonObject color, String key, String other) {
        if (!color.has("idle") && !color.has("working")) {
            throw new IllegalArgumentException("emitter 'color' needs an idle or a working colour");
        }
        return color.get(color.has(key) ? key : other);
    }

    private static int[] colors(@Nullable JsonElement el) {
        if (el == null) {
            return new int[]{0xFFFFFF, 0xFFFFFF};
        }
        var holder = new JsonObject();
        if (el.isJsonArray()) {
            JsonArray a = el.getAsJsonArray();
            if (a.size() != 2) {
                throw new IllegalArgumentException("emitter 'color' must be a colour or [start, end]");
            }
            holder.add("a", a.get(0));
            holder.add("b", a.get(1));
            return new int[]{FxColor.parse(holder, "a", 0xFFFFFF), FxColor.parse(holder, "b", 0xFFFFFF)};
        }
        holder.add("a", el);
        int c = FxColor.parse(holder, "a", 0xFFFFFF);
        return new int[]{c, c};
    }

    @Override
    @Nullable
    public State create(FxShared shared) {
        double[] points = shared.points(at);
        if (points != null) {
            points = FxSkip.keep(points, skip);
        }
        long[] cells = points == null ? shared.area(at) : null;
        if ((points == null || points.length < 3) && (cells == null || cells.length == 0)) {
            FxLog.warnOnce("Emitter layer: no point or area anchor named '{}', or it is empty", at);
            return null;
        }
        return new Particles(shared, points, cells);
    }

    private final class Particles implements State {
        private final FxShared shared;
        @Nullable
        private final double[] points;
        @Nullable
        private final long[] cells;
        private final double[] x = new double[max];
        private final double[] y = new double[max];
        private final double[] z = new double[max];
        private final double[] vx = new double[max];
        private final double[] vy = new double[max];
        private final double[] vz = new double[max];
        private final double[] age = new double[max];
        private final double[] life = new double[max];
        private final double[] roll = new double[max];
        private final double[] spin = new double[max];
        private final boolean[] stuck = new boolean[max];
        private final boolean[] free = new boolean[max];
        private final int[] lights = new int[max];
        private final double[] scale = new double[max];
        private final long[] noise = new long[max];
        private final double baseVx;
        private final double baseVz;
        private final double spreadVx;
        private final double spreadVz;
        private final double boxX;
        private final double boxZ;
        @Nullable
        private final double[] axes;
        private int count;
        private double pending;
        private RenderType renderType;
        private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        Particles(FxShared shared, @Nullable double[] points, @Nullable long[] cells) {
            this.shared = shared;
            this.points = points;
            this.cells = cells;
            this.baseVx = shared.rotateX(velocity[0], velocity[2]);
            this.baseVz = shared.rotateZ(velocity[0], velocity[2]);
            this.spreadVx = Math.abs(shared.rotateX(velocitySpread[0], velocitySpread[2]));
            this.spreadVz = Math.abs(shared.rotateZ(velocitySpread[0], velocitySpread[2]));
            this.boxX = Math.abs(shared.rotateX(box[0], box[2]));
            this.boxZ = Math.abs(shared.rotateZ(box[0], box[2]));
            if (turn == null) {
                this.axes = null;
            } else {
                double[] ax = turn.placed(shared, 1, 0, 0);
                double[] ay = turn.placed(shared, 0, 1, 0);
                double[] az = turn.placed(shared, 0, 0, 1);
                this.axes = new double[]{ax[0], ay[0], az[0], ax[1], ay[1], az[1], ax[2], ay[2], az[2]};
            }
        }

        @Override
        public void reset() {
            count = 0;
            pending = 0;
        }

        @Override
        public double reach() {
            double speed = Math.sqrt(velocity[0] * velocity[0] + velocity[1] * velocity[1] + velocity[2] * velocity[2])
                    + Math.sqrt(velocitySpread[0] * velocitySpread[0] + velocitySpread[1] * velocitySpread[1] + velocitySpread[2] * velocitySpread[2]);
            double fallen = 0.5 * Math.abs(gravity) * lifeMax * lifeMax;
            double boxReach = turn != null ? Math.sqrt(box[0] * box[0] + box[1] * box[1] + box[2] * box[2])
                    : Math.max(Math.abs(box[0]), Math.max(Math.abs(box[1]), Math.abs(box[2])));
            double drift = 0.5 * turbulence * lifeMax * lifeMax;
            return Math.min(64, speed * lifeMax + fallen + drift + boxReach + Math.max(sizeStart, sizeEnd) * (1 + sizeSpread));
        }

        private double signed(double range) {
            return range == 0 ? 0 : (shared.random.nextDouble() * 2 - 1) * range;
        }

        private void spawn(FxContext ctx) {
            int i = count++;
            if (points != null) {
                int p = shared.random.nextInt(points.length / 3) * 3;
                if (axes == null) {
                    x[i] = points[p] + signed(boxX);
                    y[i] = points[p + 1] + signed(box[1]);
                    z[i] = points[p + 2] + signed(boxZ);
                } else {
                    double bx = signed(box[0]);
                    double by = signed(box[1]);
                    double bz = signed(box[2]);
                    x[i] = points[p] + turned(0, bx, by, bz);
                    y[i] = points[p + 1] + turned(3, bx, by, bz);
                    z[i] = points[p + 2] + turned(6, bx, by, bz);
                }
            } else {
                long cell = cells[shared.random.nextInt(cells.length)];
                x[i] = BlockPos.getX(cell) + shared.random.nextDouble();
                y[i] = BlockPos.getY(cell) + shared.random.nextDouble();
                z[i] = BlockPos.getZ(cell) + shared.random.nextDouble();
            }
            if (axes == null) {
                vx[i] = baseVx + signed(spreadVx);
                vy[i] = velocity[1] + signed(velocitySpread[1]);
                vz[i] = baseVz + signed(spreadVz);
            } else {
                double sx = velocity[0] + signed(velocitySpread[0]);
                double sy = velocity[1] + signed(velocitySpread[1]);
                double sz = velocity[2] + signed(velocitySpread[2]);
                vx[i] = turned(0, sx, sy, sz);
                vy[i] = turned(3, sx, sy, sz);
                vz[i] = turned(6, sx, sy, sz);
            }
            age[i] = 0;
            life[i] = lifeMin + (lifeMax - lifeMin) * shared.random.nextDouble();
            roll[i] = shared.random.nextDouble() * Math.PI * 2;
            spin[i] = spinMin + (spinMax - spinMin) * shared.random.nextDouble();
            stuck[i] = false;
            scale[i] = 1 + signed(sizeSpread);
            noise[i] = shared.random.nextLong();
            boolean inside = blocked(ctx, x[i], y[i], z[i]);
            free[i] = collide && inside;
            lights[i] = glow || additive ? LightTexture.FULL_BRIGHT : ctx.light(x[i], y[i] + (inside ? 1 : 0), z[i]);
        }

        private double turned(int row, double px, double py, double pz) {
            return axes[row] * px + axes[row + 1] * py + axes[row + 2] * pz;
        }

        private void remove(int i) {
            int last = --count;
            x[i] = x[last];
            y[i] = y[last];
            z[i] = z[last];
            vx[i] = vx[last];
            vy[i] = vy[last];
            vz[i] = vz[last];
            age[i] = age[last];
            life[i] = life[last];
            roll[i] = roll[last];
            spin[i] = spin[last];
            stuck[i] = stuck[last];
            free[i] = free[last];
            lights[i] = lights[last];
            scale[i] = scale[last];
            noise[i] = noise[last];
        }

        private boolean blocked(FxContext ctx, double px, double py, double pz) {
            cursor.set(ctx.origin.getX() + (int) Math.floor(px), ctx.origin.getY() + (int) Math.floor(py), ctx.origin.getZ() + (int) Math.floor(pz));
            var state = ctx.level.getBlockState(cursor);
            return !state.isAir() && !state.getCollisionShape(ctx.level, cursor).isEmpty();
        }

        @Override
        public void update(FxContext ctx) {
            double dt = Math.min(ctx.dt, 0.25);
            double budget = FxSettings.maxParticles <= 0 ? 0 : FxStats.lastParticles > FxSettings.maxParticles
                    ? (double) FxSettings.maxParticles / FxStats.lastParticles : 1;
            double detail = ctx.lod == 0 ? 1 : ctx.lod == 1 ? 0.6 : 0.35;
            double spawnScale = ctx.fullBright ? 1 : FxSettings.particleScale * detail * budget;
            pending += Math.max(0, rate.at(ctx.intensity.now())) * dt * spawnScale;
            while (pending >= 1) {
                if (count == max) {
                    pending = 0;
                    break;
                }
                pending -= 1;
                spawn(ctx);
            }
            double damp = Math.max(0, 1 - drag * dt);
            for (int i = count - 1; i >= 0; i--) {
                age[i] += dt;
                if (age[i] >= life[i]) {
                    remove(i);
                    continue;
                }
                roll[i] += spin[i] * dt;
                if (stuck[i]) {
                    continue;
                }
                vy[i] -= gravity * dt;
                if (turbulence > 0) {
                    double t = age[i] * 0.9;
                    vx[i] += (FxNoise.value(t, noise[i]) - 0.5) * 2 * turbulence * dt;
                    vz[i] += (FxNoise.value(t, noise[i] + 17) - 0.5) * 2 * turbulence * dt;
                    vy[i] += (FxNoise.value(t, noise[i] + 31) - 0.5) * turbulence * dt;
                }
                vx[i] *= damp;
                vy[i] *= damp;
                vz[i] *= damp;
                double nx = x[i] + vx[i] * dt;
                double ny = y[i] + vy[i] * dt;
                double nz = z[i] + vz[i] * dt;
                if (collide) {
                    boolean hit = blocked(ctx, nx, ny, nz);
                    if (free[i]) {
                        if (!hit) {
                            free[i] = false;
                        }
                    } else if (hit) {
                        stuck[i] = true;
                        continue;
                    }
                }
                x[i] = nx;
                y[i] = ny;
                z[i] = nz;
            }
        }

        @Override
        public void render(FxContext ctx) {
            if (count == 0) {
                return;
            }
            FxStats.particles += count;
            if (renderType == null) {
                renderType = smooth ? FxRenderTypes.soft(texture, additive) : additive ? FxRenderTypes.additive(texture) : RenderType.entityTranslucent(texture);
            }
            VertexConsumer vc = ctx.buffers.getBuffer(renderType);
            float frameHeight = 1f / frames;
            double ws = ctx.intensity.now();
            int start = colorStart.at(ws);
            int end = colorEnd.at(ws);
            if (portColor && ctx.portColor >= 0) {
                double startLuma = FxColor.luminance(start);
                double endShade = startLuma <= 0 ? 1 : Math.min(2, FxColor.luminance(end) / startLuma);
                start = ctx.portColor;
                end = FxColor.argb(0, ctx.portColor, endShade);
            }
            for (int i = 0; i < count; i++) {
                double f = Math.min(1, age[i] / life[i]);
                double g = easeOut ? 1 - (1 - f) * (1 - f) : f;
                double size = (sizeStart + (sizeEnd - sizeStart) * g) * 0.5 * scale[i];
                if (size <= 0) {
                    continue;
                }
                if (ctx.behind(x[i], y[i], z[i], size * 1.5)) {
                    continue;
                }
                double ex = x[i] - ctx.cameraX;
                double ey = y[i] - ctx.cameraY;
                double ez = z[i] - ctx.cameraZ;
                if (size * size < (ex * ex + ey * ey + ez * ez) * 0.000004) {
                    continue;
                }
                double alpha = (alphaStart + (alphaEnd - alphaStart) * f) * ctx.fade;
                if (fadeIn > 0 && f < fadeIn) {
                    alpha *= f / fadeIn;
                }
                int alphaByte = (int) (255 * FxNoise.clamp(alpha));
                if (alphaByte < 2) {
                    continue;
                }
                int col = mix(start, end, f, alphaByte);
                double cos = Mth.cos((float) roll[i]);
                double sin = Mth.sin((float) roll[i]);
                double ax = (ctx.leftX * cos + ctx.upX * sin) * size;
                double ay = (ctx.leftY * cos + ctx.upY * sin) * size;
                double az = (ctx.leftZ * cos + ctx.upZ * sin) * size;
                double bx = (ctx.upX * cos - ctx.leftX * sin) * size;
                double by = (ctx.upY * cos - ctx.leftY * sin) * size;
                double bz = (ctx.upZ * cos - ctx.leftZ * sin) * size;
                int frame = Math.min(frames - 1, (int) (f * frames));
                float v0 = frame * frameHeight;
                float v1 = v0 + frameHeight;
                FxMesh.facing(vc, ctx.pose,
                        x[i] + ax + bx, y[i] + ay + by, z[i] + az + bz, 0, v0,
                        x[i] + ax - bx, y[i] + ay - by, z[i] + az - bz, 0, v1,
                        x[i] - ax - bx, y[i] - ay - by, z[i] - az - bz, 1, v1,
                        x[i] - ax + bx, y[i] - ay + by, z[i] - az + bz, 1, v0,
                        col, lights[i], -ctx.lookX, -ctx.lookY, -ctx.lookZ, 0, 1, 0);
            }
        }

        private int mix(int a, int b, double f, int alpha) {
            int r = (int) (((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * f);
            int g = (int) (((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * f);
            int bl = (int) ((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * f);
            if (additive) {
                r = r * alpha / 255;
                g = g * alpha / 255;
                bl = bl * alpha / 255;
                alpha = 255;
            }
            return alpha << 24 | r << 16 | g << 8 | bl;
        }
    }
}
