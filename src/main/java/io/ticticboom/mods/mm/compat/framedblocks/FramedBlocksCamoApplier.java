package io.ticticboom.mods.mm.compat.framedblocks;

import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.minecraft.util.ProblemReporter;
import net.neoforged.neoforge.model.data.ModelData;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import io.ticticboom.mods.mm.builder.FramedCamo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import io.github.xfacthd.framedblocks.api.camo.block.SimpleBlockCamoContainer;
import io.github.xfacthd.framedblocks.api.camo.block.SimpleBlockCamoContainerFactory;

import java.util.List;
import io.github.xfacthd.framedblocks.api.block.blockentity.FramedBlockEntity;
import io.github.xfacthd.framedblocks.api.block.blockentity.FramedDoubleBlockEntity;
import io.github.xfacthd.framedblocks.api.camo.CamoContainer;
import io.github.xfacthd.framedblocks.api.camo.CamoContainerFactory;
import io.github.xfacthd.framedblocks.api.camo.CamoContainerHelper;

final class FramedBlocksCamoApplier {

    private FramedBlocksCamoApplier() {
    }

    static boolean bare(Level level, BlockPos pos, boolean secondary) {
        if (!(level.getBlockEntity(pos) instanceof FramedBlockEntity be)) {
            return false;
        }
        CamoContainer<?, ?> current;
        if (secondary) {
            current = be instanceof FramedDoubleBlockEntity doubled ? doubled.getCamoTwo() : null;
        } else {
            current = be.getCamo();
        }
        return current != null && current.isEmpty();
    }

    static @Nullable Block camoBlock(Level level, BlockPos pos, boolean secondary) {
        if (!(level.getBlockEntity(pos) instanceof FramedBlockEntity be)) {
            return null;
        }
        CamoContainer<?, ?> current;
        if (secondary) {
            current = be instanceof FramedDoubleBlockEntity doubled ? doubled.getCamoTwo() : null;
        } else {
            current = be.getCamo();
        }
        if (current == null || current.isEmpty()) {
            return null;
        }
        return current.getContent().getAsBlockState().getBlock();
    }

    static ModelData previewData(BlockEntity be, Level level) {
        if (!(be instanceof FramedBlockEntity framed) || framed.hasLevel()) {
            return be.getModelData();
        }
        framed.setLevel(level);
        try {
            return framed.getModelData(false, framed.getBlockState());
        } finally {
            framed.setLevel(null);
        }
    }

    static void preview(BlockEntity be, List<FramedCamo> camos) {
        if (!(be instanceof FramedBlockEntity framed)) {
            return;
        }
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        for (FramedCamo camo : camos) {
            if (!(CamoContainerHelper.findCamoFactory(new ItemStack(camo.block())) instanceof SimpleBlockCamoContainerFactory factory)) {
                continue;
            }
            var container = new SimpleBlockCamoContainer(camo.block().defaultBlockState(), factory);
            String key = camo.secondary() ? FramedDoubleBlockEntity.CAMO_TWO_NBT_KEY : FramedBlockEntity.CAMO_NBT_KEY;
            output.store(key, CamoContainerHelper.CODEC, container);
        }
        if (!output.isEmpty()) {
            framed.loadAdditional(TagValueInput.create(ProblemReporter.DISCARDING, registries, output.buildResult()));
        }
    }

    static boolean apply(Level level, BlockPos pos, Player player, ItemStack stack, boolean secondary) {
        if (!(level.getBlockEntity(pos) instanceof FramedBlockEntity be)) {
            return false;
        }
        CamoContainerFactory<?> factory = CamoContainerHelper.findCamoFactory(stack);
        if (factory == null) {
            return false;
        }
        CamoContainer<?, ?> camo = factory.applyCamo(level, pos, player, ItemAccess.forStack(stack));
        if (camo == null) {
            return false;
        }
        be.setCamo(camo, secondary);
        return true;
    }
}
