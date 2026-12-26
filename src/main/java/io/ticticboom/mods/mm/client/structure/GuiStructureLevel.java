package io.ticticboom.mods.mm.client.structure;

import io.ticticboom.mods.mm.compat.framedblocks.FramedCamos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public class GuiStructureLevel implements BlockAndTintGetter {
    private static final CardinalLighting FLAT = new CardinalLighting(1, 1, 1, 1, 1, 1);

    private final Map<BlockPos, BlockState> states = new LinkedHashMap<>();
    private final Map<BlockPos, BlockEntity> blockEntities = new HashMap<>();
    private final Map<BlockPos, ModelData> modelData = new HashMap<>();

    public void clear() {
        states.clear();
        blockEntities.clear();
        modelData.clear();
    }

    public void put(BlockPos pos, BlockState state, @Nullable BlockEntity be) {
        states.put(pos, state);
        if (be != null) {
            blockEntities.put(pos, be);
        }
    }

    public boolean isEmpty() {
        return states.isEmpty();
    }

    public Map<BlockPos, BlockState> blocks() {
        return states;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return states.getOrDefault(pos, Blocks.AIR.defaultBlockState());
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    @Nullable
    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        return blockEntities.get(pos);
    }

    @Override
    public ModelData getModelData(BlockPos pos) {
        BlockEntity be = blockEntities.get(pos);
        if (be == null) {
            return ModelData.EMPTY;
        }
        ModelData known = modelData.get(pos);
        if (known == null) {
            try {
                known = FramedCamos.previewData(be, Minecraft.getInstance().level);
            } catch (RuntimeException e) {
                known = ModelData.EMPTY;
            }
            modelData.put(pos.immutable(), known);
        }
        return known;
    }

    @Override
    public CardinalLighting cardinalLighting() {
        return FLAT;
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return LevelLightEngine.EMPTY;
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver resolver) {
        var level = Minecraft.getInstance().level;
        return level != null ? level.getBlockTint(BlockPos.ZERO, resolver) : -1;
    }

    @Override
    public int getHeight() {
        return 4096;
    }

    @Override
    public int getMinY() {
        return -2048;
    }
}
