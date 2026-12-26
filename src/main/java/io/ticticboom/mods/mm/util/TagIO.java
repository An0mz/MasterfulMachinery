package io.ticticboom.mods.mm.util;

import net.neoforged.neoforge.common.util.ValueIOSerializable;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

public final class TagIO {
    private static final MapCodec<CompoundTag> WHOLE_TAG = MapCodec.assumeMapUnsafe(CompoundTag.CODEC);

    private TagIO() {
    }

    public static void write(ValueOutput output, CompoundTag tag) {
        output.store(WHOLE_TAG, tag);
    }

    public static CompoundTag read(ValueInput input) {
        return input.read(WHOLE_TAG).orElseGet(CompoundTag::new);
    }

    public static HolderLookup.Provider registries(@Nullable Level level) {
        return level != null ? level.registryAccess() : RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    public static Tag saveItem(HolderLookup.Provider registries, ItemStack stack) {
        return encode(registries, ItemStack.OPTIONAL_CODEC, stack);
    }

    public static ItemStack loadItem(HolderLookup.Provider registries, @Nullable Tag tag) {
        return decode(registries, ItemStack.OPTIONAL_CODEC, tag, ItemStack.EMPTY);
    }

    public static Tag saveFluid(HolderLookup.Provider registries, FluidStack stack) {
        return encode(registries, FluidStack.OPTIONAL_CODEC, stack);
    }

    public static FluidStack loadFluid(HolderLookup.Provider registries, @Nullable Tag tag) {
        return decode(registries, FluidStack.OPTIONAL_CODEC, tag, FluidStack.EMPTY);
    }

    public static void save(CompoundTag tag, HolderLookup.Provider registries, ValueIOSerializable value) {
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        value.serialize(output);
        tag.merge(output.buildResult());
    }

    public static void load(CompoundTag tag, HolderLookup.Provider registries, ValueIOSerializable value) {
        value.deserialize(TagValueInput.create(ProblemReporter.DISCARDING, registries, tag));
    }

    public static CompoundTag saveStacks(ItemStackHandler handler, HolderLookup.Provider registries) {
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        handler.serialize(output);
        return output.buildResult();
    }

    public static void loadStacks(ItemStackHandler handler, CompoundTag tag, HolderLookup.Provider registries) {
        handler.deserialize(TagValueInput.create(ProblemReporter.DISCARDING, registries, tag));
    }

    @Nullable
    public static CompoundTag saveEntity(Entity entity) {
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.registryAccess());
        return entity.save(output) ? output.buildResult() : null;
    }

    public static String saveText(Component text, HolderLookup.Provider registries) {
        return ComponentSerialization.CODEC.encodeStart(registries.createSerializationContext(JsonOps.INSTANCE), text).getOrThrow().toString();
    }

    public static Component loadText(String json, HolderLookup.Provider registries) {
        try {
            return ComponentSerialization.CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE), JsonParser.parseString(json)).result().orElse(Component.empty());
        } catch (JsonParseException e) {
            return Component.empty();
        }
    }

    private static <T> Tag encode(HolderLookup.Provider registries, Codec<T> codec, T value) {
        return codec.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), value).getOrThrow();
    }

    private static <T> T decode(HolderLookup.Provider registries, Codec<T> codec, @Nullable Tag tag, T fallback) {
        return tag == null ? fallback : codec.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag).result().orElse(fallback);
    }
}
