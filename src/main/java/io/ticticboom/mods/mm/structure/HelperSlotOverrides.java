package io.ticticboom.mods.mm.structure;

import io.ticticboom.mods.mm.util.LegacySavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import io.ticticboom.mods.mm.Ref;
import io.ticticboom.mods.mm.structure.layout.StructureKeyChar;
import io.ticticboom.mods.mm.structure.layout.StructureLayout;
import io.ticticboom.mods.mm.structure.layout.StructureLayoutPiece;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

@EventBusSubscriber(modid = Ref.ID)
public final class HelperSlotOverrides extends SavedData {
    private static final SavedDataType<HelperSlotOverrides> TYPE = new SavedDataType<>(Ref.id("helper_slots"), HelperSlotOverrides::new,
            CompoundTag.CODEC.xmap(HelperSlotOverrides::load, HelperSlotOverrides::save));
    public static final int MAX_LIMIT = 64;
    public static final int MAX_RULES = 4096;

    public record Rule(Set<Character> keys, int maxHelpers) {
        public Rule {
            keys = Set.copyOf(keys);
        }
    }

    public enum Action { TOGGLE_KEY, SET_MAX, RESET }

    private static volatile Map<Identifier, Rule> server;
    private static volatile Map<Identifier, Rule> client = Map.of();

    private final Map<Identifier, Rule> rules = new LinkedHashMap<>();

    @Nullable
    public static Rule rule(Identifier structureId, boolean clientSide) {
        if (clientSide) {
            return client.get(structureId);
        }
        Map<Identifier, Rule> current = server;
        if (current == null) {
            MinecraftServer running = ServerLifecycleHooks.getCurrentServer();
            if (running == null) {
                return null;
            }
            current = get(running).snapshot();
        }
        return current.get(structureId);
    }

    public static Map<Identifier, Rule> clientSnapshot() {
        return client;
    }

    public static void receive(Map<Identifier, Rule> rules) {
        client = Map.copyOf(rules);
    }

    public static HelperSlotOverrides get(MinecraftServer running) {
        HelperSlotOverrides data = LegacySavedData.getOrImport(running, TYPE, "mm_helper_slots", HelperSlotOverrides::load);
        server = data.snapshot();
        return data;
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        server = null;
        client = Map.of();
    }

    public Map<Identifier, Rule> snapshot() {
        return Map.copyOf(rules);
    }

    public static Rule fromStructure(StructureModel model) {
        Set<Character> keys = new TreeSet<>();
        StructureLayout layout = model.layout();
        for (var entry : layout.getPieces().entrySet()) {
            if (entry.getValue().allowsHelper() && !StructureLayout.isPortPiece(entry.getValue().piece())) {
                keys.add(entry.getKey().character());
            }
        }
        return new Rule(keys, layout.getMaxHelpers());
    }

    public static Rule effective(StructureModel model, boolean clientSide) {
        Rule admin = rule(model.id(), clientSide);
        return admin != null ? admin : fromStructure(model);
    }

    public boolean apply(Action action, Identifier structureId, char key, int value) {
        StructureModel model = StructureManager.STRUCTURES.get(structureId);
        if (model == null) {
            return false;
        }
        Rule current = rules.containsKey(structureId) ? rules.get(structureId) : fromStructure(model);
        switch (action) {
            case TOGGLE_KEY -> {
                StructureLayoutPiece piece = model.layout().getPieces().get(new StructureKeyChar(key));
                if (piece == null || StructureLayout.isPortPiece(piece.piece())) {
                    return false;
                }
                Set<Character> keys = new TreeSet<>(current.keys());
                if (!keys.remove(key)) {
                    keys.add(key);
                }
                if (!put(structureId, new Rule(keys, current.maxHelpers()))) {
                    return false;
                }
            }
            case SET_MAX -> {
                if (value < -1 || value > MAX_LIMIT || !put(structureId, new Rule(current.keys(), value))) {
                    return false;
                }
            }
            case RESET -> {
                if (rules.remove(structureId) == null) {
                    return false;
                }
            }
        }
        server = snapshot();
        setDirty();
        return true;
    }

    private boolean put(Identifier structureId, Rule rule) {
        if (!rules.containsKey(structureId) && rules.size() >= MAX_RULES) {
            return false;
        }
        rules.put(structureId, rule);
        return true;
    }

    private static HelperSlotOverrides load(CompoundTag tag) {
        HelperSlotOverrides data = new HelperSlotOverrides();
        ListTag entries = tag.getListOrEmpty("Rules");
        for (int i = 0; i < entries.size() && data.rules.size() < MAX_RULES; i++) {
            CompoundTag entry = entries.getCompoundOrEmpty(i);
            Identifier id = Identifier.tryParse(entry.getStringOr("Structure", ""));
            if (id == null) {
                continue;
            }
            Set<Character> keys = new LinkedHashSet<>();
            for (char c : entry.getStringOr("Keys", "").toCharArray()) {
                keys.add(c);
            }
            int max = entry.contains("Max") ? entry.getIntOr("Max", 0) : -1;
            data.rules.put(id, new Rule(keys, Math.max(-1, Math.min(MAX_LIMIT, max))));
        }
        return data;
    }

    private CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag entries = new ListTag();
        rules.forEach((id, rule) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("Structure", id.toString());
            entry.putString("Keys", keysString(rule.keys()));
            entry.putInt("Max", rule.maxHelpers());
            entries.add(entry);
        });
        tag.put("Rules", entries);
        return tag;
    }

    public static String keysString(Set<Character> keys) {
        StringBuilder text = new StringBuilder();
        new TreeSet<>(keys).forEach(text::append);
        return text.toString();
    }
}
