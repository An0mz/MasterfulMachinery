package io.ticticboom.mods.mm.client.fx;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.ticticboom.mods.mm.Ref;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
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
        return ctx.buffers == BUFFERS && !Minecraft.useShaderTransparency();
    }

    static VertexConsumer depth(RenderType type) {
        if (!DEPTH_FIXED.containsKey(type)) {
            DEPTH_FIXED.put(type, new ByteBufferBuilder(type.bufferSize()));
        }
        depthUsed = true;
        return DEPTH_SOURCE.getBuffer(type);
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES && used) {
            used = false;
            long start = System.nanoTime();
            SOURCE.endBatch();
            FxStats.nanos += System.nanoTime() - start;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES && depthUsed) {
            depthUsed = false;
            long start = System.nanoTime();
            DEPTH_SOURCE.endBatch();
            FxStats.nanos += System.nanoTime() - start;
        }
    }
}
