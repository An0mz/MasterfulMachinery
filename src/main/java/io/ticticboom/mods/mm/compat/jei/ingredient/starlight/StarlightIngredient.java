package io.ticticboom.mods.mm.compat.jei.ingredient.starlight;

import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

public record StarlightIngredient(
        @Nullable Identifier constellation,
        int min,
        int max
) {
}
