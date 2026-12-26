package io.ticticboom.mods.mm.datagen.provider;

import io.ticticboom.mods.mm.controller.machine.register.MachineControllerBlock;
import net.minecraft.world.item.BlockItem;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.ticticboom.mods.mm.Ref;
import io.ticticboom.mods.mm.controller.IControllerPart;
import io.ticticboom.mods.mm.extra.IExtraBlockPart;
import io.ticticboom.mods.mm.port.IPortPart;
import io.ticticboom.mods.mm.setup.MMRegisters;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;

public class MMItemDefinitionProvider implements DataProvider {
    private final PackOutput.PathProvider paths;

    public MMItemDefinitionProvider(DataGenerator generator) {
        this.paths = generator.getPackOutput().createPathProvider(PackOutput.Target.RESOURCE_PACK, "items");
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        var writes = new ArrayList<CompletableFuture<?>>();
        for (var entry : MMRegisters.ITEMS.getEntries()) {
            var item = entry.get();
            if (item instanceof IControllerPart controllerPart) {
                writes.add(save(cache, controllerPart.getModel().id(), item instanceof BlockItem block && block.getBlock() instanceof MachineControllerBlock));
            } else if (item instanceof IPortPart portPart) {
                writes.add(save(cache, portPart.getModel().id(), false));
            } else if (item instanceof IExtraBlockPart extra) {
                writes.add(save(cache, extra.getModel().id(), false));
            }
        }
        return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new));
    }

    private CompletableFuture<?> save(CachedOutput cache, String id, boolean screenTint) {
        var model = new JsonObject();
        model.addProperty("type", "minecraft:model");
        model.addProperty("model", Ref.id("block/" + id).toString());
        if (screenTint) {
            var tint = new JsonObject();
            tint.addProperty("type", Ref.id("controller_screen").toString());
            var tints = new JsonArray();
            tints.add(tint);
            model.add("tints", tints);
        }
        var json = new JsonObject();
        json.add("model", model);
        return DataProvider.saveStable(cache, json, paths.json(Ref.id(id)));
    }

    @Override
    public String getName() {
        return "MM Item Definitions";
    }
}
