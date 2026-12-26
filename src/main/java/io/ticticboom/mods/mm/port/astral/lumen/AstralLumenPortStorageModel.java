package io.ticticboom.mods.mm.port.astral.lumen;

import io.ticticboom.mods.mm.port.IPortStorageModel;
import net.minecraft.resources.Identifier;

import java.util.List;

public record AstralLumenPortStorageModel(
        int capacity,
        List<Identifier> filter
) implements IPortStorageModel {
}
