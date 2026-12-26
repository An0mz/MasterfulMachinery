package io.ticticboom.mods.mm.client.structure;

import com.mojang.blaze3d.vertex.PoseStack;
import io.ticticboom.mods.mm.builder.FramedCamo;
import io.ticticboom.mods.mm.compat.framedblocks.FramedCamos;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class GhostBlocks {
    private static final float ALPHA = 0.4F;

    private GhostBlocks() {
    }

    @Nullable
    public static BlockEntity camoPreview(BlockState state, BlockPos pos, List<FramedCamo> camos) {
        if (camos.isEmpty() || !(state.getBlock() instanceof EntityBlock entityBlock)) {
            return null;
        }
        try {
            BlockEntity be = entityBlock.newBlockEntity(pos, state);
            if (be != null) {
                FramedCamos.preview(be, camos);
            }
            return be;
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static void render(PoseStack poseStack, MultiBufferSource.BufferSource buffers, GuiStructureLevel blocks) {
        if (blocks.isEmpty()) {
            return;
        }
        for (var entry : blocks.blocks().entrySet()) {
            BlockPos pos = entry.getKey();
            poseStack.pushPose();
            poseStack.translate(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
            poseStack.scale(0.98F, 0.98F, 0.98F);
            poseStack.translate(-0.5D, -0.5D, -0.5D);
            BlockModels.draw(poseStack, buffers, blocks, pos, entry.getValue(), ALPHA);
            poseStack.popPose();
        }
        buffers.endBatch(RenderTypes.translucentMovingBlock());
    }
}
