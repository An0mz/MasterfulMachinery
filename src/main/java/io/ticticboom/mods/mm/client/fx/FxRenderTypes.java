package io.ticticboom.mods.mm.client.fx;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.ticticboom.mods.mm.Ref;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@EventBusSubscriber(modid = Ref.ID, value = Dist.CLIENT)
public final class FxRenderTypes {
    private static final BlendFunction ADD = new BlendFunction(SourceFactor.ONE, DestFactor.ONE, SourceFactor.ZERO, DestFactor.ONE);
    private static final DepthStencilState READ_DEPTH = new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false);

    private static final RenderPipeline ADDITIVE = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withLocation(Ref.id("pipeline/fx_additive"))
            .withVertexShader("core/entity")
            .withFragmentShader(Ref.id("core/fx_additive"))
            .withShaderDefine("EMISSIVE")
            .withShaderDefine("NO_OVERLAY")
            .withShaderDefine("NO_CARDINAL_LIGHTING")
            .withSampler("Sampler0")
            .withColorTargetState(new ColorTargetState(ADD))
            .withVertexFormat(DefaultVertexFormat.ENTITY, VertexFormat.Mode.QUADS)
            .withDepthStencilState(READ_DEPTH)
            .build();
    private static final RenderPipeline SOFT = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
            .withLocation(Ref.id("pipeline/fx_soft"))
            .withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withShaderDefine("PER_FACE_LIGHTING")
            .withSampler("Sampler1")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .withDepthStencilState(READ_DEPTH)
            .build();

    private static final RenderPipeline ADDITIVE_DEPTH = depth("fx_additive_depth").withShaderDefine("ADDITIVE").build();
    private static final RenderPipeline TRANSLUCENT_DEPTH = depth("fx_translucent_depth").build();

    private static final Map<Identifier, RenderType> GLOWING = new HashMap<>();
    private static final Map<Identifier, RenderType> CULLED = new HashMap<>();
    private static final Map<Identifier, RenderType> SMOOTH = new HashMap<>();
    private static final Map<Identifier, RenderType> SMOOTH_GLOWING = new HashMap<>();
    private static final Map<Identifier, RenderType> DEPTH = new HashMap<>();
    private static final Map<Identifier, RenderType> GLOWING_DEPTH = new HashMap<>();

    private FxRenderTypes() {
    }

    private static RenderPipeline.Builder depth(String name) {
        return RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                .withLocation(Ref.id("pipeline/" + name))
                .withVertexShader("core/entity")
                .withFragmentShader(Ref.id("core/fx_depth"))
                .withShaderDefine("EMISSIVE")
                .withShaderDefine("NO_OVERLAY")
                .withShaderDefine("NO_CARDINAL_LIGHTING")
                .withSampler("Sampler0")
                .withColorTargetState(new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_NONE))
                .withVertexFormat(DefaultVertexFormat.ENTITY, VertexFormat.Mode.QUADS)
                .withCull(false)
                .withDepthStencilState(DepthStencilState.DEFAULT);
    }

    @SubscribeEvent
    public static void onRegisterPipelines(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(ADDITIVE);
        event.registerPipeline(SOFT);
        event.registerPipeline(ADDITIVE_DEPTH);
        event.registerPipeline(TRANSLUCENT_DEPTH);
    }

    public static RenderType additive(Identifier texture) {
        return GLOWING.computeIfAbsent(texture, t -> RenderType.create("mm_fx_additive",
                RenderSetup.builder(ADDITIVE).withTexture("Sampler0", t).createRenderSetup()));
    }

    public static RenderType depth(Identifier texture, boolean additive) {
        return (additive ? GLOWING_DEPTH : DEPTH).computeIfAbsent(texture, t -> RenderType.create("mm_fx_depth",
                RenderSetup.builder(additive ? ADDITIVE_DEPTH : TRANSLUCENT_DEPTH).withTexture("Sampler0", t).createRenderSetup()));
    }

    public static RenderType translucent(Identifier texture) {
        return RenderTypes.entityTranslucent(texture);
    }

    public static RenderType translucentCull(Identifier texture) {
        return CULLED.computeIfAbsent(texture, t -> RenderType.create("mm_fx_translucent_cull",
                RenderSetup.builder(RenderPipelines.ENTITY_TRANSLUCENT_CULL).withTexture("Sampler0", t)
                        .useLightmap().useOverlay().sortOnUpload().createRenderSetup()));
    }

    public static RenderType soft(Identifier texture, boolean additive) {
        if (additive) {
            return SMOOTH_GLOWING.computeIfAbsent(texture, t -> RenderType.create("mm_fx_soft_additive",
                    RenderSetup.builder(ADDITIVE)
                            .withTexture("Sampler0", t, () -> RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR))
                            .createRenderSetup()));
        }
        return SMOOTH.computeIfAbsent(texture, t -> RenderType.create("mm_fx_soft",
                RenderSetup.builder(SOFT)
                        .withTexture("Sampler0", t, () -> RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR))
                        .useLightmap().useOverlay().sortOnUpload().createRenderSetup()));
    }
}
