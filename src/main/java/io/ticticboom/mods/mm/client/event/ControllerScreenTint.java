package io.ticticboom.mods.mm.client.event;

import com.mojang.serialization.MapCodec;
import io.ticticboom.mods.mm.Ref;
import io.ticticboom.mods.mm.controller.machine.register.ControllerState;
import io.ticticboom.mods.mm.controller.machine.register.MachineControllerBlock;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

public final class ControllerScreenTint implements BlockTintSource, ItemTintSource {
    public static final Identifier ID = Ref.id("controller_screen");
    public static final ControllerScreenTint INSTANCE = new ControllerScreenTint();
    public static final MapCodec<ControllerScreenTint> CODEC = MapCodec.unit(INSTANCE);

    private ControllerScreenTint() {
    }

    @Override
    public int color(BlockState state) {
        return color(state, ControllerState.IDLE);
    }

    @Override
    public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
        return color(state, state.hasProperty(ControllerState.PROPERTY) ? state.getValue(ControllerState.PROPERTY) : ControllerState.IDLE);
    }

    @Override
    public Set<Property<?>> relevantProperties() {
        return Set.of(ControllerState.PROPERTY);
    }

    @Override
    public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner) {
        return stack.getItem() instanceof BlockItem item ? color(item.getBlock().defaultBlockState()) : -1;
    }

    @Override
    public MapCodec<ControllerScreenTint> type() {
        return CODEC;
    }

    private static int color(BlockState state, ControllerState machineState) {
        return state.getBlock() instanceof MachineControllerBlock block
                ? 0xFF000000 | ControllerColorEvents.screenColor(block, machineState) : -1;
    }
}
