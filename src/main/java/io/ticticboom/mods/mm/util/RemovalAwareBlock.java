package io.ticticboom.mods.mm.util;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public interface RemovalAwareBlock {
    void beforeRemoved(BlockState state, ServerLevel level, BlockPos pos);

    static void notify(@Nullable Level level, BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel serverLevel && state.getBlock() instanceof RemovalAwareBlock block) {
            block.beforeRemoved(state, serverLevel, pos);
        }
    }
}
