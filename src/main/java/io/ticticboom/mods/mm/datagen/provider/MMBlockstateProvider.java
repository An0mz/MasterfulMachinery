package io.ticticboom.mods.mm.datagen.provider;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.ticticboom.mods.mm.Ref;
import io.ticticboom.mods.mm.controller.IControllerBlock;
import io.ticticboom.mods.mm.extra.IExtraBlock;
import io.ticticboom.mods.mm.port.IPortBlock;
import io.ticticboom.mods.mm.setup.MMRegisters;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.stream.Collectors;

public class MMBlockstateProvider implements DataProvider {
    private static final String CUBE = "minecraft:block/block";

    private final PackOutput.PathProvider modelPaths;
    private final PackOutput.PathProvider statePaths;
    private final Map<Identifier, JsonObject> models = new LinkedHashMap<>();
    private final Map<Identifier, JsonObject> states = new LinkedHashMap<>();

    public MMBlockstateProvider(DataGenerator generator) {
        var output = generator.getPackOutput();
        this.modelPaths = output.createPathProvider(PackOutput.Target.RESOURCE_PACK, "models");
        this.statePaths = output.createPathProvider(PackOutput.Target.RESOURCE_PACK, "blockstates");
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        models.clear();
        states.clear();
        for (var entry : MMRegisters.BLOCKS.getEntries()) {
            Block block = entry.get();
            if (block instanceof IControllerBlock controllerPart) {
                controllerPart.generateModel(this);
            }
            if (block instanceof IPortBlock portBlock) {
                portBlock.generateModel(this);
            }
            if (block instanceof IExtraBlock eb) {
                eb.generateModel(this);
            }
        }
        var writes = new ArrayList<CompletableFuture<?>>();
        models.forEach((id, json) -> writes.add(DataProvider.saveStable(cache, json, modelPaths.json(id))));
        states.forEach((id, json) -> writes.add(DataProvider.saveStable(cache, json, statePaths.json(id))));
        return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new));
    }

    @Override
    public String getName() {
        return "MM Block Models";
    }

    public Identifier dynamicBlockNorthOverlay(Identifier loc, Identifier baseTexture, Identifier overlayTexture) {
        return new LayeredModel(overlayTexture)
                .layer("base", baseTexture, false, -1, Direction.values())
                .layer("overlay", overlayTexture, true, -1, Direction.NORTH)
                .save(loc);
    }

    public Identifier controllerModel(Identifier loc, Identifier baseTexture, Identifier frameTexture, Identifier screenTexture) {
        return new LayeredModel(frameTexture)
                .layer("base", baseTexture, false, -1, Direction.values())
                .layer("overlay", frameTexture, true, -1, Direction.NORTH)
                .layer("screen", screenTexture, true, 0, Direction.NORTH)
                .save(loc);
    }

    public Identifier dynamicBlock(Identifier loc, Identifier baseTexture, Identifier overlayTexture) {
        return new LayeredModel(overlayTexture)
                .layer("base", baseTexture, false, -1, Direction.values())
                .layer("overlay", overlayTexture, true, -1, Direction.values())
                .save(loc);
    }

    public void connectedBlock(Block block, Identifier overlayTexture) {
        var id = BuiltInRegistries.BLOCK.getKey(block);
        dynamicBlock(id, Ref.id("block/base_block_ctm0"), overlayTexture);
        var tiles = new JsonArray();
        for (int i = 0; i < 5; i++) {
            tiles.add(Ref.id("block/base_block_ctm" + i).toString());
        }
        var model = new JsonObject();
        model.addProperty("type", Ref.id("connected").toString());
        model.add("tiles", tiles);
        model.addProperty("overlay", overlayTexture.toString());
        var variants = new JsonObject();
        variants.add("", model);
        saveVariants(block, variants);
    }

    public Identifier customBlock(Identifier loc, Identifier model) {
        var json = new JsonObject();
        json.addProperty("parent", model.toString());
        return saveModel(loc, json);
    }

    public void simpleBlock(Block block, Identifier model) {
        var variants = new JsonObject();
        variants.add("", new Placement(model, 0).toJson());
        saveVariants(block, variants);
    }

    public void stateModels(Block block, Function<BlockState, Placement> placements) {
        var variants = new JsonObject();
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            variants.add(variantKey(state), placements.apply(state).toJson());
        }
        saveVariants(block, variants);
    }

    private void saveVariants(Block block, JsonObject variants) {
        var json = new JsonObject();
        json.add("variants", variants);
        states.put(BuiltInRegistries.BLOCK.getKey(block), json);
    }

    private Identifier saveModel(Identifier loc, JsonObject json) {
        var id = loc.withPrefix("block/");
        models.put(id, json);
        return id;
    }

    private static String variantKey(BlockState state) {
        return state.getProperties().stream().map(property -> property.getName() + "=" + valueName(state, property)).collect(Collectors.joining(","));
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    public record Placement(Identifier model, int rotationY) {
        private JsonObject toJson() {
            var json = new JsonObject();
            json.addProperty("model", model.toString());
            int turn = Math.floorMod(rotationY, 360);
            if (turn != 0) {
                json.addProperty("y", turn);
            }
            return json;
        }
    }

    private class LayeredModel {
        private final JsonObject textures = new JsonObject();
        private final JsonArray elements = new JsonArray();

        private LayeredModel(Identifier particle) {
            textures.addProperty("particle", particle.toString());
        }

        private LayeredModel layer(String name, Identifier texture, boolean translucent, int tint, Direction... sides) {
            if (translucent) {
                var material = new JsonObject();
                material.addProperty("sprite", texture.toString());
                material.addProperty("force_translucent", true);
                textures.add(name, material);
            } else {
                textures.addProperty(name, texture.toString());
            }
            var faces = new JsonObject();
            for (Direction side : sides) {
                var face = new JsonObject();
                face.add("uv", numbers(0, 0, 16, 16));
                face.addProperty("texture", "#" + name);
                face.addProperty("cullface", side.getSerializedName());
                if (tint >= 0) {
                    face.addProperty("tintindex", tint);
                }
                faces.add(side.getSerializedName(), face);
            }
            var element = new JsonObject();
            element.add("from", numbers(0, 0, 0));
            element.add("to", numbers(16, 16, 16));
            element.add("faces", faces);
            elements.add(element);
            return this;
        }

        private Identifier save(Identifier loc) {
            var json = new JsonObject();
            json.addProperty("parent", CUBE);
            json.add("textures", textures);
            json.add("elements", elements);
            return saveModel(loc, json);
        }
    }

    private static JsonArray numbers(int... values) {
        var array = new JsonArray();
        for (int value : values) {
            array.add(value);
        }
        return array;
    }
}
