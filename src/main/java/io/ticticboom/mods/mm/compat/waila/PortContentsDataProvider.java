package io.ticticboom.mods.mm.compat.waila;

import snownee.jade.api.view.ProgressView;
import io.ticticboom.mods.mm.util.TagIO;
import io.ticticboom.mods.mm.Ref;
import io.ticticboom.mods.mm.port.IPortBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.BoxStyle;
import snownee.jade.api.ui.JadeUI;

public class PortContentsDataProvider implements IServerDataProvider<BlockAccessor> {
    public static final Identifier UID = Ref.id("port_contents");
    public static final String KEY = "PortContents";
    public static final String FILL_KEY = "PortFill";
    public static final String FILL_COLOR_KEY = "PortFillColor";
    private static final int DEFAULT_FILL_COLOR = 0xFF35C9E6;

    public static final PortContentsDataProvider INSTANCE = new PortContentsDataProvider();

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        if (!(accessor.getBlockEntity() instanceof IPortBlockEntity port) || port.getStorage() == null) {
            return;
        }
        var lines = port.getStorage().describeContents();
        if (lines.isEmpty()) {
            return;
        }
        var fill = port.getStorage().fillRatio();
        if (fill >= 0) {
            data.putFloat(FILL_KEY, (float) fill);
            var color = port.getStorage().fillColor();
            if (color != 0) {
                data.putInt(FILL_COLOR_KEY, color);
            }
        }
        var registries = accessor.getLevel().registryAccess();
        var list = new ListTag();
        for (var line : lines) {
            list.add(StringTag.valueOf(TagIO.saveText(line, registries)));
        }
        data.put(KEY, list);
    }

    @Override
    public Identifier getUid() {
        return UID;
    }

    public static class TooltipProvider implements IBlockComponentProvider {
        public static final TooltipProvider INSTANCE = new TooltipProvider();

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            var data = accessor.getServerData();
            if (!data.contains(KEY)) {
                return;
            }
            var registries = accessor.getLevel().registryAccess();
            var list = data.getListOrEmpty(KEY);
            var fill = data.contains(FILL_KEY) ? data.getFloatOr(FILL_KEY, 0.0F) : -1;
            for (int i = 0; i < list.size(); i++) {
                var line = TagIO.loadText(list.getStringOr(i, ""), registries);
                if (line == null) {
                    continue;
                }
                if (i == 0 && fill >= 0) {
                    var color = data.contains(FILL_COLOR_KEY) ? data.getIntOr(FILL_COLOR_KEY, 0) : 0;
                    var part = ProgressView.Part.of(fill, color == 0 ? DEFAULT_FILL_COLOR : 0xFF000000 | color);
                    tooltip.add(JadeUI.progress(new ProgressView(part, line, JadeUI.progressStyle(), BoxStyle.nestedBox())));
                } else {
                    tooltip.add(line);
                }
            }
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }
}
