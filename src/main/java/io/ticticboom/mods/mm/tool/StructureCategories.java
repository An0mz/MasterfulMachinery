package io.ticticboom.mods.mm.tool;

import io.ticticboom.mods.mm.util.LegacySavedData;
import io.ticticboom.mods.mm.Ref;
import net.minecraft.world.level.saveddata.SavedDataType;
import io.ticticboom.mods.mm.builder.structure.BuildableStructureRegistry;
import io.ticticboom.mods.mm.structure.StructureManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class StructureCategories extends SavedData {
    private static final SavedDataType<StructureCategories> TYPE = new SavedDataType<>(Ref.id("structure_categories"), StructureCategories::new,
            CompoundTag.CODEC.xmap(StructureCategories::load, StructureCategories::save));
    public static final String DEFAULT = "Uncategorized";
    private static final int MAX_CATEGORIES = 64;
    private static final int MAX_ASSIGNMENTS = 4096;

    public record Snapshot(List<String> categories, Map<String, String> assignments, long revision) {
        public String category(Identifier id, boolean builder) {
            return assignments.getOrDefault(key(id, builder), DEFAULT);
        }
    }

    private static volatile Snapshot client = new Snapshot(List.of(), Map.of(), 0);
    private final List<String> categories = new ArrayList<>();
    private final Map<String, String> assignments = new LinkedHashMap<>();

    public enum Action { CREATE, RENAME, DELETE, ASSIGN }

    public static String key(Identifier id, boolean builder) {
        return (builder ? "builder|" : "mm|") + id;
    }

    public static Snapshot clientSnapshot() { return client; }

    public static void receive(List<String> names, Map<String, String> assignments) {
        client = new Snapshot(List.copyOf(names), Map.copyOf(assignments), client.revision() + 1);
    }

    public static StructureCategories get(MinecraftServer server) {
        return LegacySavedData.getOrImport(server, TYPE, "mm_structure_categories", StructureCategories::load);
    }

    public Snapshot snapshot() {
        return new Snapshot(List.copyOf(categories), Map.copyOf(assignments), 0);
    }

    private static StructureCategories load(CompoundTag tag) {
        StructureCategories data = new StructureCategories();
        ListTag names = tag.getListOrEmpty("Categories");
        for (int i = 0; i < names.size() && data.categories.size() < MAX_CATEGORIES; i++) {
            String name = names.getStringOr(i, "");
            if (validName(name) && !data.containsName(name)) data.categories.add(name);
        }
        ListTag entries = tag.getListOrEmpty("Assignments");
        for (int i = 0; i < entries.size() && data.assignments.size() < MAX_ASSIGNMENTS; i++) {
            CompoundTag entry = entries.getCompoundOrEmpty(i);
            String key = entry.getStringOr("Structure", "");
            String category = entry.getStringOr("Category", "");
            if (validKey(key) && data.categories.contains(category)) data.assignments.put(key, category);
        }
        return data;
    }

    private CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag names = new ListTag();
        for (String name : categories) names.add(StringTag.valueOf(name));
        tag.put("Categories", names);
        ListTag entries = new ListTag();
        assignments.forEach((key, category) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("Structure", key);
            entry.putString("Category", category);
            entries.add(entry);
        });
        tag.put("Assignments", entries);
        return tag;
    }

    public boolean apply(Action action, String target, String value) {
        switch (action) {
            case CREATE -> {
                if (!validName(value) || containsName(value) || categories.size() >= MAX_CATEGORIES) return false;
                categories.add(value);
            }
            case RENAME -> {
                if (!categories.contains(target) || !validName(value) || containsName(value)) return false;
                categories.set(categories.indexOf(target), value);
                assignments.replaceAll((key, category) -> category.equals(target) ? value : category);
            }
            case DELETE -> {
                if (!categories.remove(target)) return false;
                assignments.values().removeIf(category -> category.equals(target));
            }
            case ASSIGN -> {
                if (!validKey(target) || !knownStructure(target) ||
                        (!value.equals(DEFAULT) && !categories.contains(value))) return false;
                if (value.equals(DEFAULT)) assignments.remove(target);
                else if (assignments.size() < MAX_ASSIGNMENTS || assignments.containsKey(target)) assignments.put(target, value);
                else return false;
            }
        }
        setDirty();
        return true;
    }

    private boolean containsName(String name) {
        return name.equalsIgnoreCase(DEFAULT) || categories.stream().anyMatch(other -> other.equalsIgnoreCase(name));
    }

    private static boolean validName(@Nullable String name) {
        if (name == null || name.isBlank() || name.length() > 32 || !name.equals(name.strip())) return false;
        return name.chars().noneMatch(c -> Character.isISOControl(c) || c == '\u00a7');
    }

    private static boolean validKey(String key) {
        int split = key.indexOf('|');
        if (split < 1 || split == key.length() - 1) return false;
        if (!key.startsWith("builder|") && !key.startsWith("mm|")) return false;
        return Identifier.tryParse(key.substring(split + 1)) != null;
    }

    private static boolean knownStructure(String key) {
        Identifier id = Identifier.tryParse(key.substring(key.indexOf('|') + 1));
        return key.startsWith("builder|") ? BuildableStructureRegistry.SERVER.get(id) != null
                : StructureManager.STRUCTURES.containsKey(id);
    }
}
