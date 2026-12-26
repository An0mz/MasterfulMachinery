package io.ticticboom.mods.mm.compat.geckolib;

import com.geckolib.cache.GeckoLibResources;
import com.geckolib.cache.animation.BakedAnimations;
import com.geckolib.renderer.GeoObjectRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import io.ticticboom.mods.mm.Ref;
import io.ticticboom.mods.mm.client.geo.GeoBridge;
import io.ticticboom.mods.mm.client.geo.GeoModelConfig;
import io.ticticboom.mods.mm.controller.machine.register.ControllerState;
import io.ticticboom.mods.mm.controller.machine.register.MachineControllerBlockEntity;
import io.ticticboom.mods.mm.controller.machine.register.ModelDisplay;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

public class GeckoLibCompat implements GeoBridge {
    private final GeoObjectRenderer<MachineGeoAnimatable, Void, GeoRenderState> renderer = new GeoObjectRenderer<>(new MachineGeoModel());
    private final Set<GeoModelConfig> broken = Collections.newSetFromMap(new IdentityHashMap<>());

    @Override
    public void submit(MachineControllerBlockEntity be, GeoModelConfig config, ControllerState state, PoseStack pose,
                       SubmitNodeCollector collector, CameraRenderState camera, int light, float partialTick) {
        if (broken.contains(config)) {
            return;
        }
        MachineGeoAnimatable animatable = animatableFor(be, config);
        if (animatable == null) {
            return;
        }
        animatable.setState(state);
        animatable.setAnimated(be.getModelDisplay() == ModelDisplay.ON);
        PoseStack local = new PoseStack();
        local.last().set(pose.last());
        try {
            renderer.performRenderPass(animatable, null, local, collector, camera, light, partialTick);
        } catch (RuntimeException e) {
            fail(config, "GeckoLib failed to draw it: " + e);
        }
    }

    @Nullable
    private MachineGeoAnimatable animatableFor(MachineControllerBlockEntity be, GeoModelConfig config) {
        if (be.getGeoAnimatable() instanceof MachineGeoAnimatable current && current.config() == config) {
            return current;
        }
        if (!GeckoLibResources.getBakedModels().cache().containsKey(MachineGeoModel.resource(config.model()))) {
            fail(config, "model " + config.model() + " not found (assets/<ns>/geckolib/models/...)");
            return null;
        }
        String idle = null;
        String working = null;
        if (config.animations() != null) {
            BakedAnimations animations = GeckoLibResources.getBakedAnimations().cache().get(MachineGeoModel.resource(config.animations()));
            if (animations == null) {
                Ref.LOG.warn("geoModel {}: animations {} not found (assets/<ns>/geckolib/animations/...), the model stands still",
                        config.model(), config.animations());
            } else {
                idle = known(config, animations, config.idle());
                working = known(config, animations, config.working());
            }
        }
        var animatable = new MachineGeoAnimatable(config, idle, working);
        be.setGeoAnimatable(animatable);
        return animatable;
    }

    @Nullable
    private static String known(GeoModelConfig config, BakedAnimations animations, @Nullable String name) {
        if (name != null && !animations.animations().containsKey(name)) {
            Ref.LOG.warn("geoModel {}: no animation '{}' in {}", config.model(), name, config.animations());
            return null;
        }
        return name;
    }

    private void fail(GeoModelConfig config, String why) {
        if (broken.add(config)) {
            Ref.LOG.warn("Not drawing geoModel {}: {}", config.model(), why);
        }
    }
}
