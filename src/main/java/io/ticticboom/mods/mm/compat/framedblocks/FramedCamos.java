package io.ticticboom.mods.mm.compat.framedblocks;

import io.ticticboom.mods.mm.builder.FramedCamo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class FramedCamos {
    private static Boolean loaded;

    private FramedCamos() {
    }

    public static boolean loaded() {
        if (loaded == null) {
            loaded = ModList.get().isLoaded("framedblocks");
        }
        return loaded;
    }

    public static boolean bare(Level level, BlockPos pos, FramedCamo camo) {
        return loaded() && FramedBlocksCamoApplier.bare(level, pos, camo.secondary());
    }

    public static boolean matches(Level level, BlockPos pos, FramedCamo camo) {
        return loaded() && FramedBlocksCamoApplier.camoBlock(level, pos, camo.secondary()) == camo.block();
    }

    public static @Nullable Block camoBlock(Level level, BlockPos pos, boolean secondary) {
        return loaded() ? FramedBlocksCamoApplier.camoBlock(level, pos, secondary) : null;
    }

    public static void preview(BlockEntity be, List<FramedCamo> camos) {
        if (loaded()) {
            FramedBlocksCamoApplier.preview(be, camos);
        }
    }

    public static ModelData previewData(BlockEntity be, @Nullable Level level) {
        return level != null && loaded() ? FramedBlocksCamoApplier.previewData(be, level) : be.getModelData();
    }

    public static boolean apply(Level level, BlockPos pos, Player player, ItemStack stack, FramedCamo camo) {
        return loaded() && FramedBlocksCamoApplier.apply(level, pos, player, stack, camo.secondary());
    }
}
