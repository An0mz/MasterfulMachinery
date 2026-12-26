package io.ticticboom.mods.mm.compat.geckolib;

import com.geckolib.cache.GeckoLibResources;
import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.GeoModel;
import com.geckolib.renderer.base.GeoRenderState;
import io.ticticboom.mods.mm.client.geo.GeoModelConfig;
import net.minecraft.resources.Identifier;

public class MachineGeoModel extends GeoModel<MachineGeoAnimatable> {
    private static final DataTicket<GeoModelConfig> CONFIG = DataTicket.create("mm_config", GeoModelConfig.class);

    public static Identifier resource(Identifier file) {
        Identifier id = GeckoLibResources.stripPrefixAndSuffix(file);
        String path = id.getPath();
        for (String folder : new String[]{"geo/", "animations/"}) {
            if (path.startsWith(folder)) {
                return id.withPath(path.substring(folder.length()));
            }
        }
        return id;
    }

    @Override
    public void addAdditionalStateData(MachineGeoAnimatable animatable, Object relatedObject, GeoRenderState state) {
        state.addGeckolibData(CONFIG, animatable.config());
    }

    @Override
    public Identifier getModelResource(GeoRenderState state) {
        return resource(state.getGeckolibData(CONFIG).model());
    }

    @Override
    public Identifier getTextureResource(GeoRenderState state) {
        return state.getGeckolibData(CONFIG).texture();
    }

    @Override
    public Identifier getAnimationResource(MachineGeoAnimatable animatable) {
        Identifier animations = animatable.config().animations();
        return resource(animations != null ? animations : animatable.config().model());
    }
}
