package io.ticticboom.mods.mm.client.structure;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import io.ticticboom.mods.mm.Ref;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

@EventBusSubscriber(modid = Ref.ID, value = Dist.CLIENT)
public class StructurePreviewRenderer extends PictureInPictureRenderer<StructurePreviewState> {
    private static final int NEARLY_CLEAR = 0x01000000;
    private static final Vector3f FLAT_LIGHT_0 = new Vector3f(3.0f, 3.3f, 3.7f);
    private static final Vector3f FLAT_LIGHT_1 = new Vector3f(-3.0f, -3.3f, -3.7f);

    private final ProjectionMatrixBuffer projection = new ProjectionMatrixBuffer("MM structure preview");
    private final GpuBuffer lights;

    public StructurePreviewRenderer(MultiBufferSource.BufferSource bufferSource) {
        super(bufferSource);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, Lighting.UBO_SIZE).putVec3(FLAT_LIGHT_0).putVec3(FLAT_LIGHT_1).get();
            lights = RenderSystem.getDevice().createBuffer(() -> "MM structure preview lights", GpuBuffer.USAGE_UNIFORM, data);
        }
    }

    @SubscribeEvent
    public static void onRegister(RegisterPictureInPictureRenderersEvent event) {
        event.register(StructurePreviewState.class, StructurePreviewRenderer::new);
    }

    @Override
    public Class<StructurePreviewState> getRenderStateClass() {
        return StructurePreviewState.class;
    }

    @Override
    protected void renderToTexture(StructurePreviewState state, PoseStack ignored) {
        RenderSystem.getDevice().createCommandEncoder().clearColorTexture(RenderSystem.outputColorTextureOverride.texture(), NEARLY_CLEAR);
        var turn = new Matrix4f(state.view()).setTranslation(0, 0, 0);
        var offset = new Matrix4f(turn).invert().transformPosition(state.view().getTranslation(new Vector3f()));
        var pose = new PoseStack();
        pose.translate(offset.x, offset.y, offset.z);
        pose.mulPose(state.model());

        var oldLights = RenderSystem.getShaderLights();
        var modelView = RenderSystem.getModelViewStack();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(projection.getBuffer(state.projection()), ProjectionType.PERSPECTIVE);
        RenderSystem.setShaderLights(lights.slice());
        modelView.pushMatrix();
        modelView.set(turn);
        try {
            state.renderer().draw(pose, this.bufferSource, new Matrix4f(state.view()).mul(state.model()));
            this.bufferSource.endBatch();
        } finally {
            modelView.popMatrix();
            RenderSystem.restoreProjectionMatrix();
            if (oldLights != null) {
                RenderSystem.setShaderLights(oldLights);
            }
        }
    }

    @Override
    protected String getTextureLabel() {
        return "mm structure preview";
    }

    @Override
    public void close() {
        super.close();
        projection.close();
        lights.close();
    }
}
