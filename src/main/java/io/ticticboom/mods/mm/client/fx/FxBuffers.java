package io.ticticboom.mods.mm.client.fx;

import io.ticticboom.mods.mm.controller.machine.register.MachineControllerBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import java.util.ArrayList;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.ticticboom.mods.mm.Ref;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.LinkedHashMap;

@EventBusSubscriber(modid = Ref.ID, value = Dist.CLIENT)
public final class FxBuffers {
    private static final LinkedHashMap<RenderType, ByteBufferBuilder> FIXED = new LinkedHashMap<>();
    private static final MultiBufferSource.BufferSource SOURCE = MultiBufferSource.immediateWithBuffers(FIXED, new ByteBufferBuilder(1536));
    private static final LinkedHashMap<RenderType, ByteBufferBuilder> DEPTH_FIXED = new LinkedHashMap<>();
    private static final MultiBufferSource.BufferSource DEPTH_SOURCE = MultiBufferSource.immediateWithBuffers(DEPTH_FIXED, new ByteBufferBuilder(1536));
    private static final List<MachineControllerBlockEntity> QUEUE = new ArrayList<>();
    private static float queuedTick;
    private static boolean used;
    private static boolean depthUsed;

    static final MultiBufferSource BUFFERS = FxBuffers::buffer;

    private FxBuffers() {
    }

    private static VertexConsumer buffer(RenderType type) {
        if (!FIXED.containsKey(type)) {
            FIXED.put(type, new ByteBufferBuilder(type.bufferSize()));
        }
        used = true;
        return SOURCE.getBuffer(type);
    }

    static boolean writesDepth(FxContext ctx) {
        return !ctx.fullBright && !Minecraft.useShaderTransparency();
    }

    static VertexConsumer depth(RenderType type) {
        if (!DEPTH_FIXED.containsKey(type)) {
            DEPTH_FIXED.put(type, new ByteBufferBuilder(type.bufferSize()));
        }
        depthUsed = true;
        return DEPTH_SOURCE.getBuffer(type);
    }

    public static void queue(MachineControllerBlockEntity be, float partialTick) {
        if (be.getLevel() == Minecraft.getInstance().level) {
            QUEUE.add(be);
            queuedTick = partialTick;
        }
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent.AfterTranslucentFeatures event) {
        if (QUEUE.isEmpty()) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
        for (int i = 0; i < QUEUE.size(); i++) {
            var be = QUEUE.get(i);
            BlockPos pos = be.getBlockPos();
            pose.pushPose();
            pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            FxRenderer.render(be, queuedTick, pose, BUFFERS);
            pose.popPose();
        }
        QUEUE.clear();
        if (used) {
            used = false;
            long start = System.nanoTime();
            SOURCE.endBatch();
            FxStats.nanos += System.nanoTime() - start;
        }
    }

    @SubscribeEvent
    public static void onLastStage(RenderLevelStageEvent.AfterTranslucentParticles event) {
        if (depthUsed) {
            depthUsed = false;
            long start = System.nanoTime();
            DEPTH_SOURCE.endBatch();
            FxStats.nanos += System.nanoTime() - start;
        }
    }
}
