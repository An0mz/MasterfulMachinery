package io.ticticboom.mods.mm.compat.jei.ingredient.essentia;

import net.minecraft.resources.Identifier;

public record EssentiaStack(
        Identifier aspect,
        int min,
        int max
) {
}
