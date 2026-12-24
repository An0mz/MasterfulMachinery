package io.ticticboom.mods.mm.client.fx;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

public record FxTint(int idle, int working) {
    public static FxTint of(int rgb) {
        return new FxTint(rgb, rgb);
    }

    public static FxTint parse(JsonObject json, String key, int fallback) {
        if (!json.has(key)) {
            return of(fallback);
        }
        JsonElement el = json.get(key);
        if (!el.isJsonObject()) {
            return of(FxColor.parse(json, key, fallback));
        }
        JsonObject o = el.getAsJsonObject();
        if (!o.has("idle") && !o.has("working")) {
            throw new IllegalArgumentException("'" + key + "' needs an idle or a working colour");
        }
        return new FxTint(FxColor.parse(o, o.has("idle") ? "idle" : "working", fallback),
                FxColor.parse(o, o.has("working") ? "working" : "idle", fallback));
    }

    public int at(double intensity) {
        if (idle == working) {
            return idle;
        }
        return mix(idle, working, FxNoise.clamp(intensity));
    }

    static int mix(int from, int to, double t) {
        return channel(from, to, 16, t) << 16 | channel(from, to, 8, t) << 8 | channel(from, to, 0, t);
    }

    private static int channel(int from, int to, int shift, double t) {
        int a = (from >> shift) & 0xFF;
        int b = (to >> shift) & 0xFF;
        return (int) Math.round(a + (b - a) * t);
    }
}
