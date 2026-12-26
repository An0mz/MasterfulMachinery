package io.ticticboom.mods.mm.gateway;

import io.ticticboom.mods.mm.util.BlockUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import java.util.function.Consumer;

public class InputGatewayBlockItem extends BlockItem {
    public InputGatewayBlockItem(Block block) {
        super(block, BlockUtils.blockItemProperties("input_gateway"));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        for (int line = 1; line <= 4; line++) {
            tooltip.accept(Component.translatable("block.mm.input_gateway.tooltip." + line).withStyle(ChatFormatting.GRAY));
        }
    }
}
