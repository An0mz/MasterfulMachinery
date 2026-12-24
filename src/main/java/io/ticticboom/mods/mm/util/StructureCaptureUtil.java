package io.ticticboom.mods.mm.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import io.ticticboom.mods.mm.Ref;
import io.ticticboom.mods.mm.controller.IControllerPart;
import io.ticticboom.mods.mm.model.PortModel;
import io.ticticboom.mods.mm.port.IPortPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

public class StructureCaptureUtil {

    private static final Set<String> SHAPE_PROPERTIES = Set.of("half", "type", "shape", "face", "attachment", "hinge", "rotation", "orientation", "connection");

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static final char[] KEYS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789".toCharArray();

    public static class CaptureResult {
        public boolean success;
        public String error;
        public String baseName;
        public String jsonPath;
        public String jsPath;
        public String nbtPath; // will be null when NBT generation disabled
    }

    public static CaptureResult captureAndSave(Level level, BlockPos p1, BlockPos p2, String playerName) {
        CaptureResult r = new CaptureResult();
        if (!(level instanceof ServerLevel serverLevel)) {
            r.success = false;
            r.error = "Must be run on server";
            return r;
        }

        int minX = Math.min(p1.getX(), p2.getX());
        int maxX = Math.max(p1.getX(), p2.getX());
        int minY = Math.min(p1.getY(), p2.getY());
        int maxY = Math.max(p1.getY(), p2.getY());
        int minZ = Math.min(p1.getZ(), p2.getZ());
        int maxZ = Math.max(p1.getZ(), p2.getZ());

        int dx = maxX - minX + 1;
        int dy = maxY - minY + 1;
        int dz = maxZ - minZ + 1;

        long maxBlocks = 50000L; // default limit
        long count = 0L;

        Map<String, Character> keyMap = new LinkedHashMap<>();
        Map<Character, JsonObject> keyDefs = new LinkedHashMap<>();
        Set<Character> usedChars = new HashSet<>();

        ResourceLocation foundController = null;
        BlockPos controllerPos = null;

        // grid to hold characters for rotation; index: [relY][relZ][relX]
        char[][][] grid = new char[dy][dz][dx];
        for (int yy = 0; yy < dy; yy++) for (int zz = 0; zz < dz; zz++) for (int xx = 0; xx < dx; xx++) grid[yy][zz][xx] = ' ';

        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (serverLevel.isLoaded(pos) && serverLevel.getBlockState(pos).getBlock() instanceof IControllerPart part) {
                        if (controllerPos != null) {
                            r.success = false;
                            r.error = "More than one machine controller between the two corners. Select one machine at a time";
                            return r;
                        }
                        foundController = Ref.id(part.getModel().id());
                        controllerPos = pos;
                    }
                }
            }
        }

        if (foundController == null) {
            r.success = false;
            r.error = "No machine controller between the two corners. Include the controller and try again";
            return r;
        }

        int rotation = 0;
        BlockState controllerState = serverLevel.getBlockState(controllerPos);
        if (controllerState.hasProperty(HorizontalDirectionalBlock.FACING)) {
            rotation = switch (controllerState.getValue(HorizontalDirectionalBlock.FACING)) {
                case EAST -> 90;
                case SOUTH -> 180;
                case WEST -> 270;
                default -> 0;
            };
        } else {
            int ctrlRelX = controllerPos.getX() - minX;
            int ctrlRelZ = controllerPos.getZ() - minZ;
            for (int cand : new int[]{0,90,180,270}) {
                int nz, ndz;
                if (cand == 0) { nz = ctrlRelZ; ndz = dz; }
                else if (cand == 90) { nz = dx - 1 - ctrlRelX; ndz = dx; }
                else if (cand == 180) { nz = dz - 1 - ctrlRelZ; ndz = dz; }
                else { nz = ctrlRelX; ndz = dx; }
                if (nz == ndz - 1) { rotation = cand; break; }
            }
        }
        Rotation stateRotation = switch (rotation) {
            case 90 -> Rotation.COUNTERCLOCKWISE_90;
            case 180 -> Rotation.CLOCKWISE_180;
            case 270 -> Rotation.CLOCKWISE_90;
            default -> Rotation.NONE;
        };

        // scan region
        for (int y = maxY; y >= minY; y--) {
            for (int z = maxZ; z >= minZ; z--) {
                for (int x = minX; x <= maxX; x++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!serverLevel.isLoaded(pos)) {
                        r.success = false;
                        r.error = "Chunk not loaded at " + pos;
                        return r;
                    }
                    var state = serverLevel.getBlockState(pos);
                    String key = "minecraft:air";
                    JsonObject def = null;
                    if (!state.isAir() && !state.is(Blocks.PODZOL)) {
                        def = keyDefinition(state, stateRotation);
                        key = def.toString();
                    }

                    int relX = x - minX;
                    int relY = y - minY; // bottom=0
                    int relZ = z - minZ;

                    if ("minecraft:air".equals(key)) {
                        grid[relY][relZ][relX] = ' ';
                    } else {
                        count++;
                        if (count > maxBlocks) {
                            r.success = false;
                            r.error = "Max blocks exceeded: " + count + " > " + maxBlocks;
                            return r;
                        }
                        if (pos.equals(controllerPos)) {
                            grid[relY][relZ][relX] = 'C';
                            continue;
                        }
                        Character chr = keyMap.get(key);
                        if (chr == null) {
                            // limit check: available characters minus reserved 'C'
                            if (keyMap.size() >= KEYS.length - 1) {
                                r.success = false;
                                r.error = "Too many unique block types (>" + (KEYS.length - 1) + ")";
                                return r;
                            }
                            chr = pickNextKey(usedChars);
                            keyMap.put(key, chr);
                            keyDefs.put(chr, def);
                            usedChars.add(chr);
                        }
                        grid[relY][relZ][relX] = chr;
                    }
                }
            }
        }

        // apply rotation to grid
        char[][][] rotatedGrid = grid;
        int finalDx = dx, finalDz = dz;
        if (rotation != 0) {
            if (rotation == 90) {
                finalDx = dz; finalDz = dx;
                char[][][] tmp = new char[dy][finalDz][finalDx];
                for (int y = 0; y < dy; y++) for (int z = 0; z < finalDz; z++) for (int x = 0; x < finalDx; x++) tmp[y][z][x] = ' ';
                for (int y = 0; y < dy; y++) {
                    for (int z = 0; z < dz; z++) {
                        for (int x = 0; x < dx; x++) {
                            char v = grid[y][z][x];
                            int nz = dx - 1 - x;
                            tmp[y][nz][z] = v;
                        }
                    }
                }
                rotatedGrid = tmp;
            } else if (rotation == 180) {
                char[][][] tmp = new char[dy][dz][dx];
                for (int y = 0; y < dy; y++) for (int z = 0; z < dz; z++) for (int x = 0; x < dx; x++) tmp[y][z][x] = ' ';
                for (int y = 0; y < dy; y++) {
                    for (int z = 0; z < dz; z++) {
                        for (int x = 0; x < dx; x++) {
                            char v = grid[y][z][x];
                            int nx = dx - 1 - x;
                            int nz = dz - 1 - z;
                            tmp[y][nz][nx] = v;
                        }
                    }
                }
                rotatedGrid = tmp;
            } else {
                finalDx = dz; finalDz = dx;
                char[][][] tmp = new char[dy][finalDz][finalDx];
                for (int y = 0; y < dy; y++) for (int z = 0; z < finalDz; z++) for (int x = 0; x < finalDx; x++) tmp[y][z][x] = ' ';
                for (int y = 0; y < dy; y++) {
                    for (int z = 0; z < dz; z++) {
                        for (int x = 0; x < dx; x++) {
                            char v = grid[y][z][x];
                            int nx = dz - 1 - z;
                            tmp[y][x][nx] = v;
                        }
                    }
                }
                rotatedGrid = tmp;
            }
        }

        // build JSON layout object from rotatedGrid
        String machineId = foundController.getPath();
        if (machineId.endsWith("_controller")) {
            machineId = machineId.substring(0, machineId.length() - "_controller".length());
        }
        JsonObject root = new JsonObject();
        root.addProperty("name", getString(machineId));
        root.addProperty("controllerIds", foundController.toString());
        JsonArray layersArray = new JsonArray();
        for (int y = dy - 1; y >= 0; y--) {
            JsonArray layerArr = new JsonArray();
            for (int z = 0; z < finalDz; z++) {
                layerArr.add(new String(rotatedGrid[y][z]));
            }
            layersArray.add(layerArr);
        }
        root.add("layout", layersArray);
        JsonObject keyJson = new JsonObject();
        for (var e : keyDefs.entrySet()) {
            keyJson.add(String.valueOf(e.getKey()), e.getValue());
        }
        root.add("key", keyJson);

        // create kubejs script
        String baseName = getNextBaseName(playerName);

        String jsonString = GSON.toJson(root);
        String js = buildKubeJs("mm:" + machineId + "_structure", root);

        try {
            Path outDir = Paths.get("config", "mm", "structures");
            Files.createDirectories(outDir);
            Path jsonPath = outDir.resolve(baseName + ".json");
            Path jsPath = outDir.resolve(baseName + ".js");

            Files.writeString(jsonPath, jsonString, StandardCharsets.UTF_8);
            Files.writeString(jsPath, js, StandardCharsets.UTF_8);

            r.success = true;
            r.baseName = baseName;
            r.jsonPath = jsonPath.toString();
            r.jsPath = jsPath.toString();
            r.nbtPath = null; // intentionally not creating NBT files anymore
            return r;
        } catch (IOException e) {
            r.success = false;
            r.error = "IO error: " + e.getMessage();
            return r;
        }
    }

    private static String getNextBaseName(String playerName) {
        try {
            Path outDir = Paths.get("config", "mm", "structures");
            if (!Files.exists(outDir)) return safeBase(playerName, 1);
            String prefix = "mm_capture_" + sanitize(playerName) + "_multiblock_";
            int max = 0;
            try (var s = Files.list(outDir)) {
                Iterator<Path> it = s.iterator();
                while (it.hasNext()) {
                    Path p = it.next();
                    String name = p.getFileName().toString();
                    if (name.startsWith(prefix)) {
                        String rest = name.substring(prefix.length());
                        int idx = rest.indexOf('.');
                        if (idx > 0) rest = rest.substring(0, idx);
                        try {
                            int v = Integer.parseInt(rest);
                            if (v > max) max = v;
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }
            return safeBase(playerName, max + 1);
        } catch (IOException e) {
            return safeBase(playerName, 1);
        }
    }

    private static String safeBase(String playerName, int n) {
        return "mm_capture_" + sanitize(playerName) + "_multiblock_" + n;
    }

    private static String sanitize(String s) {
        return s.toLowerCase().replaceAll("[^a-z0-9_-]", "_");
    }

    private static char pickNextKey(Set<Character> used) {
        for (char c : KEYS) {
            if (c == 'C') continue; // reserve C for controller
            if (!used.contains(c)) return c;
        }
        throw new IllegalStateException("No available key characters");
    }

    private static String buildKubeJs(String id, JsonObject root) {
        StringBuilder sb = new StringBuilder();
        sb.append("// priority: 1\n");
        sb.append("MMEvents.createStructures((event) => {\n");
        sb.append("  event\n");
        sb.append("    .create('").append(id).append("')\n");
        sb.append("    .controllerId('").append(root.get("controllerIds").getAsString()).append("')\n");
        sb.append("    .name('").append(root.get("name").getAsString()).append("')\n");
        sb.append("    .layout((a) => {\n");
        for (JsonElement layer : root.getAsJsonArray("layout")) {
            sb.append("      a.layer([\n");
            for (JsonElement row : layer.getAsJsonArray()) {
                sb.append("        '").append(row.getAsString()).append("',\n");
            }
            sb.append("      ])\n");
        }
        for (var entry : root.getAsJsonObject("key").entrySet()) {
            sb.append("      a.key('").append(entry.getKey()).append("', ").append(toJs(entry.getValue())).append(")\n");
        }
        sb.append("    });\n");
        sb.append("});\n");
        return sb.toString();
    }

    private static String toJs(JsonElement json) {
        if (json.isJsonObject()) {
            var parts = new StringJoiner(", ", "{ ", " }");
            json.getAsJsonObject().entrySet().forEach(e -> parts.add(e.getKey() + ": " + toJs(e.getValue())));
            return parts.toString();
        }
        if (json.isJsonArray()) {
            var parts = new StringJoiner(", ", "[", "]");
            json.getAsJsonArray().forEach(e -> parts.add(toJs(e)));
            return parts.toString();
        }
        return json.getAsJsonPrimitive().isString() ? "'" + json.getAsString() + "'" : json.toString();
    }

    private static JsonObject keyDefinition(BlockState state, Rotation rotation) {
        var def = new JsonObject();
        if (state.getBlock() instanceof IPortPart part) {
            PortModel port = part.getModel();
            boolean sided = PortUtils.sided(port.type());
            String suffix = port.input() ? "_input" : "_output";
            String id = port.id();
            if (sided && id.endsWith(suffix)) {
                id = id.substring(0, id.length() - suffix.length());
            }
            def.addProperty("port", Ref.id(id).toString());
            if (sided) {
                def.addProperty("input", port.input());
            }
            return def;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        def.addProperty("block", id.toString());
        if (!Ref.ID.equals(id.getNamespace())) {
            var props = orientationProperties(BlockStateRotation.rotate(state, rotation));
            if (!props.isEmpty()) {
                def.add("properties", props);
            }
        }
        return def;
    }

    private static JsonArray orientationProperties(BlockState state) {
        var props = new JsonArray();
        for (Property<?> prop : state.getProperties()) {
            if (prop instanceof DirectionProperty || prop.getValueClass() == Direction.Axis.class || SHAPE_PROPERTIES.contains(prop.getName())) {
                var json = new JsonObject();
                json.addProperty("property", prop.getName());
                json.addProperty("value", valueName(state, prop));
                props.add(json);
            }
        }
        return props;
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> prop) {
        return prop.getName(state.getValue(prop));
    }

    private static @NotNull String getString(String rawName) {
        String[] partsName = rawName.replace('_', ' ').split("\\s+");
        StringBuilder nameBuilder = new StringBuilder();
        for (String p : partsName) {
            if (p.isEmpty()) continue;
            String part = p.substring(0, 1).toUpperCase(Locale.ROOT) + (p.length() > 1 ? p.substring(1).toLowerCase(Locale.ROOT) : "");
            if (!nameBuilder.isEmpty()) nameBuilder.append(' ');
            nameBuilder.append(part);
        }
        return nameBuilder.toString();
    }

}
