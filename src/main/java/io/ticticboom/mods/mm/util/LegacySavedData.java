package io.ticticboom.mods.mm.util;

import io.ticticboom.mods.mm.Ref;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Function;

public final class LegacySavedData {
    private LegacySavedData() {
    }

    public static <T extends SavedData> T getOrImport(MinecraftServer server, SavedDataType<T> type, String legacyName, Function<CompoundTag, T> load) {
        var storage = server.overworld().getDataStorage();
        T data = storage.get(type);
        if (data != null) {
            return data;
        }
        Path file = server.getWorldPath(LevelResource.DATA).resolve(legacyName + ".dat");
        if (Files.exists(file)) {
            try {
                data = load.apply(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("data"));
                storage.set(type, data);
                return data;
            } catch (Exception e) {
                Ref.LOG.error("Could not import {}", file, e);
            }
        }
        return storage.computeIfAbsent(type);
    }
}
