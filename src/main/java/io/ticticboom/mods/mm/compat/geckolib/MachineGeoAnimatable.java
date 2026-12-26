package io.ticticboom.mods.mm.compat.geckolib;

import io.ticticboom.mods.mm.client.geo.GeoModelConfig;
import io.ticticboom.mods.mm.controller.machine.register.ControllerState;
import org.jetbrains.annotations.Nullable;
import com.geckolib.animatable.GeoAnimatable;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.object.PlayState;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;

public class MachineGeoAnimatable implements GeoAnimatable {
    private static final int TRANSITION_TICKS = 5;

    private final GeoModelConfig config;
    @Nullable
    private final RawAnimation idle;
    @Nullable
    private final RawAnimation working;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private ControllerState state = ControllerState.IDLE;
    private boolean animated = true;

    public MachineGeoAnimatable(GeoModelConfig config, @Nullable String idleName, @Nullable String workingName) {
        this.config = config;
        this.idle = idleName == null ? null : RawAnimation.begin().thenLoop(idleName);
        this.working = workingName == null ? null : RawAnimation.begin().thenLoop(workingName);
    }

    public GeoModelConfig config() {
        return config;
    }

    public void setState(ControllerState state) {
        this.state = state;
    }

    public void setAnimated(boolean animated) {
        this.animated = animated;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        if (idle == null && working == null) {
            return;
        }
        controllers.add(new AnimationController<>("machine", TRANSITION_TICKS, animState -> {
            RawAnimation animation = !animated ? null : state == ControllerState.WORKING ? working : idle;
            return animation == null ? PlayState.STOP : animState.setAndContinue(animation);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
