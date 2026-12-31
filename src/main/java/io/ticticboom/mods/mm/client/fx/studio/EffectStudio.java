package io.ticticboom.mods.mm.client.fx.studio;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.ticticboom.mods.mm.client.fx.FxDefinition;
import io.ticticboom.mods.mm.client.fx.FxManager;
import io.ticticboom.mods.mm.Ref;
import io.ticticboom.mods.mm.controller.machine.register.MachineControllerBlockEntity;
import io.ticticboom.mods.mm.setup.MMRegisters;
import io.ticticboom.mods.mm.structure.attachment.visuals.EffectVisual;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

@EventBusSubscriber(modid = Ref.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class EffectStudio {
    private static final int SEARCH_CHUNKS = 6;
    private static final String SHARE = "MMFX1:";
    private static final int SHARE_LIMIT = 1 << 20;

    @Nullable
    static Session session;

    private EffectStudio() {
    }

    record Snapshot(List<JsonObject> effects, Map<ResourceLocation, JsonObject> edited, Map<ResourceLocation, JsonObject> originals,
                    Map<ResourceLocation, double[]> sliders, Map<ResourceLocation, Colors> colors, int selected) {
    }

    record Colors(@Nullable String idle, @Nullable String working) {
    }

    static final class Session {
        final BlockPos controller;
        final ResourceLocation structure;
        final List<JsonObject> effects;
        int selected = -1;
        boolean idle;
        int layer = -1;
        int sliderMode;
        boolean collapsed;
        boolean open;
        boolean dirty = true;
        boolean unsaved;
        int previewFluid;
        @Nullable
        List<EffectVisual> base;
        @Nullable
        List<EffectVisual> combined;
        final Map<ResourceLocation, JsonObject> edited = new LinkedHashMap<>();
        final Map<ResourceLocation, JsonObject> originals = new HashMap<>();
        final Map<ResourceLocation, double[]> sliders = new HashMap<>();
        final Map<ResourceLocation, Colors> colors = new HashMap<>();
        final List<Snapshot> undo = new ArrayList<>();
        final List<Snapshot> redo = new ArrayList<>();

        Session(BlockPos controller, ResourceLocation structure, List<JsonObject> effects) {
            this.controller = controller;
            this.structure = structure;
            this.effects = effects;
        }
    }

    @Nullable
    public static List<EffectVisual> effects(MachineControllerBlockEntity be) {
        List<EffectVisual> base = be.effects();
        Session s = session;
        if (!active(be)) {
            return base;
        }
        if (s.dirty || s.base != base) {
            var list = new ArrayList<EffectVisual>();
            for (JsonObject json : s.effects) {
                try {
                    list.add(EffectVisual.parse(json));
                } catch (Exception ignored) {
                }
            }
            s.base = base;
            s.dirty = false;
            s.combined = list.isEmpty() ? null : List.copyOf(list);
        }
        return s.combined;
    }

    public static boolean active(MachineControllerBlockEntity be) {
        Session s = session;
        return s != null && s.controller.equals(be.getBlockPos()) && be.isFormed() && be.getStructure() != null
                && be.getFormedRotation() != null && s.structure.equals(be.getStructure().id());
    }

    public static boolean working(MachineControllerBlockEntity be, boolean actual) {
        return active(be) && session.open ? !session.idle : actual;
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        session = null;
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide() || !event.getItemStack().is(MMRegisters.EFFECT_WAND.get())) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        MachineControllerBlockEntity be = controllerAt(event.getLevel(), event.getPos());
        if (be != null) {
            open(be);
        } else {
            Minecraft.getInstance().player.displayClientMessage(Component.translatable("gui.mm.effect_studio.no_machine"), true);
        }
    }

    @Nullable
    private static MachineControllerBlockEntity controllerAt(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof MachineControllerBlockEntity be) {
            return be;
        }
        MachineControllerBlockEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        int chunkX = pos.getX() >> 4;
        int chunkZ = pos.getZ() >> 4;
        for (int x = chunkX - SEARCH_CHUNKS; x <= chunkX + SEARCH_CHUNKS; x++) {
            for (int z = chunkZ - SEARCH_CHUNKS; z <= chunkZ + SEARCH_CHUNKS; z++) {
                if (!level.hasChunk(x, z)) {
                    continue;
                }
                for (BlockEntity entity : level.getChunk(x, z).getBlockEntities().values()) {
                    if (!(entity instanceof MachineControllerBlockEntity controller) || !controller.isFormed() || controller.getStructure() == null
                            || controller.getFormedRotation() == null
                            || !controller.getStructure().layout().contains(controller.getBlockPos(), controller.getFormedRotation(), pos)) {
                        continue;
                    }
                    double distance = controller.getBlockPos().distSqr(pos);
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = controller;
                    }
                }
            }
        }
        return best;
    }

    private static void open(MachineControllerBlockEntity be) {
        var mc = Minecraft.getInstance();
        if (!mc.player.hasPermissions(2)) {
            mc.player.displayClientMessage(Component.translatable("gui.mm.effect_studio.no_permission"), true);
            return;
        }
        if (be.getStructure() == null || be.getFormedRotation() == null) {
            mc.player.displayClientMessage(Component.translatable("gui.mm.effect_studio.not_formed"), true);
            return;
        }
        ResourceLocation id = be.getStructure().id();
        boolean same = session != null && session.controller.equals(be.getBlockPos()) && session.structure.equals(id);
        if (!same && session != null && session.unsaved) {
            mc.setScreen(new ConfirmScreen(yes -> {
                if (yes && !be.isRemoved()) {
                    FxManager.reload(mc.getResourceManager());
                    session = new Session(be.getBlockPos(), id, bound(be));
                    mc.setScreen(new EffectStudioScreen(session));
                } else {
                    mc.setScreen(null);
                }
            }, Component.translatable("gui.mm.effect_studio.switch_title"), Component.translatable("gui.mm.effect_studio.switch_message")));
            return;
        }
        if (!same) {
            session = new Session(be.getBlockPos(), id, bound(be));
        }
        mc.setScreen(new EffectStudioScreen(session));
    }

    @Nullable
    static MachineControllerBlockEntity machine(Session s) {
        var level = Minecraft.getInstance().level;
        return level != null && level.getBlockEntity(s.controller) instanceof MachineControllerBlockEntity be && active(be) ? be : null;
    }

    static Map<String, JsonObject> library(String folder) {
        var result = new TreeMap<String, JsonObject>();
        var resources = Minecraft.getInstance().getResourceManager();
        for (var entry : resources.listResources(folder, path -> path.getPath().endsWith(".json")).entrySet()) {
            String path = entry.getKey().getPath();
            String name = path.substring(folder.length() + 1, path.length() - 5);
            try (Reader reader = entry.getValue().openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                FxDefinition.parse(ResourceLocation.fromNamespaceAndPath(entry.getKey().getNamespace(), name), json);
                json.getAsJsonArray("layers").forEach(JsonElement::getAsJsonObject);
                result.put(name, json);
            } catch (Exception e) {
                Ref.LOG.warn("Ignoring effect preset {}: {}", entry.getKey(), e.toString());
            }
        }
        return result;
    }

    private static List<JsonObject> bound(MachineControllerBlockEntity be) {
        var result = new ArrayList<JsonObject>();
        if (be.effects() != null) {
            for (EffectVisual visual : be.effects()) {
                JsonObject json = visual.toJson();
                json.remove("type");
                result.add(json);
            }
        }
        return result;
    }

    static Path presetDir() {
        return FMLPaths.CONFIGDIR.get().resolve("mm").resolve("effect_presets");
    }

    static Map<String, JsonObject> userPresets() {
        var result = new TreeMap<String, JsonObject>();
        Path dir = presetDir();
        if (!Files.isDirectory(dir)) {
            return result;
        }
        try (var files = Files.list(dir)) {
            for (Path file : files.toList()) {
                String fileName = file.getFileName().toString();
                if (!fileName.endsWith(".json")) {
                    continue;
                }
                String name = fileName.substring(0, fileName.length() - 5);
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                    FxDefinition.upgrade(json);
                    FxDefinition.parse(ResourceLocation.fromNamespaceAndPath(Ref.ID, "preset"), json);
                    json.getAsJsonArray("layers").forEach(JsonElement::getAsJsonObject);
                    result.put(name, json);
                } catch (Exception e) {
                    Ref.LOG.warn("Ignoring effect preset {}: {}", file, e.toString());
                }
            }
        } catch (Exception e) {
            Ref.LOG.warn("Could not list effect presets in {}: {}", dir, e.toString());
        }
        return result;
    }

    static boolean saveUserPreset(String name, JsonObject json) {
        try {
            Files.createDirectories(presetDir());
            Files.writeString(presetDir().resolve(name + ".json"), new GsonBuilder().setPrettyPrinting().create().toJson(json), StandardCharsets.UTF_8);
            return true;
        } catch (Exception e) {
            Ref.LOG.error("Effect Studio: could not save preset {}", name, e);
            return false;
        }
    }

    static boolean deleteUserPreset(String name) {
        try {
            return Files.deleteIfExists(presetDir().resolve(name + ".json"));
        } catch (Exception e) {
            Ref.LOG.error("Effect Studio: could not delete preset {}", name, e);
            return false;
        }
    }

    static boolean renameUserPreset(String from, String to) {
        try {
            Path target = presetDir().resolve(to + ".json");
            if (Files.exists(target)) {
                return false;
            }
            Files.move(presetDir().resolve(from + ".json"), target);
            return true;
        } catch (Exception e) {
            Ref.LOG.error("Effect Studio: could not rename preset {} to {}", from, to, e);
            return false;
        }
    }

    @Nullable
    static String share(JsonObject json) {
        try {
            var bytes = new ByteArrayOutputStream();
            try (var zip = new GZIPOutputStream(bytes)) {
                zip.write(json.toString().getBytes(StandardCharsets.UTF_8));
            }
            return SHARE + Base64.getEncoder().encodeToString(bytes.toByteArray());
        } catch (Exception e) {
            Ref.LOG.error("Effect Studio: could not copy an effect", e);
            return null;
        }
    }

    @Nullable
    static JsonObject unshare(String text) {
        String value = text.replaceAll("[\\s`]+", text.contains(SHARE) ? "" : " ").trim();
        try {
            if (value.startsWith(SHARE)) {
                try (var zip = new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(value.substring(SHARE.length()))))) {
                    byte[] bytes = zip.readNBytes(SHARE_LIMIT + 1);
                    if (bytes.length > SHARE_LIMIT) {
                        return null;
                    }
                    value = new String(bytes, StandardCharsets.UTF_8);
                }
            }
            JsonObject json = JsonParser.parseString(value).getAsJsonObject();
            if (json.getAsJsonArray("layers").isEmpty()) {
                return null;
            }
            json.getAsJsonArray("layers").forEach(JsonElement::getAsJsonObject);
            FxDefinition.upgrade(json);
            FxDefinition.parse(ResourceLocation.fromNamespaceAndPath(Ref.ID, "shared"), json);
            return json;
        } catch (Exception e) {
            return null;
        }
    }

    static String presetName(String text) {
        String name = text.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_\\-]+", "_").replaceAll("^_+|_+$", "");
        name = name.length() > 48 ? name.substring(0, 48) : name;
        return name.matches("con|prn|aux|nul|com[0-9]|lpt[0-9]") ? name + "_" : name;
    }

    static boolean save(Session s) {
        var json = new JsonObject();
        json.addProperty("structure", s.structure.toString());
        json.addProperty("replace", true);
        var list = new JsonArray();
        s.effects.forEach(list::add);
        json.add("effects", list);
        var gson = new GsonBuilder().setPrettyPrinting().create();
        Path path = FMLPaths.GAMEDIR.get().resolve("kubejs").resolve("data").resolve(s.structure.getNamespace())
                .resolve("mm").resolve("structure_effects").resolve(s.structure.getPath() + ".json");
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, gson.toJson(json), StandardCharsets.UTF_8);
            for (var entry : s.edited.entrySet()) {
                Path fx = FMLPaths.GAMEDIR.get().resolve("kubejs").resolve("assets").resolve(entry.getKey().getNamespace())
                        .resolve("mm_fx").resolve(entry.getKey().getPath() + ".json");
                Files.createDirectories(fx.getParent());
                Files.writeString(fx, gson.toJson(entry.getValue()), StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            Ref.LOG.error("Effect Studio: could not write {}", path, e);
            return false;
        }
        s.unsaved = false;
        Minecraft.getInstance().player.connection.sendCommand("reload");
        return true;
    }
}
