package io.ticticboom.mods.mm.port.astral.starlight.register;

import io.ticticboom.mods.mm.util.BlockUtils;
import io.ticticboom.mods.mm.model.PortModel;
import io.ticticboom.mods.mm.port.IPortItem;
import io.ticticboom.mods.mm.setup.RegistryGroupHolder;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

public class AstralStarlightPortBlockItem extends BlockItem implements IPortItem {

    private final PortModel model;

    public AstralStarlightPortBlockItem(PortModel model, RegistryGroupHolder groupHolder) {
        super(groupHolder.getBlock().get(), BlockUtils.blockItemProperties(model.id()));
        this.model = model;
    }

    @Override
    public Component getTypeName() {
        return Component.translatable("port.mm.astral_starlight.name").withStyle(ChatFormatting.BOLD, ChatFormatting.BLUE);
    }

    @Override
    public PortModel getModel() {
        return model;
    }

    @Override
    public Component getName(ItemStack stack) {
        var name = getModel().displayName();
        return name != null ? name : super.getName(stack);
    }
}
