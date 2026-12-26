package io.ticticboom.mods.mm.client.structure;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

public final class BlockModels {
    private static ModelBlockRenderer renderer;

    private BlockModels() {
    }

    public static void draw(PoseStack pose, MultiBufferSource buffers, BlockAndTintGetter level, BlockPos pos, BlockState state) {
        draw(pose, buffers, level, pos, state, 1);
    }

    public static void draw(PoseStack pose, MultiBufferSource buffers, BlockAndTintGetter level, BlockPos pos, BlockState state, float alpha) {
        if (state.getRenderShape() != RenderShape.MODEL) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (renderer == null) {
            renderer = new ModelBlockRenderer(false, true, mc.getBlockColors());
        }
        var model = mc.getModelManager().getBlockStateModelSet().get(state);
        renderer.tesselateBlock((x, y, z, quad, instance) -> {
            instance.setLightCoords(LightCoordsUtil.FULL_BRIGHT);
            if (alpha < 1) {
                instance.multiplyColor(ARGB.white(alpha));
            }
            pose.pushPose();
            pose.translate(x, y, z);
            buffers.getBuffer(alpha < 1 ? RenderTypes.translucentMovingBlock() : renderType(quad.materialInfo().layer()))
                    .putBakedQuad(pose.last(), quad, instance);
            pose.popPose();
        }, 0, 0, 0, level, pos, state, model, state.getSeed(pos));
    }

    private static RenderType renderType(ChunkSectionLayer layer) {
        return switch (layer) {
            case SOLID -> RenderTypes.solidMovingBlock();
            case CUTOUT -> RenderTypes.cutoutMovingBlock();
            case TRANSLUCENT -> RenderTypes.translucentMovingBlock();
        };
    }
}
