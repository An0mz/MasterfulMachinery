package io.ticticboom.mods.mm.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.ticticboom.mods.mm.Ref;
import io.ticticboom.mods.mm.client.event.ControllerColorEvents;
import io.ticticboom.mods.mm.port.common.AbstractPortBlockEntity;
import io.ticticboom.mods.mm.config.MMConfigSetup;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class PortStatusLightRenderer implements BlockEntityRenderer<BlockEntity, PortStatusLightRenderer.State> {
    private static final Identifier TEXTURE = Ref.id("textures/block/base_ports/port_light.png");
    private static final RenderType TYPE = RenderTypes.entityCutout(TEXTURE);
    private static final float OUT = 0.002f;
    private static final float[][] UV = {{0, 1}, {1, 1}, {1, 0}, {0, 0}};
    private static final Direction[] FACES = Direction.values();
    private static final float[][][] CORNERS = new float[6][][];

    static {
        for (Direction face : FACES) {
            CORNERS[face.ordinal()] = switch (face) {
                case NORTH -> new float[][]{{1, 0, -OUT}, {0, 0, -OUT}, {0, 1, -OUT}, {1, 1, -OUT}};
                case SOUTH -> new float[][]{{0, 0, 1 + OUT}, {1, 0, 1 + OUT}, {1, 1, 1 + OUT}, {0, 1, 1 + OUT}};
                case WEST -> new float[][]{{-OUT, 0, 0}, {-OUT, 0, 1}, {-OUT, 1, 1}, {-OUT, 1, 0}};
                case EAST -> new float[][]{{1 + OUT, 0, 1}, {1 + OUT, 0, 0}, {1 + OUT, 1, 0}, {1 + OUT, 1, 1}};
                case DOWN -> new float[][]{{0, -OUT, 1}, {0, -OUT, 0}, {1, -OUT, 0}, {1, -OUT, 1}};
                case UP -> new float[][]{{0, 1 + OUT, 0}, {0, 1 + OUT, 1}, {1, 1 + OUT, 1}, {1, 1 + OUT, 0}};
            };
        }
    }

    public static class State extends BlockEntityRenderState {
        private int faces;
        private int color;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(BlockEntity be, State state, float partialTicks, Vec3 cameraPosition,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, cameraPosition, breakProgress);
        state.faces = 0;
        if (!(be instanceof AbstractPortBlockEntity port) || !MMConfigSetup.CLIENT.portStatusLight.get()) {
            return;
        }
        var machineState = port.getMachineState();
        int own = port.getMachineColor(machineState);
        state.color = 0xFF000000 | (own >= 0 ? own : ControllerColorEvents.configColor(machineState));
        var level = be.getLevel();
        var pos = be.getBlockPos();
        for (Direction face : FACES) {
            if (level == null || Block.shouldRenderFace(level, pos, be.getBlockState(), level.getBlockState(pos.relative(face)), face)) {
                state.faces |= 1 << face.ordinal();
            }
        }
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.faces != 0) {
            collector.submitCustomGeometry(pose, TYPE, (last, vc) -> draw(state, last, vc));
        }
    }

    private static void draw(State state, PoseStack.Pose last, VertexConsumer vc) {
        for (Direction face : FACES) {
            if ((state.faces & 1 << face.ordinal()) == 0) {
                continue;
            }
            float[][] corners = CORNERS[face.ordinal()];
            for (int i = 0; i < 4; i++) {
                vc.addVertex(last, corners[i][0], corners[i][1], corners[i][2])
                        .setColor(state.color)
                        .setUv(UV[i][0], UV[i][1])
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(LightCoordsUtil.FULL_BRIGHT)
                        .setNormal(last, face.getStepX(), face.getStepY(), face.getStepZ());
            }
        }
    }
}
