package io.ticticboom.mods.mm.event;

import io.ticticboom.mods.mm.Ref;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.DefaultDataComponentsBoundEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@EventBusSubscriber(modid = Ref.ID)
public final class ReloadWork {
    private static final Map<Identifier, Runnable> PENDING = new LinkedHashMap<>();

    private ReloadWork() {
    }

    public static synchronized void whenItemsReady(Identifier id, Runnable work) {
        PENDING.remove(id);
        PENDING.put(id, work);
    }

    @SubscribeEvent
    public static void onItemsReady(DefaultDataComponentsBoundEvent event) {
        if (event.getUpdateCause() != DefaultDataComponentsBoundEvent.UpdateCause.SERVER_DATA_LOAD) {
            return;
        }
        List<Runnable> work;
        synchronized (ReloadWork.class) {
            work = new ArrayList<>(PENDING.values());
            PENDING.clear();
        }
        work.forEach(Runnable::run);
    }
}
