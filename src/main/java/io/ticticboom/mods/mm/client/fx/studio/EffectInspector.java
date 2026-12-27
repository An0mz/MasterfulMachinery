package io.ticticboom.mods.mm.client.fx.studio;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.NativeImage;
import io.ticticboom.mods.mm.client.FluidSprites;
import io.ticticboom.mods.mm.client.fx.FxManager;
import net.minecraft.ChatFormatting;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

final class EffectInspector {
    private static final int CELL = 44;
    private static final int[] SWATCHES = {0xC01818, 0xFF8A1A, 0xFFD040, 0x3AFF7A, 0x40E0FF, 0x3060FF, 0x8020FF, 0xFFFFFF};
    private static final int LINE = 15;

    record Row(int height, IntConsumer build) {
    }

    record Choice(String title, String tip, @Nullable JsonObject fx) {
    }

    private final EffectStudioScreen screen;
    private final EffectStudio.Session session;
    private final Font font;
    private List<Identifier> textures;
    @Nullable
    private List<Identifier> allTextures;
    @Nullable
    private List<Identifier> pickerCache;
    private final EditBox pickerSearch;
    @Nullable
    private List<Identifier> fluidTextures;
    private int pickerMode;
    private boolean reloadingTextures;
    @Nullable
    private String folderError;
    private final Map<Identifier, int[]> textureInfo = new HashMap<>();
    private final Map<String, List<Button>> resets = new HashMap<>();
    private final List<Object[]> labels = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private Identifier id;
    private int width;
    private int height;
    private int px;
    private int w;
    private int listTop;
    private int listFit = 1;
    private int listScroll;
    private int rowsTop;
    private int rowsBottom;
    private int scroll;
    private int scrollMax;
    private int shownLayer = Integer.MIN_VALUE;
    @Nullable
    private Identifier shownId;
    private boolean showMore;
    private boolean expert;
    private String search = "";
    private boolean keepSearch;
    private boolean pickerOpen;
    private int pickerScroll;
    private boolean chooserOpen;
    private String chooserTitle = "";
    private List<Choice> choices = List.of();
    private Consumer<Integer> chooserAction = i -> {
    };
    private int chooserScroll;
    private final EditBox chooserName;
    private boolean chooserNamed;
    @Nullable
    private String error;

    EffectInspector(EffectStudioScreen screen, EffectStudio.Session session) {
        this.screen = screen;
        this.session = session;
        this.font = Minecraft.getInstance().font;
        this.textures = listTextures("textures/fx");
        this.pickerSearch = new EditBox(font, 0, 0, 100, 14, Component.empty());
        this.pickerSearch.setMaxLength(60);
        this.pickerSearch.setResponder(value -> {
            pickerCache = null;
            pickerScroll = 0;
        });
        this.chooserName = new EditBox(font, 0, 0, 100, 14, Component.empty());
        this.chooserName.setMaxLength(48);
    }

    private void closeChooser() {
        chooserOpen = false;
        chooserName.setFocused(false);
    }

    private void closePicker() {
        pickerOpen = false;
        pickerSearch.setFocused(false);
    }

    boolean modal() {
        return pickerOpen || chooserOpen;
    }

    @Nullable
    String error() {
        return error;
    }

    @Nullable
    String warning() {
        return id == null || session.layer < 0 || session.layer >= layers().size() ? null : textureWarning(target());
    }

    void clear(int width, int height) {
        this.width = width;
        this.height = height;
        id = null;
        labels.clear();
        rows.clear();
        resets.clear();
    }

    private JsonObject json() {
        JsonObject json = session.edited.getOrDefault(id, FxManager.source(id));
        if (json == null) {
            json = new JsonObject();
        }
        if (!json.has("layers")) {
            json.add("layers", new JsonArray());
        }
        return json;
    }

    private JsonArray layers() {
        return json().getAsJsonArray("layers");
    }

    private JsonObject target() {
        return session.layer < 0 || session.layer >= layers().size() || !layers().get(session.layer).isJsonObject()
                ? json() : layers().get(session.layer).getAsJsonObject();
    }

    private void start() {
        screen.remember();
        JsonObject current = json();
        session.edited.computeIfAbsent(id, x -> current.deepCopy());
    }

    private void apply() {
        apply(session.layer >= 0);
    }

    private void apply(boolean pieces) {
        JsonObject original = session.originals.get(id);
        if (pieces || original == null) {
            session.originals.remove(id);
            session.sliders.remove(id);
            session.colors.remove(id);
        } else {
            for (String key : original.keySet().toArray(new String[0])) {
                if (!key.equals("layers")) {
                    original.remove(key);
                }
            }
            json().entrySet().forEach(e -> {
                if (!e.getKey().equals("layers")) {
                    original.add(e.getKey(), e.getValue().deepCopy());
                }
            });
        }
        try {
            FxManager.preview(id, json());
            error = null;
        } catch (Exception e) {
            error = e.getMessage() == null ? e.toString() : e.getMessage();
        }
    }

    private void edit(Runnable change) {
        start();
        change.run();
        apply();
        screen.refresh();
    }

    private void editPieces(Runnable change) {
        screen.cancelNewSpot();
        start();
        change.run();
        apply(true);
        screen.refresh();
    }

    void build(Identifier id, int px, int w, int top) {
        this.id = id;
        this.px = px;
        this.w = w;
        labels.clear();
        rows.clear();
        resets.clear();
        session.layer = Math.max(-1, Math.min(session.layer, layers().size() - 1));
        if (session.layer != shownLayer || !id.equals(shownId)) {
            shownLayer = session.layer;
            shownId = id;
            scroll = 0;
            showMore = false;
            if (!keepSearch) {
                search = "";
            }
            error = null;
            if (session.layer >= 0 && session.layer < listScroll) {
                listScroll = session.layer;
            } else if (session.layer >= listScroll + listFit) {
                listScroll = session.layer - listFit + 1;
            }
        }
        keepSearch = false;
        buildList(top);
        buildSearch();
        collectRows();
        layoutRows();
    }

    private void buildList(int top) {
        lineButton(top, w, Component.translatable("gui.mm.effect_studio.whole"), session.layer < 0, "whole.tip", () -> select(-1));
        listTop = top + LINE;
        listFit = Math.max(1, Math.min(layers().size(), (height - listTop - LINE) * 2 / 5 / LINE));
        listScroll = Math.max(0, Math.min(listScroll, layers().size() - listFit));
        int live = 0;
        for (int i = 0; i < layers().size(); i++) {
            boolean off = layerOff(i);
            int slot = i - listScroll;
            if (slot >= 0 && slot < listFit) {
                int index = i;
                int y = listTop + slot * LINE;
                if (!off) {
                    screen.dot(px + w - 24, y, live, px, w - 16);
                }
                Button line = lineButton(y, w - 16, Component.literal(font.plainSubstrByWidth(layerName(i), w - 34)).withStyle(off ? ChatFormatting.DARK_GRAY : ChatFormatting.WHITE),
                        i == session.layer, "piece.tip", () -> select(index));
                if (i == session.layer) {
                    pieceButton = line;
                }
                screen.put(Button.builder(Component.literal(off ? "\u25CB" : "\u25CF").withStyle(off ? ChatFormatting.GRAY : ChatFormatting.GREEN),
                                b -> editPieces(() -> setOff(index, !layerOff(index))))
                        .tooltip(Tooltip.create(Component.translatable("gui.mm.effect_studio.layer_on_tip"))).bounds(px + w - 14, y, 14, 14).build());
            }
            if (!off) {
                live++;
            }
        }
        int y = listTop + (layers().isEmpty() ? 0 : listFit * LINE);
        screen.put(Button.builder(Component.translatable("gui.mm.effect_studio.add_piece"), b -> screen.choosePiece())
                .tooltip(Tooltip.create(Component.translatable("gui.mm.effect_studio.add_piece.tip"))).bounds(px, y, w, 14).build());
        rowsTop = y + LINE + 5;
        rowsBottom = height - 6;
    }

    private Button lineButton(int y, int width, Component text, boolean on, String tip, Runnable action) {
        Button button = screen.put(Button.builder(text, b -> action.run())
                .tooltip(Tooltip.create(Component.translatable("gui.mm.effect_studio." + tip))).bounds(px, y, width, 14).build());
        if (on) {
            labels.add(new Object[]{px, y, width, 14, null, 0xFF60D0FF});
        }
        return button;
    }

    private void buildSearch() {
        EditBox box = new EditBox(font, px, rowsTop, w, 14, Component.empty());
        box.setMaxLength(40);
        box.setValue(search);
        box.setHint(Component.translatable("gui.mm.effect_studio.search_settings").withStyle(ChatFormatting.DARK_GRAY));
        box.setResponder(value -> {
            search = value;
            scroll = 0;
            screen.refocusSearch();
        });
        screen.put(box);
        searchBox = box;
        rowsTop += 18;
    }

    @Nullable
    EditBox searchBox;
    @Nullable
    private Button pieceButton;

    private void select(int index) {
        session.layer = index;
        screen.refresh();
    }

    private List<FxSchema.Field> fields() {
        return session.layer < 0 ? FxSchema.EFFECT : FxSchema.LAYERS.getOrDefault(type(target()), List.of());
    }

    private boolean found(FxSchema.Field f, String layer) {
        String needle = search.trim().toLowerCase(Locale.ROOT);
        String text = (fieldName(f, layer) + " " + fieldTip(f, layer) + " " + f.key().replace('_', ' ')).toLowerCase(Locale.ROOT);
        for (String word : needle.split(" ")) {
            if (!text.contains(word)) {
                return false;
            }
        }
        return true;
    }

    private void collectRows() {
        if (expert) {
            String[] keys = FxSchema.rawKeys(fields());
            for (int k = 0; k < keys.length; k += 2) {
                String key = keys[k];
                String hint = keys[k + 1];
                if (search.isBlank() || key.contains(search.trim().toLowerCase(Locale.ROOT))) {
                    rows.add(new Row(26, y -> rawRow(key, hint, y)));
                }
            }
            if (session.layer >= 0) {
                rows.add(new Row(18, this::actionRow));
            }
            expertRow();
            return;
        }
        if (!search.isBlank()) {
            for (FxSchema.Field f : fields()) {
                if (found(f, layerKey())) {
                    fieldRow(f);
                }
            }
            for (int i = 0; i < layers().size(); i++) {
                if (i == session.layer || !layers().get(i).isJsonObject()) {
                    continue;
                }
                int index = i;
                String other = type(layers().get(i).getAsJsonObject());
                for (FxSchema.Field f : FxSchema.LAYERS.getOrDefault(other, List.of())) {
                    if (!f.key().equals("off") && !f.key().equals("name") && found(f, other)) {
                        rows.add(new Row(17, y -> screen.put(Button.builder(Component.literal(font.plainSubstrByWidth(layerName(index) + ": " + fieldName(f, other), w - 8)), b -> {
                            keepSearch = true;
                            select(index);
                        }).tooltip(Tooltip.create(Component.translatable("gui.mm.effect_studio.search_jump"))).bounds(px, y, w, 14).build())));
                    }
                }
            }
            if (rows.isEmpty()) {
                rows.add(new Row(12, y -> label(y, I18n.get("gui.mm.effect_studio.search_none"), 0xFFA0A0A0)));
            }
            return;
        }
        if (session.layer < 0) {
            screen.wholeRows(rows, px, w);
        }
        int hidden = 0;
        for (FxSchema.Field f : fields()) {
            if (f.kind() == FxSchema.Kind.ANCHOR || f.key().equals("off")) {
                continue;
            }
            if (f.more()) {
                hidden++;
            } else {
                fieldRow(f);
            }
        }
        if (session.layer >= 0) {
            String layerType = type(target());
            if (layerType.equals("seep")) {
                screen.seepRows(rows, px, w);
            }
            int before = rows.size();
            for (FxSchema.Field f : fields()) {
                if (f.kind() == FxSchema.Kind.ANCHOR) {
                    fieldRow(f);
                }
            }
            screen.spotRows(rows, px, w, target());
            if (rows.size() > before) {
                rows.add(before, headingRow("gui.mm.effect_studio.where"));
            }
        } else {
            rows.add(headingRow("gui.mm.effect_studio.where"));
            screen.spotRows(rows, px, w, null);
        }
        if (hidden > 0) {
            int count = hidden;
            rows.add(new Row(18, y -> screen.put(Button.builder(Component.translatable(showMore ? "gui.mm.effect_studio.fewer" : "gui.mm.effect_studio.more", count), b -> {
                showMore = !showMore;
                screen.refresh();
            }).bounds(px, y, w, 14).build())));
            if (showMore) {
                for (FxSchema.Field f : fields()) {
                    if (f.more() && f.kind() != FxSchema.Kind.ANCHOR) {
                        fieldRow(f);
                    }
                }
            }
        }
        if (session.layer >= 0) {
            rows.add(new Row(18, this::actionRow));
        }
        expertRow();
    }

    private Row headingRow(String key) {
        return new Row(14, y -> label(y + 3, I18n.get(key), 0xFFFFE080));
    }

    private void expertRow() {
        rows.add(new Row(18, y -> screen.put(Button.builder(Component.translatable(expert ? "gui.mm.effect_studio.expert_on" : "gui.mm.effect_studio.expert_off"), b -> {
            expert = !expert;
            scroll = 0;
            screen.refresh();
        }).tooltip(Tooltip.create(Component.translatable("gui.mm.effect_studio.expert_tip"))).bounds(px, y, w, 14).build())));
    }

    private void actionRow(int y) {
        int cell = (w - 6) / 4;
        String[] keys = {"move_up", "move_down", "copy_tip", "delete_layer_tip"};
        String[] names = {"\u25B2", "\u25BC", I18n.get("gui.mm.effect_studio.copy"), I18n.get("gui.mm.effect_studio.remove")};
        for (int i = 0; i < 4; i++) {
            int action = i;
            Button button = screen.put(Button.builder(Component.literal(names[i]), b -> act(action))
                    .tooltip(Tooltip.create(Component.translatable("gui.mm.effect_studio." + keys[i]))).bounds(px + i * (cell + 2), y, cell, 14).build());
            button.active = action != 0 && action != 1 || session.layer + (action == 0 ? -1 : 1) >= 0 && session.layer + (action == 0 ? -1 : 1) < layers().size();
        }
    }

    private void act(int action) {
        int at = session.layer;
        editPieces(() -> {
            JsonArray layers = layers();
            if (action < 2) {
                int to = at + (action == 0 ? -1 : 1);
                JsonElement layer = layers.get(at);
                layers.set(at, layers.get(to));
                layers.set(to, layer);
                session.layer = to;
            } else if (action == 2) {
                layers.add(layers.get(at).deepCopy());
                session.layer = layers.size() - 1;
            } else {
                layers.remove(at);
                session.layer = -1;
                screen.dropUnused();
            }
        });
    }

    private void layoutRows() {
        int room = rowsBottom - rowsTop;
        int used = 0;
        scrollMax = rows.size();
        while (scrollMax > 0 && used + rows.get(scrollMax - 1).height() <= room) {
            used += rows.get(--scrollMax).height();
        }
        scrollMax = Math.min(scrollMax, Math.max(0, rows.size() - 1));
        scroll = Math.max(0, Math.min(scroll, scrollMax));
        int y = rowsTop;
        for (int i = scroll; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (i > scroll && y + row.height() > rowsBottom) {
                break;
            }
            row.build().accept(y);
            y += row.height();
        }
    }

    private void label(int y, String text, int color) {
        labels.add(new Object[]{px, y, 0, 0, font.plainSubstrByWidth(text, w), color});
    }

    private boolean linked(FxSchema.Field f) {
        JsonElement value = target().get(f.key());
        return value == null || !value.isJsonObject();
    }

    private int state(FxSchema.Field f) {
        return linked(f) ? 0 : session.idle ? 1 : 2;
    }

    private void fieldRow(FxSchema.Field f) {
        boolean inline = f.kind() == FxSchema.Kind.TOGGLE;
        rows.add(new Row(inline ? 17 : 27, y -> {
            boolean split = f.kind() == FxSchema.Kind.PAIR || f.kind() == FxSchema.Kind.COLOR;
            int right = px + w;
            if (f.kind() != FxSchema.Kind.TEXTURE) {
                Button reset = Button.builder(Component.literal("\u21BA"), b -> edit(() -> target().remove(f.key())))
                        .tooltip(Tooltip.create(Component.translatable("gui.mm.effect_studio.reset"))).bounds(right - 12, y, 12, inline ? 14 : 11).build();
                reset.active = target().has(f.key());
                resets.computeIfAbsent(f.key(), k -> new ArrayList<>()).add(reset);
                screen.put(reset);
                right -= 14;
            }
            if (split) {
                boolean linked = linked(f);
                String word = linked ? "same" : session.idle ? "idle" : "working";
                Component text = Component.translatable("gui.mm.effect_studio.link." + word);
                int bw = font.width(text) + 8;
                screen.put(Button.builder(text.copy().withStyle(linked ? ChatFormatting.GRAY : ChatFormatting.AQUA), b -> edit(() -> toggleLink(f)))
                        .tooltip(Tooltip.create(Component.translatable(linked ? "gui.mm.effect_studio.link.same.tip" : "gui.mm.effect_studio.link.split.tip")))
                        .bounds(right - bw, y, bw, 11).build());
                right -= bw + 2;
            }
            int cy = inline ? y : y + 12;
            labels.add(new Object[]{px, y + (inline ? 3 : 2), 0, 0, font.plainSubstrByWidth(fieldName(f), (inline ? right - 34 : right) - px - 2), 0xFFE0E0E0});
            switch (f.kind()) {
                case TOGGLE -> addToggle(f, right - 32, y);
                case NUMBER -> addNumber(f, cy);
                case PAIR -> addPair(f, cy);
                case COLOR -> addColor(f, cy);
                case TEXTURE -> addTexture(cy);
                case CHOICE -> addChoice(f, cy, f.options(), w);
                case ANCHOR -> addAnchor(f, cy);
                case TEXT -> addText(f, cy);
            }
        }));
    }

    private void toggleLink(FxSchema.Field f) {
        JsonObject target = target();
        if (!linked(f)) {
            JsonObject pair = target.getAsJsonObject(f.key());
            JsonElement keep = pair.get(session.idle ? "idle" : "working");
            if (keep == null) {
                keep = pair.get(session.idle ? "working" : "idle");
            }
            if (keep == null) {
                target.remove(f.key());
            } else {
                target.add(f.key(), keep.deepCopy());
            }
            return;
        }
        var pair = new JsonObject();
        if (f.kind() == FxSchema.Kind.PAIR) {
            double[] now = idleWorking(f);
            pair.add("idle", number(now[0]));
            pair.add("working", number(now[1]));
        } else {
            pair.add("idle", colorJson(f, false, false, 0));
            pair.add("working", colorJson(f, true, false, 0));
        }
        target.add(f.key(), pair);
    }

    private <T extends AbstractWidget> T tipped(T widget, FxSchema.Field f) {
        String tip = fieldTip(f);
        if (!tip.isEmpty()) {
            widget.setTooltip(Tooltip.create(Component.literal(tip)));
        }
        return widget;
    }

    private void touched(String key) {
        for (Button b : resets.getOrDefault(key, List.of())) {
            b.active = true;
        }
    }

    private Component toggleText(boolean on) {
        return Component.translatable(on ? "gui.mm.effect_studio.toggle_on" : "gui.mm.effect_studio.toggle_off")
                .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY);
    }

    private void addToggle(FxSchema.Field f, int x, int y) {
        screen.put(tipped(Button.builder(toggleText(toggleValue(f)), b -> edit(() -> {
            boolean value = f.invert() == toggleValue(f);
            if (f.invert() && !value) {
                target().remove(f.key());
            } else {
                target().addProperty(f.key(), value);
            }
        })).bounds(x, y, 32, 14).build(), f));
    }

    private void addNumber(FxSchema.Field f, int y) {
        double[] parts = numberParts(f);
        double current = parts[Math.min(Math.max(0, f.part()), parts.length - 1)];
        screen.put(tipped(new NumberSlider(px, y, w, 14, f, current, this::start, value -> {
            double[] now = numberParts(f);
            now[Math.max(0, f.part())] = value;
            writeNumberParts(f, now);
            touched(f.key());
            apply();
        }), f));
    }

    private void addPair(FxSchema.Field f, int y) {
        int which = session.idle ? 0 : 1;
        screen.put(tipped(new NumberSlider(px, y, w, 14, f, idleWorking(f)[which], this::start, value -> {
            if (linked(f)) {
                target().add(f.key(), number(value));
            } else {
                target().getAsJsonObject(f.key()).add(which == 0 ? "idle" : "working", number(value));
            }
            touched(f.key());
            apply();
        }), f));
    }

    private void addColor(FxSchema.Field f, int y) {
        int count = Math.max(0, Math.min(SWATCHES.length, (w - 18 - 52) / 13));
        labels.add(new Object[]{px, y, 14, 14, f, 0});
        int x = px + 18;
        for (int i = 0; i < count; i++) {
            int rgb = SWATCHES[i];
            screen.put(new Swatch(x, y + 1, rgb, () -> edit(() -> writeColor(f, rgb))));
            x += 13;
        }
        var box = new EditBox(font, x + 1, y, 50, 14, Component.literal(f.key()));
        box.setMaxLength(7);
        box.setFilter(text -> text.matches("#?[0-9a-fA-F]{0,6}"));
        box.setValue(String.format(Locale.ROOT, "#%06x", colorValue(f, !session.idle)));
        var step = new EffectStudio.Snapshot[1];
        box.setResponder(text -> {
            int rgb = hex(text);
            if (rgb >= 0) {
                live(step, f.key(), () -> writeColor(f, rgb));
            }
        });
        screen.put(tipped(box, f));
    }

    private void live(EffectStudio.Snapshot[] step, String key, Runnable change) {
        if (step[0] == null || !session.unsaved || session.undo.isEmpty() || session.undo.get(session.undo.size() - 1) != step[0]) {
            start();
            step[0] = session.undo.get(session.undo.size() - 1);
        }
        JsonElement old = target().has(key) ? target().get(key).deepCopy() : null;
        change.run();
        touched(key);
        apply();
        if (error != null) {
            String message = error;
            if (old == null) {
                target().remove(key);
            } else {
                target().add(key, old);
            }
            apply();
            error = message;
        }
    }

    private void addTexture(int y) {
        String current = target().has("texture") && target().get("texture").isJsonPrimitive() ? target().get("texture").getAsString() : "";
        Component text = current.isEmpty() ? Component.translatable("gui.mm.effect_studio.texture_none") : Component.literal(font.plainSubstrByWidth(textureName(current), w - 26));
        labels.add(new Object[]{px, y, 14, 14, Identifier.tryParse(current), 0});
        screen.put(Button.builder(text, b -> openPicker()).tooltip(Tooltip.create(Component.translatable("gui.mm.effect_studio.texture_pick"))).bounds(px + 18, y, w - 18, 14).build());
    }

    private void addAnchor(FxSchema.Field f, int y) {
        if (!anchorKinds(f).contains("point") || session.selected < 0) {
            addChoice(f, y, anchorOptions(f), w);
            return;
        }
        addChoice(f, y, anchorOptions(f), w - 58);
        screen.put(Button.builder(Component.translatable("gui.mm.effect_studio.new_spot"), b -> {
            start();
            String name = freeSpotName(type(target()) + "_spot");
            JsonObject layer = target();
            JsonElement previous = layer.has(f.key()) ? layer.get(f.key()).deepCopy() : null;
            layer.addProperty(f.key(), name);
            apply();
            screen.startNewSpot(name, session.layer, f.key(), previous);
            screen.refresh();
        }).tooltip(Tooltip.create(Component.translatable("gui.mm.effect_studio.new_spot.tip"))).bounds(px + w - 56, y, 56, 14).build());
    }

    private void addChoice(FxSchema.Field f, int y, List<String> options, int bw) {
        String current = choiceValue(f);
        screen.put(tipped(Button.builder(optionText(f, current), b -> edit(() ->
                target().addProperty(f.key(), options.get((options.indexOf(current) + 1) % options.size())))).bounds(px, y, bw, 14).build(), f));
    }

    private void addText(FxSchema.Field f, int y) {
        var box = new EditBox(font, px, y, w, 14, Component.literal(f.key()));
        box.setMaxLength(512);
        box.setValue(target().has(f.key()) ? text(target().get(f.key())) : "");
        if (!f.def().isEmpty()) {
            box.setHint(Component.literal(f.def()).withStyle(ChatFormatting.DARK_GRAY));
        }
        var step = new EffectStudio.Snapshot[1];
        box.setResponder(value -> live(step, f.key(), () -> {
            if (f.key().equals("palette")) {
                var colours = new JsonArray();
                for (String part : value.split(",")) {
                    if (!part.isBlank()) {
                        colours.add(part.trim());
                    }
                }
                if (colours.isEmpty()) {
                    target().remove("palette");
                } else {
                    target().add("palette", colours);
                }
            } else {
                write(f.key(), value);
            }
        }));
        screen.put(tipped(box, f));
    }

    private void write(String key, String value) {
        if (key.equals("name")) {
            if (value.isBlank()) {
                target().remove(key);
            } else {
                target().addProperty(key, value);
            }
            if (session.layer < 0) {
                screen.relabel();
            } else if (pieceButton != null) {
                pieceButton.setMessage(Component.literal(font.plainSubstrByWidth(layerName(session.layer), w - 34)));
            }
            return;
        }
        JsonElement parsed = parse(value);
        if (parsed == null) {
            target().remove(key);
        } else {
            target().add(key, parsed);
        }
    }

    private void rawRow(String key, String hint, int y) {
        label(y + 2, key, 0xFFC0C0C0);
        var box = new EditBox(font, px, y + 11, w, 14, Component.literal(key));
        box.setMaxLength(512);
        box.setValue(target().has(key) ? text(target().get(key)) : "");
        box.setHint(Component.literal(hint).withStyle(ChatFormatting.DARK_GRAY));
        var step = new EffectStudio.Snapshot[1];
        box.setResponder(value -> live(step, key, () -> write(key, value)));
        screen.put(box);
    }

    private String layerName(int index) {
        if (!layers().get(index).isJsonObject()) {
            return "?";
        }
        JsonObject layer = layers().get(index).getAsJsonObject();
        if (layer.has("name") && layer.get("name").isJsonPrimitive() && !layer.get("name").getAsString().isBlank()) {
            return layer.get("name").getAsString();
        }
        return typeName(type(layer));
    }

    private boolean layerOff(int index) {
        return layers().get(index).isJsonObject() && layers().get(index).getAsJsonObject().has("off")
                && layers().get(index).getAsJsonObject().get("off").getAsBoolean();
    }

    private void setOff(int index, boolean off) {
        JsonObject layer = layers().get(index).getAsJsonObject();
        if (off) {
            layer.addProperty("off", true);
        } else {
            layer.remove("off");
        }
    }

    void choose(String title, @Nullable String name, List<Choice> choices, Consumer<Integer> action) {
        chooserOpen = true;
        chooserTitle = title;
        this.choices = choices;
        chooserAction = action;
        chooserScroll = 0;
        chooserNamed = name != null;
        if (name != null) {
            chooserName.setValue(name);
            chooserName.setFocused(true);
            chooserName.moveCursorToEnd(false);
            chooserName.setHighlightPos(0);
        }
    }

    String chosenName() {
        return chooserName.getValue().trim();
    }

    boolean scrolled(double mouseX, double mouseY, int step) {
        if (chooserOpen) {
            chooserScroll = Math.max(0, chooserScroll - step);
            return true;
        }
        if (pickerOpen) {
            pickerScroll = Math.max(0, pickerScroll - step);
            return true;
        }
        if (id == null || mouseX < px - 2) {
            return false;
        }
        if (mouseY >= rowsTop - 18) {
            int next = Math.max(0, Math.min(scrollMax, scroll - step));
            if (next != scroll) {
                scroll = next;
                screen.refresh();
            }
            return true;
        }
        if (mouseY >= listTop) {
            int next = Math.max(0, Math.min(layers().size() - listFit, listScroll - step));
            if (next != listScroll) {
                listScroll = next;
                screen.refresh();
            }
            return true;
        }
        return false;
    }

    boolean keyed(KeyEvent event) {
        if (chooserOpen) {
            if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
                closeChooser();
            } else if (chooserNamed) {
                chooserName.keyPressed(event);
            }
            return true;
        }
        if (pickerOpen) {
            if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
                closePicker();
            } else {
                pickerSearch.keyPressed(event);
            }
            return true;
        }
        return false;
    }

    boolean typed(CharacterEvent event) {
        if (chooserOpen) {
            if (chooserNamed) {
                chooserName.charTyped(event);
            }
            return true;
        }
        if (pickerOpen) {
            pickerSearch.charTyped(event);
            return true;
        }
        return false;
    }

    private int chooserTop() {
        return chooserNamed ? 46 : 22;
    }

    private int[] chooserBox() {
        int bw = Math.min(width - 40, 360);
        int bh = Math.min(height - 40, chooserTop() + 8 + choices.size() * 26);
        return new int[]{(width - bw) / 2, (height - bh) / 2, bw, bh};
    }

    private int chooserRows() {
        return Math.max(1, (chooserBox()[3] - chooserTop() - 8) / 26);
    }

    private int chooserIndexAt(double mouseX, double mouseY) {
        int[] box = chooserBox();
        if (mouseX < box[0] + 6 || mouseX >= box[0] + box[2] - 6 || mouseY < box[1] + chooserTop()) {
            return -1;
        }
        int row = (int) (mouseY - box[1] - chooserTop()) / 26;
        return row >= chooserRows() ? -1 : chooserScroll + row;
    }

    private void renderChooser(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
        gfx.pose().pushMatrix();
        gfx.nextStratum();
        gfx.fill(0, 0, width, height, 0xA0000000);
        int[] box = chooserBox();
        gfx.fill(box[0] - 1, box[1] - 1, box[0] + box[2] + 1, box[1] + box[3] + 1, 0xFF8080A0);
        gfx.fill(box[0], box[1], box[0] + box[2], box[1] + box[3], 0xFF1E1E28);
        gfx.text(font, chooserTitle, box[0] + 8, box[1] + 7, 0xFFFFFFFF);
        if (chooserNamed) {
            String name = I18n.get("gui.mm.effect_studio.new_name");
            gfx.text(font, name, box[0] + 8, box[1] + 27, 0xFFC0C0C0);
            chooserName.setX(box[0] + 14 + font.width(name));
            chooserName.setY(box[1] + 23);
            chooserName.setWidth(box[2] - 22 - font.width(name));
            chooserName.extractRenderState(gfx, mouseX, mouseY, partialTick);
        }
        int shown = chooserRows();
        chooserScroll = Math.max(0, Math.min(chooserScroll, Math.max(0, choices.size() - shown)));
        int hover = chooserIndexAt(mouseX, mouseY);
        for (int r = 0; r < shown && chooserScroll + r < choices.size(); r++) {
            int index = chooserScroll + r;
            Choice choice = choices.get(index);
            int y = box[1] + chooserTop() + r * 26;
            gfx.fill(box[0] + 6, y, box[0] + box[2] - 8, y + 24, index == hover ? 0xFF3A4A66 : 0xFF2A2A38);
            icon(gfx, choice.fx(), box[0] + 9, y + 3, 18);
            gfx.text(font, font.plainSubstrByWidth(choice.title(), box[2] - 48), box[0] + 32, y + 3, 0xFFFFFFFF);
            gfx.text(font, font.plainSubstrByWidth(choice.tip(), box[2] - 48), box[0] + 32, y + 13, 0xFFA0A0A0);
        }
        if (choices.size() > shown) {
            bar(gfx, box[0] + box[2] - 5, box[1] + chooserTop(), shown * 26, shown, choices.size(), chooserScroll, choices.size() - shown);
        }
        gfx.pose().popMatrix();
    }

    private static void bar(GuiGraphicsExtractor gfx, int x, int top, int track, int shown, int total, int at, int max) {
        int size = Math.max(10, track * shown / Math.max(1, total));
        int y = top + (track - size) * at / Math.max(1, max);
        gfx.fill(x, top, x + 3, top + track, 0x40FFFFFF);
        gfx.fill(x, y, x + 3, y + size, 0xC0FFFFFF);
    }

    void icon(GuiGraphicsExtractor gfx, @Nullable JsonObject fx, int x, int y, int size) {
        JsonObject layer = null;
        if (fx != null && fx.has("layers")) {
            for (JsonElement element : fx.getAsJsonArray("layers")) {
                if (element.isJsonObject() && element.getAsJsonObject().has("texture")) {
                    layer = element.getAsJsonObject();
                    break;
                }
            }
        }
        if (layer == null) {
            return;
        }
        int rgb = layer.has("color") || !type(layer).equals("seep") ? iconColor(layer.get("color")) : 0xA01818;
        thumb(gfx, Identifier.tryParse(layer.get("texture").getAsString()), x, y, size, 0xFF000000 | rgb);
    }

    private static int iconColor(@Nullable JsonElement color) {
        JsonElement value = color;
        if (value != null && value.isJsonObject()) {
            JsonObject o = value.getAsJsonObject();
            value = o.has("working") ? o.get("working") : o.get("idle");
        }
        if (value != null && value.isJsonArray() && !value.getAsJsonArray().isEmpty()) {
            value = value.getAsJsonArray().get(0);
        }
        int rgb = value != null && value.isJsonPrimitive() ? hex(value.getAsString()) : -1;
        return rgb < 0 ? 0xFFFFFF : rgb;
    }

    void render(GuiGraphicsExtractor gfx) {
        if (id == null) {
            return;
        }
        for (Object[] l : labels) {
            int x = (int) l[0];
            int y = (int) l[1];
            if (l[4] instanceof String text) {
                gfx.text(font, text, x, y, (int) l[5]);
            } else if (l[4] instanceof FxSchema.Field f) {
                gfx.fill(x, y, x + 14, y + 14, 0xFFFFFFFF);
                gfx.fill(x + 1, y + 1, x + 7, y + 13, 0xFF000000 | colorValue(f, false));
                gfx.fill(x + 7, y + 1, x + 13, y + 13, 0xFF000000 | colorValue(f, true));
            } else if (l[4] instanceof Identifier texture) {
                thumb(gfx, texture, x, y, 14);
            } else if ((int) l[2] > 14) {
                gfx.outline(x, y, (int) l[2], (int) l[3], (int) l[5]);
                gfx.fill(x, y, x + 2, y + (int) l[3], (int) l[5]);
            }
        }
        if (scrollMax > 0) {
            int shown = Math.max(1, rows.size() - scrollMax);
            bar(gfx, px + w + 2, rowsTop, rowsBottom - rowsTop, shown, rows.size(), scroll, scrollMax);
        }
        if (layers().size() > listFit) {
            bar(gfx, px + w + 2, listTop, listFit * LINE - 1, listFit, layers().size(), listScroll, layers().size() - listFit);
        }
    }

    void renderModal(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
        if (pickerOpen) {
            renderPicker(gfx, mouseX, mouseY, partialTick);
        }
        if (chooserOpen) {
            renderChooser(gfx, mouseX, mouseY, partialTick);
        }
    }

    private static List<Identifier> listTextures(String folder) {
        var resources = Minecraft.getInstance().getResourceManager();
        return resources.listResources(folder, path -> path.getPath().endsWith(".png")).keySet().stream().sorted().toList();
    }

    private static List<Identifier> listFluidTextures(List<Identifier> all) {
        var resources = Minecraft.getInstance().getResourceManager();
        var found = new TreeSet<Identifier>();
        for (var fluid : BuiltInRegistries.FLUID) {
            try {
                for (var atlasSprite : List.of(FluidSprites.still(fluid), FluidSprites.flowing(fluid))) {
                    Identifier sprite = atlasSprite.contents().name();
                    Identifier file = Identifier.fromNamespaceAndPath(sprite.getNamespace(), "textures/" + sprite.getPath() + ".png");
                    if (resources.getResource(file).isPresent()) {
                        found.add(file);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        for (Identifier texture : all) {
            String path = texture.getPath();
            String name = path.substring(path.lastIndexOf('/') + 1, path.length() - 4);
            if (name.endsWith("_still") || name.endsWith("_flow") || name.endsWith("_flowing") || path.contains("/fluid/") || path.contains("/fluids/")) {
                found.add(texture);
            }
        }
        return List.copyOf(found);
    }

    private List<Identifier> pickerList() {
        if (pickerCache == null) {
            if (pickerMode > 0 && allTextures == null) {
                allTextures = listTextures("textures");
            }
            if (pickerMode == 1 && fluidTextures == null) {
                fluidTextures = listFluidTextures(allTextures);
            }
            List<Identifier> source = pickerMode == 0 ? textures : pickerMode == 1 ? fluidTextures : allTextures;
            String needle = pickerSearch.getValue().trim().toLowerCase(Locale.ROOT);
            pickerCache = needle.isEmpty() ? source : source.stream().filter(t -> t.toString().toLowerCase(Locale.ROOT).contains(needle)).toList();
        }
        return pickerCache;
    }

    private void openPicker() {
        pickerOpen = true;
        pickerScroll = 0;
        pickerCache = null;
        folderError = null;
        pickerSearch.setFocused(true);
    }

    private void refreshTextures() {
        textures = listTextures("textures/fx");
        allTextures = null;
        fluidTextures = null;
        pickerCache = null;
        textureInfo.clear();
    }

    private void openTextureFolder() {
        Path dir = FMLPaths.GAMEDIR.get().resolve("kubejs").resolve("assets").resolve(session.structure.getNamespace())
                .resolve("textures").resolve("fx");
        try {
            Files.createDirectories(dir);
            Util.getPlatform().openFile(dir.toFile());
        } catch (Exception e) {
            folderError = e.getMessage() != null ? e.getMessage() : e.toString();
        }
    }

    private void reloadTextures() {
        if (reloadingTextures) {
            return;
        }
        reloadingTextures = true;
        Minecraft mc = Minecraft.getInstance();
        mc.reloadResourcePacks().thenRun(() -> mc.execute(() -> {
            try {
                session.edited.forEach((editedId, edited) -> {
                    try {
                        FxManager.preview(editedId, edited);
                    } catch (Exception ignored) {
                    }
                });
                refreshTextures();
            } finally {
                reloadingTextures = false;
            }
        }));
    }

    private static String type(JsonObject layer) {
        return layer.has("type") ? layer.get("type").getAsString() : "?";
    }

    private static String typeName(String type) {
        String key = "gui.mm.effect_studio.layer." + type;
        return I18n.exists(key) ? I18n.get(key) : type;
    }

    private static String pretty(String text) {
        String spaced = text.replace('_', ' ');
        return spaced.isEmpty() ? spaced : Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }

    private boolean toggleValue(FxSchema.Field f) {
        boolean value = Boolean.parseBoolean(f.def());
        JsonElement e = target().get(f.key());
        if (e != null && e.isJsonPrimitive()) {
            try {
                value = e.getAsBoolean();
            } catch (Exception ignored) {
            }
        }
        return f.invert() != value;
    }

    private double[] idleWorking(FxSchema.Field f) {
        double def = parse(f.def(), 0);
        double[] result = {def, def};
        JsonElement e = target().get(f.key());
        try {
            if (e != null && e.isJsonObject()) {
                JsonObject o = e.getAsJsonObject();
                result[0] = o.has("idle") ? o.get("idle").getAsDouble() : def;
                result[1] = o.has("working") ? o.get("working").getAsDouble() : def;
            } else if (e != null && e.isJsonPrimitive()) {
                result[0] = e.getAsDouble();
                result[1] = result[0];
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    private double[] numberParts(FxSchema.Field f) {
        int n = Math.max(1, f.count());
        String[] defs = f.def().split(",");
        double[] result = new double[n];
        JsonElement e = target().get(f.key());
        for (int i = 0; i < n; i++) {
            result[i] = parse(defs[Math.min(i, defs.length - 1)], 0);
            try {
                if (e != null && e.isJsonArray() && e.getAsJsonArray().size() > i) {
                    result[i] = e.getAsJsonArray().get(i).getAsDouble();
                } else if (e != null && e.isJsonPrimitive()) {
                    result[i] = e.getAsDouble();
                }
            } catch (Exception ignored) {
            }
        }
        return result;
    }

    private void writeNumberParts(FxSchema.Field f, double[] values) {
        if (values.length == 1 || (values.length == 2 && values[0] == values[1])) {
            target().add(f.key(), number(values[0]));
            return;
        }
        var array = new JsonArray();
        for (double v : values) {
            array.add(number(v));
        }
        target().add(f.key(), array);
    }

    private static double parse(String text, double fallback) {
        try {
            return Double.parseDouble(text.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static JsonPrimitive number(double value) {
        double rounded = Math.round(value * 1_000_000) / 1_000_000.0;
        if (Math.abs(rounded - Math.rint(rounded)) < 1e-9) {
            return new JsonPrimitive((long) Math.rint(rounded));
        }
        return new JsonPrimitive(rounded);
    }

    private static int hex(String text) {
        String digits = text.startsWith("#") ? text.substring(1) : text;
        if (digits.length() != 6) {
            return -1;
        }
        try {
            return Integer.parseInt(digits, 16);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private String[] colorParts(FxSchema.Field f, boolean working) {
        int n = Math.max(1, f.count());
        String[] defs = f.def().split(",");
        String[] result = new String[n];
        JsonElement e = target().get(f.key());
        if (e != null && e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            String state = working ? "working" : "idle";
            e = o.get(o.has(state) ? state : working ? "idle" : "working");
        }
        for (int i = 0; i < n; i++) {
            result[i] = defs[Math.min(i, defs.length - 1)].trim();
            try {
                if (e != null && e.isJsonArray() && e.getAsJsonArray().size() > i) {
                    result[i] = e.getAsJsonArray().get(i).getAsString();
                } else if (e != null && e.isJsonPrimitive()) {
                    result[i] = e.getAsString();
                }
            } catch (Exception ignored) {
            }
        }
        return result;
    }

    private int colorValue(FxSchema.Field f, boolean working) {
        String[] parts = colorParts(f, working);
        int rgb = hex(parts[Math.min(f.part() < 0 ? 0 : f.part(), parts.length - 1)]);
        return rgb >= 0 ? rgb : 0xFFFFFF;
    }

    private void writeColor(FxSchema.Field f, int rgb) {
        JsonElement idle = colorJson(f, false, state(f) != 2, rgb);
        JsonElement working = colorJson(f, true, state(f) != 1, rgb);
        if (state(f) == 0) {
            target().add(f.key(), idle);
            return;
        }
        var split = new JsonObject();
        boolean seep = "seep".equals(type(target()));
        if (!seep || state(f) != 2 || hasColor(f, "idle")) {
            split.add("idle", idle);
        }
        if (!seep || state(f) != 1 || hasColor(f, "working")) {
            split.add("working", working);
        }
        target().add(f.key(), split);
    }

    private boolean hasColor(FxSchema.Field f, String state) {
        JsonElement e = target().get(f.key());
        return e != null && (!e.isJsonObject() || e.getAsJsonObject().has(state));
    }

    private JsonElement colorJson(FxSchema.Field f, boolean working, boolean change, int rgb) {
        String[] parts = colorParts(f, working);
        if (change) {
            parts[f.part() < 0 ? 0 : f.part()] = String.format(Locale.ROOT, "#%06x", rgb);
        }
        if (parts.length == 1 || parts[0].equalsIgnoreCase(parts[1])) {
            return new JsonPrimitive(parts[0]);
        }
        var array = new JsonArray();
        for (String part : parts) {
            array.add(part);
        }
        return array;
    }

    private static String textureName(String texture) {
        Identifier rl = Identifier.tryParse(texture);
        if (rl == null) {
            return texture;
        }
        String path = rl.getPath();
        int slash = path.lastIndexOf('/');
        String name = path.substring(slash + 1);
        if (name.endsWith(".png")) {
            name = name.substring(0, name.length() - 4);
        }
        return rl.getNamespace().equals("mm") ? name : rl.getNamespace() + ": " + name;
    }

    private List<String> anchorOptions(FxSchema.Field f) {
        var names = new ArrayList<String>();
        if (session.selected >= 0 && session.selected < session.effects.size()) {
            JsonObject effect = session.effects.get(session.selected);
            if (effect.has("anchors") && effect.get("anchors").isJsonObject()) {
                Set<String> kinds = anchorKinds(f);
                for (var entry : effect.getAsJsonObject("anchors").entrySet()) {
                    if (kinds.contains(anchorKind(entry.getValue()))) {
                        names.add(entry.getKey());
                    }
                }
            }
        }
        String current = choiceValue(f);
        if (!current.isEmpty() && !names.contains(current)) {
            names.add(0, current);
        }
        if (names.isEmpty()) {
            names.add(f.def());
        }
        return names;
    }

    private static String anchorKind(JsonElement anchor) {
        if (anchor.isJsonPrimitive() && anchor.getAsJsonPrimitive().isNumber()) {
            return "height";
        }
        return anchor.isJsonArray() ? "point" : "area";
    }

    private Set<String> anchorKinds(FxSchema.Field f) {
        String layer = type(target());
        return switch (layer + "." + f.key()) {
            case "stream.to", "drip.to", "pool.to" -> Set.of("height", "point");
            case "seep.top" -> Set.of("height");
            case "glow.at" -> target().has("mode") && "halo".equals(choiceMode()) ? Set.of("point") : Set.of("area");
            default -> Set.of("point");
        };
    }

    private String choiceMode() {
        JsonElement mode = target().get("mode");
        return mode != null && mode.isJsonPrimitive() ? mode.getAsString() : "faces";
    }

    private String choiceValue(FxSchema.Field f) {
        JsonElement e = target().get(f.key());
        if (e == null || e.isJsonNull()) {
            return f.def();
        }
        return e.isJsonPrimitive() ? e.getAsString() : text(e);
    }

    private Component optionText(FxSchema.Field f, String option) {
        String key = "gui.mm.effect_studio.opt." + f.key() + "." + option;
        return I18n.exists(key) ? Component.translatable(key) : Component.literal(f.kind() == FxSchema.Kind.ANCHOR ? pretty(option) : option);
    }

    private String freeSpotName(String base) {
        var taken = new java.util.HashSet<String>();
        JsonObject effect = session.effects.get(session.selected);
        if (effect.has("anchors") && effect.get("anchors").isJsonObject()) {
            taken.addAll(effect.getAsJsonObject("anchors").keySet());
        }
        for (JsonElement element : layers()) {
            if (element.isJsonObject()) {
                for (var entry : element.getAsJsonObject().entrySet()) {
                    if (entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isString()) {
                        taken.add(entry.getValue().getAsString());
                    }
                }
            }
        }
        String name = base;
        for (int n = 2; taken.contains(name); n++) {
            name = base + "_" + n;
        }
        return name;
    }

    @Nullable
    static JsonElement parse(String text) {
        String value = text.trim();
        if (value.isEmpty()) {
            return null;
        }
        int slash = value.indexOf(" / ");
        if (slash > 0) {
            var pair = new JsonObject();
            pair.add("idle", parse(value.substring(0, slash)));
            pair.add("working", parse(value.substring(slash + 3)));
            return pair;
        }
        if (value.contains(",")) {
            var array = new JsonArray();
            for (String part : value.split(",")) {
                JsonElement element = parse(part);
                if (element != null) {
                    array.add(element);
                }
            }
            return array;
        }
        if (value.equals("true") || value.equals("false")) {
            return new JsonPrimitive(Boolean.parseBoolean(value));
        }
        try {
            return new JsonPrimitive(Double.parseDouble(value));
        } catch (NumberFormatException e) {
            return new JsonPrimitive(value);
        }
    }

    static String text(JsonElement value) {
        if (value.isJsonObject() && value.getAsJsonObject().has("idle")) {
            return text(value.getAsJsonObject().get("idle")) + " / " + text(value.getAsJsonObject().get("working"));
        }
        if (value.isJsonArray()) {
            var parts = new ArrayList<String>();
            value.getAsJsonArray().forEach(e -> parts.add(text(e)));
            return String.join(", ", parts);
        }
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            double d = value.getAsDouble();
            return d == Math.rint(d) ? Long.toString((long) d) : Double.toString(d);
        }
        return value.isJsonPrimitive() ? value.getAsString() : value.toString();
    }

    private static String format(double value) {
        if (Math.abs(value - Math.rint(value)) < 1e-9) {
            return Long.toString((long) Math.rint(value));
        }
        String text = String.format(Locale.ROOT, "%.3f", value);
        while (text.endsWith("0")) {
            text = text.substring(0, text.length() - 1);
        }
        return text;
    }

    private String layerKey() {
        return session.layer < 0 ? "effect" : type(target());
    }

    private static String fieldKey(FxSchema.Field f, String layer, String suffix) {
        String part = f.count() > 1 ? "." + f.part() : "";
        String specific = "gui.mm.effect_studio.f." + layer + "." + f.key() + part + suffix;
        return I18n.exists(specific) ? specific : "gui.mm.effect_studio.f." + f.key() + part + suffix;
    }

    private String fieldName(FxSchema.Field f) {
        return fieldName(f, layerKey());
    }

    private static String fieldName(FxSchema.Field f, String layer) {
        String key = fieldKey(f, layer, "");
        return I18n.exists(key) ? I18n.get(key) : pretty(f.key());
    }

    private String fieldTip(FxSchema.Field f) {
        return fieldTip(f, layerKey());
    }

    private static String fieldTip(FxSchema.Field f, String layer) {
        String key = fieldKey(f, layer, ".tip");
        return I18n.exists(key) ? I18n.get(key) : "";
    }

    boolean clicked(MouseButtonEvent event, boolean doubleClick) {
        if (chooserOpen) {
            int[] box = chooserBox();
            if (event.x() < box[0] || event.x() >= box[0] + box[2] || event.y() < box[1] || event.y() >= box[1] + box[3]) {
                closeChooser();
                return true;
            }
            int index = chooserIndexAt(event.x(), event.y());
            if (event.button() == 0 && index >= 0 && index < choices.size()) {
                closeChooser();
                chooserAction.accept(index);
            } else if (chooserNamed) {
                chooserName.mouseClicked(event, doubleClick);
                chooserName.setFocused(true);
            }
            return true;
        }
        if (!pickerOpen) {
            return false;
        }
        int[] box = pickerBox();
        if (event.x() < box[0] || event.x() >= box[0] + box[2] || event.y() < box[1] || event.y() >= box[1] + box[3]) {
            closePicker();
            return true;
        }
        if (event.button() == 0) {
            int[][] rects = pickerButtonRects(box);
            for (int k = 0; k < rects.length; k++) {
                if (event.x() >= rects[k][0] && event.x() < rects[k][0] + rects[k][2] && event.y() >= rects[k][1] && event.y() < rects[k][1] + rects[k][3]) {
                    pickerButtonPressed(k);
                    return true;
                }
            }
            pickerSearch.mouseClicked(event, doubleClick);
            pickerSearch.setFocused(true);
        }
        int index = pickerIndexAt(event.x(), event.y());
        List<Identifier> list = pickerList();
        if (event.button() == 0 && index >= 0 && index < list.size()) {
            closePicker();
            edit(() -> target().addProperty("texture", list.get(index).toString()));
        }
        return true;
    }

    private static final int MAX_PREVIEW = 512;
    private static final int GRID_TOP = 42;
    private static final int GRID_FOOT = 30;
    private static final String[] PICKER_BUTTONS = {"effects", "fluids", "all", "folder", "reload"};

    private int[] pickerBox() {
        int w = Math.min(width - 40, 420);
        int h = Math.min(height - 40, 330);
        return new int[]{(width - w) / 2, (height - h) / 2, w, h};
    }

    private int pickerCols() {
        return Math.max(1, (pickerBox()[2] - 16) / CELL);
    }

    private int pickerRows() {
        return Math.max(1, (pickerBox()[3] - GRID_TOP - GRID_FOOT) / CELL);
    }

    private int[][] pickerButtonRects(int[] box) {
        int[][] rects = new int[PICKER_BUTTONS.length][];
        int x = box[0] + box[2] - 8;
        for (int k = PICKER_BUTTONS.length - 1; k >= 0; k--) {
            int w = font.width(Component.translatable("gui.mm.effect_studio.texture_btn." + PICKER_BUTTONS[k])) + 10;
            x -= w;
            rects[k] = new int[]{x, box[1] + 4, w, 14};
            x -= 2;
        }
        return rects;
    }

    private void pickerButtonPressed(int index) {
        switch (index) {
            case 0, 1, 2 -> {
                pickerMode = index;
                pickerCache = null;
                pickerScroll = 0;
            }
            case 3 -> openTextureFolder();
            default -> reloadTextures();
        }
    }

    private int pickerIndexAt(double mouseX, double mouseY) {
        int[] box = pickerBox();
        int cols = pickerCols();
        int cx = (int) (mouseX - box[0] - 8) / CELL;
        int cy = (int) (mouseY - box[1] - GRID_TOP) / CELL;
        if (mouseX < box[0] + 8 || mouseY < box[1] + GRID_TOP || cx >= cols || cy >= pickerRows()) {
            return -1;
        }
        return (pickerScroll + cy) * cols + cx;
    }

    private int[] info(Identifier texture) {
        return textureInfo.computeIfAbsent(texture, EffectInspector::readInfo);
    }

    private static int[] readInfo(Identifier texture) {
        var resources = Minecraft.getInstance().getResourceManager();
        try (InputStream in = resources.open(texture)) {
            byte[] data = in.readAllBytes();
            if (data.length >= 24 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G') {
                int w = (data[16] & 0xFF) << 24 | (data[17] & 0xFF) << 16 | (data[18] & 0xFF) << 8 | (data[19] & 0xFF);
                int h = (data[20] & 0xFF) << 24 | (data[21] & 0xFF) << 16 | (data[22] & 0xFF) << 8 | (data[23] & 0xFF);
                if (w > MAX_PREVIEW || h > MAX_PREVIEW) {
                    return new int[]{3, w, h};
                }
            }
            return decodeInfo(data);
        } catch (Exception e) {
            return new int[]{0, 1, 1};
        }
    }

    private static int[] decodeInfo(byte[] data) {
        try (NativeImage image = NativeImage.read(new java.io.ByteArrayInputStream(data))) {
            int corner = image.getPixel(0, 0);
            int kind = (corner >>> 24) == 0 ? 1 : (corner & 0xFFFFFF) == 0 ? 2 : 3;
            return new int[]{kind, image.getWidth(), image.getHeight()};
        } catch (Exception e) {
            return new int[]{0, 1, 1};
        }
    }

    private void thumb(GuiGraphicsExtractor gfx, @Nullable Identifier texture, int x, int y, int size) {
        thumb(gfx, texture, x, y, size, 0xFFFFFFFF);
    }

    private void thumb(GuiGraphicsExtractor gfx, @Nullable Identifier texture, int x, int y, int size, int tint) {
        gfx.fill(x, y, x + size, y + size, 0xFF101010);
        if (texture == null) {
            return;
        }
        int[] info = info(texture);
        if (info[0] == 0) {
            gfx.centeredText(font, "?", x + size / 2, y + size / 2 - 4, 0xFFFF5555);
            return;
        }
        if (info[1] > MAX_PREVIEW || info[2] > MAX_PREVIEW) {
            gfx.centeredText(font, "\u2026", x + size / 2, y + size / 2 - 4, 0xFFAAAAAA);
            return;
        }
        int lo = Math.min(info[1], info[2]);
        int hi = Math.max(info[1], info[2]);
        if (hi % lo == 0) {
            gfx.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0, 0, size, size, lo, lo, info[1], info[2], tint);
        } else {
            gfx.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0, 0, size, size, info[1], info[2], info[1], info[2], tint);
        }
    }

    private void renderPicker(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
        gfx.pose().pushMatrix();
        gfx.nextStratum();
        gfx.fill(0, 0, width, height, 0xA0000000);
        int[] box = pickerBox();
        gfx.fill(box[0] - 1, box[1] - 1, box[0] + box[2] + 1, box[1] + box[3] + 1, 0xFF8080A0);
        gfx.fill(box[0], box[1], box[0] + box[2], box[1] + box[3], 0xFF1E1E28);
        gfx.text(font, Component.translatable("gui.mm.effect_studio.texture_pick"), box[0] + 8, box[1] + 8, 0xFFFFFFFF);
        int[][] rects = pickerButtonRects(box);
        String tip = null;
        for (int k = 0; k < rects.length; k++) {
            int[] r = rects[k];
            boolean over = mouseX >= r[0] && mouseX < r[0] + r[2] && mouseY >= r[1] && mouseY < r[1] + r[3];
            boolean on = k < 3 && k == pickerMode || k == 4 && reloadingTextures;
            gfx.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], on ? 0xFF3A6A4A : over ? 0xFF4A4A60 : 0xFF2E2E40);
            gfx.outline(r[0], r[1], r[2], r[3], over ? 0xFFFFFFFF : 0xFF606078);
            gfx.centeredText(font, Component.translatable("gui.mm.effect_studio.texture_btn." + PICKER_BUTTONS[k]), r[0] + r[2] / 2, r[1] + 3, 0xFFFFFFFF);
            if (over) {
                tip = PICKER_BUTTONS[k];
            }
        }
        pickerSearch.setX(box[0] + 8);
        pickerSearch.setY(box[1] + 24);
        pickerSearch.setWidth(box[2] - 16);
        pickerSearch.extractRenderState(gfx, mouseX, mouseY, partialTick);
        if (pickerSearch.getValue().isEmpty()) {
            gfx.text(font, Component.translatable("gui.mm.effect_studio.texture_search"), box[0] + 12, box[1] + 27, 0xFF707080);
        }
        List<Identifier> list = pickerList();
        int cols = pickerCols();
        int visible = pickerRows();
        int total = (list.size() + cols - 1) / cols;
        pickerScroll = Math.max(0, Math.min(pickerScroll, Math.max(0, total - visible)));
        String current = target().has("texture") && target().get("texture").isJsonPrimitive() ? target().get("texture").getAsString() : "";
        int hover = pickerIndexAt(mouseX, mouseY);
        for (int r = 0; r < visible; r++) {
            for (int c = 0; c < cols; c++) {
                int index = (pickerScroll + r) * cols + c;
                if (index >= list.size()) {
                    break;
                }
                int x = box[0] + 8 + c * CELL;
                int y = box[1] + GRID_TOP + r * CELL;
                Identifier texture = list.get(index);
                boolean chosen = texture.toString().equals(current);
                gfx.fill(x, y, x + CELL - 4, y + CELL - 4, chosen ? 0xFF50C878 : index == hover ? 0xFFFFFFFF : 0xFF404050);
                thumb(gfx, texture, x + 2, y + 2, CELL - 8);
            }
        }
        if (total > visible) {
            int trackH = visible * CELL - 4;
            int barH = Math.max(10, trackH * visible / total);
            int barY = box[1] + GRID_TOP + (trackH - barH) * pickerScroll / Math.max(1, total - visible);
            gfx.fill(box[0] + box[2] - 6, box[1] + GRID_TOP, box[0] + box[2] - 3, box[1] + GRID_TOP + trackH, 0x40FFFFFF);
            gfx.fill(box[0] + box[2] - 6, barY, box[0] + box[2] - 3, barY + barH, 0xC0FFFFFF);
        }
        int footY = box[1] + box[3] - GRID_FOOT + 6;
        if (hover >= 0 && hover < list.size()) {
            gfx.text(font, font.plainSubstrByWidth(list.get(hover).toString(), box[2] - 16), box[0] + 8, footY, 0xFFE0E0E0);
        } else if (folderError != null) {
            gfx.text(font, font.plainSubstrByWidth(folderError, box[2] - 16), box[0] + 8, footY, 0xFFFF5555);
        } else if (list.isEmpty()) {
            gfx.text(font, Component.translatable("gui.mm.effect_studio.texture_empty"), box[0] + 8, footY, 0xFFFFAA00);
        } else {
            var hintLines = font.split(Component.translatable("gui.mm.effect_studio.texture_hint", session.structure.getNamespace()), box[2] - 16);
            for (int line = 0; line < Math.min(2, hintLines.size()); line++) {
                gfx.text(font, hintLines.get(line), box[0] + 8, footY + line * 10, 0xFF909090);
            }
        }
        if (tip != null) {
            gfx.setTooltipForNextFrame(font, font.split(Component.translatable("gui.mm.effect_studio.texture_btn." + tip + ".tip"), 200), mouseX, mouseY);
        }
        gfx.pose().popMatrix();
    }

    @Nullable
    private String textureWarning(JsonObject layer) {
        String type = type(layer);
        if (!layer.has("texture")) {
            return null;
        }
        Identifier texture = Identifier.tryParse(layer.get("texture").getAsString());
        int kind = texture == null ? 0 : info(texture)[0];
        if (kind == 0) {
            return "gui.mm.effect_studio.warn.missing";
        }
        String fallback = type.equals("emitter") ? "translucent" : (type.equals("beam") || type.equals("glow") ? "additive" : null);
        if (fallback == null) {
            return null;
        }
        String blend = layer.has("blend") ? layer.get("blend").getAsString() : fallback;
        if (blend.equals("additive") && kind == 1) {
            return "gui.mm.effect_studio.warn.additive";
        }
        if (blend.equals("translucent") && kind == 2) {
            return "gui.mm.effect_studio.warn.translucent";
        }
        return null;
    }

    private static final class NumberSlider extends AbstractSliderButton {
        private final double min;
        private final double max;
        private final double step;
        private final Consumer<Double> onChange;
        private final Runnable onStart;
        private double last;
        private boolean fresh;

        NumberSlider(int x, int y, int width, int height, FxSchema.Field f, double current, Runnable onStart, Consumer<Double> onChange) {
            super(x, y, width, height, Component.empty(), 0);
            this.onStart = onStart;
            this.min = Math.min(f.min(), current);
            this.max = Math.max(f.max(), current);
            this.step = f.step();
            this.onChange = onChange;
            this.value = max > min ? (current - min) / (max - min) : 0;
            this.last = real();
            setMessage(Component.literal(format(current)));
        }

        private double real() {
            double raw = min + value * (max - min);
            double snapped = Math.round(raw / step) * step;
            return Math.max(min, Math.min(max, Math.round(snapped * 1_000_000) / 1_000_000.0));
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            fresh = true;
            super.onClick(event, doubleClick);
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (event.key() == GLFW.GLFW_KEY_LEFT || event.key() == GLFW.GLFW_KEY_RIGHT) {
                fresh = true;
            }
            return super.keyPressed(event);
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(format(real())));
        }

        @Override
        protected void applyValue() {
            double now = real();
            if (now != last) {
                last = now;
                if (fresh) {
                    fresh = false;
                    onStart.run();
                }
                onChange.accept(now);
            }
        }
    }

    static final class Swatch extends AbstractWidget {
        private final int rgb;
        private final Runnable onPick;

        Swatch(int x, int y, int rgb, Runnable onPick) {
            super(x, y, 11, 11, Component.empty());
            this.rgb = rgb;
            this.onPick = onPick;
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            onPick.run();
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
            gfx.fill(getX() - 1, getY() - 1, getX() + width + 1, getY() + height + 1, isHovered() ? 0xFFFFFFFF : 0xFF000000);
            gfx.fill(getX(), getY(), getX() + width, getY() + height, 0xFF000000 | rgb);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
        }
    }
}
