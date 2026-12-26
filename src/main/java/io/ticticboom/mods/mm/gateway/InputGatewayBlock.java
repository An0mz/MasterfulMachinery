package io.ticticboom.mods.mm.gateway;

import io.ticticboom.mods.mm.util.RemovalAwareBlock;
import com.mojang.serialization.MapCodec;
import io.ticticboom.mods.mm.util.BlockUtils;
import io.ticticboom.mods.mm.util.WorldUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;


public class InputGatewayBlock extends BaseEntityBlock implements RemovalAwareBlock {
    private static final MapCodec<InputGatewayBlock> CODEC = simpleCodec(properties -> new InputGatewayBlock());

    public InputGatewayBlock() {
        super(BlockUtils.createBlockProperties("input_gateway"));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new InputGatewayBlockEntity(pos, state);
    }

    @Override
    public void beforeRemoved(BlockState state, ServerLevel level, BlockPos pos) {
        WorldUtil.scheduleNearbyValidation(level, pos);
    }
}
