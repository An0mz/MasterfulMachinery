package io.ticticboom.mods.mm.compat.waila;

import io.ticticboom.mods.mm.Ref;
import io.ticticboom.mods.mm.client.util.BlockReasonText;
import io.ticticboom.mods.mm.controller.machine.register.MachineControllerBlockEntity;
import io.ticticboom.mods.mm.recipe.RecipeBlockReason;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

import java.util.Locale;

public class ControllerDataProvider implements IServerDataProvider<BlockAccessor> {
    public static final Identifier UID = Ref.id("controller_progress");
    private static final String STATUS_KEY = "Status";
    private static final String PROGRESS_KEY = "Progress";
    private static final String RUNNING_KEY = "Running";
    private static final String LIMIT_KEY = "ParallelLimit";
    private static final String REDSTONE_KEY = "RedstoneMode";
    private static final String OWNER_KEY = "Owner";
    private static final String BLOCKED_KEY = "Blocked";

    public static final ControllerDataProvider INSTANCE = new ControllerDataProvider();

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor blockAccessor) {
        if (!(blockAccessor.getBlockEntity() instanceof MachineControllerBlockEntity cbe)) {
            return;
        }
        String status = cbe.statusKey();
        data.putString(STATUS_KEY, status);
        if (cbe.getRecipeState() != null) {
            data.putFloat(PROGRESS_KEY, (float) cbe.getRecipeState().getTickPercentage());
        }
        if (!"not_formed".equals(status)) {
            data.putInt(RUNNING_KEY, cbe.getActiveRecipeCount());
            data.putInt(LIMIT_KEY, cbe.getDisplayedParallelLimit());
        }
        data.putString(REDSTONE_KEY, cbe.getRedstoneModeName().toLowerCase(Locale.ROOT));
        if (cbe.getNetworkLink() != null) {
            data.putString(OWNER_KEY, cbe.getNetworkLink().ownerName());
        }
        if (cbe.getBlockReason() != null) {
            data.put(BLOCKED_KEY, cbe.getBlockReason().save());
        }
    }

    @Override
    public Identifier getUid() {
        return UID;
    }

    static ChatFormatting statusColor(String status) {
        return switch (status) {
            case "not_formed" -> ChatFormatting.RED;
            case "paused", "stalled" -> ChatFormatting.GOLD;
            case "running" -> ChatFormatting.GREEN;
            default -> ChatFormatting.YELLOW;
        };
    }

    public static class TooltipProvider implements IBlockComponentProvider {
        public static final TooltipProvider INSTANCE = new TooltipProvider();

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor blockAccessor, IPluginConfig iPluginConfig) {
            CompoundTag data = blockAccessor.getServerData();
            if (!data.contains(STATUS_KEY)) {
                return;
            }
            String status = data.getStringOr(STATUS_KEY, "");
            tooltip.add(Component.translatable("gui.mm.controller.status." + status).withStyle(statusColor(status)));
            RecipeBlockReason blocked = data.contains(BLOCKED_KEY) ? RecipeBlockReason.load(data.getCompoundOrEmpty(BLOCKED_KEY)) : null;
            if (blocked != null) {
                tooltip.add(BlockReasonText.title(blocked).copy().withStyle(ChatFormatting.GOLD)
                        .append(Component.literal(": ").withStyle(ChatFormatting.GOLD))
                        .append(BlockReasonText.detail(blocked).copy().withStyle(ChatFormatting.GRAY)));
            }
            if (data.contains(PROGRESS_KEY)) {
                tooltip.add(Component.translatable("jade.mm.controller.progress", String.format("%.0f%%", data.getFloatOr(PROGRESS_KEY, 0.0F))));
            }
            if (data.contains(LIMIT_KEY)) {
                tooltip.add(Component.translatable("jade.mm.controller.parallel", data.getIntOr(RUNNING_KEY, 0), data.getIntOr(LIMIT_KEY, 0)));
            }
            String redstone = data.getStringOr(REDSTONE_KEY, "");
            if (!redstone.isEmpty() && !"ignored".equals(redstone)) {
                tooltip.add(Component.translatable("jade.mm.controller.redstone",
                        Component.translatable("gui.mm.controller.redstone." + redstone)));
            }
            if (data.contains(OWNER_KEY)) {
                tooltip.add(Component.translatable("jade.mm.controller.owner", data.getStringOr(OWNER_KEY, "")).withStyle(ChatFormatting.AQUA));
            }
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }
}
