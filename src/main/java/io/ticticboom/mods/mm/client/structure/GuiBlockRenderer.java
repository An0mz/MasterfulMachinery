package io.ticticboom.mods.mm.client.structure;

import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import io.ticticboom.mods.mm.piece.modifier.StructurePieceModifier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.CommonColors;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;

import java.util.List;

public class GuiBlockRenderer {
    private final Block block;
    private BlockEntityRenderer<BlockEntity, BlockEntityRenderState> ber;
    private boolean berBroken;
    private BlockEntity be;
    private BlockState state;
    private final List<StructurePieceModifier> modifiers;
    private final BlockState fixedState;
    private static final CameraRenderState CAMERA = new CameraRenderState();
    private BlockPos pos;

    public GuiBlockRenderer(Block block, List<StructurePieceModifier> modifiers) {
        this.block = block;
        this.modifiers = modifiers;
        this.fixedState = null;
    }

    public GuiBlockRenderer(BlockState state) {
        this.block = state.getBlock();
        this.modifiers = List.of();
        this.fixedState = state;
    }

    public void setupAt(BlockPos pos) {
        this.pos = pos;
        state = fixedState != null ? fixedState : block.defaultBlockState();
        if (block instanceof EntityBlock eb) {
            be = eb.newBlockEntity(pos, state);
            ber = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(be);
        }
        for (StructurePieceModifier mod : modifiers) {
            state = mod.modifyBlockState(state, be, pos);
            if (be != null) {
                be = mod.modifyBlockEntity(state, be, pos);
            }
        }
    }


    private boolean modelBroken = false;

    public void render(PoseStack pose, MultiBufferSource buffers, BlockAndTintGetter world) {
        if (modelBroken) {
            return;
        }
        pose.pushPose();
        pose.translate(pos.getX(), pos.getY(), pos.getZ());
        try {
            BlockModels.draw(pose, buffers, world, pos, state);
        } catch (RuntimeException e) {
            modelBroken = true;
        }
        pose.popPose();
    }

    public void submitBlockEntity(PoseStack pose, SubmitNodeCollector collector) {
        if (ber == null || berBroken) {
            return;
        }
        pose.pushPose();
        pose.translate(pos.getX(), pos.getY(), pos.getZ());
        try {
            var renderState = ber.createRenderState();
            ber.extractRenderState(be, renderState, 1.f, Vec3.ZERO, null);
            renderState.lightCoords = LightCoordsUtil.FULL_BRIGHT;
            ber.submit(renderState, pose, collector, CAMERA);
        } catch (RuntimeException e) {
            berBroken = true;
        }
        pose.popPose();
    }

    public BlockState getState() {
        return state;
    }

    @Nullable
    public BlockEntity getBlockEntity() {
        return be;
    }

    public boolean isOpaqueCube() {
        return ber == null && state != null && state.isSolidRender();
    }
}
