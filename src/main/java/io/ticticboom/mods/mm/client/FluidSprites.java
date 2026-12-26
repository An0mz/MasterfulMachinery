package io.ticticboom.mods.mm.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

public final class FluidSprites {

    private FluidSprites() {
    }

    public static FluidModel model(Fluid fluid) {
        return Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid.defaultFluidState());
    }

    public static TextureAtlasSprite still(Fluid fluid) {
        return model(fluid).stillMaterial().sprite();
    }

    public static TextureAtlasSprite flowing(Fluid fluid) {
        return model(fluid).flowingMaterial().sprite();
    }

    public static int tint(FluidStack stack) {
        var source = model(stack.getFluid()).fluidTintSource();
        return source == null ? 0xFFFFFFFF : opaque(source.colorAsStack(stack));
    }

    public static TextureAtlasSprite block(Identifier id) {
        return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getSprite(id);
    }

    public static boolean missing(TextureAtlasSprite sprite) {
        return sprite.contents().name().equals(MissingTextureAtlasSprite.getLocation());
    }

    public static int opaque(int color) {
        return (color >>> 24) == 0 ? 0xFF000000 | color : color;
    }
}
