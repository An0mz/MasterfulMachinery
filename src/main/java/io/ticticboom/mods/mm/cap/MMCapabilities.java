package io.ticticboom.mods.mm.cap;

import io.ticticboom.mods.mm.gateway.InputGatewayBlockEntity;
import io.ticticboom.mods.mm.config.MMConfig;
import io.ticticboom.mods.mm.tool.ToolComponents;
import net.neoforged.neoforge.transfer.energy.ItemAccessEnergyHandler;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.level.Level;
import net.minecraft.core.BlockPos;
import java.util.function.Function;
import io.ticticboom.mods.mm.cap.transfer.EnergyTransferAdapter;
import io.ticticboom.mods.mm.cap.transfer.FluidTransferAdapter;
import io.ticticboom.mods.mm.cap.transfer.ItemTransferAdapter;
import io.ticticboom.mods.mm.Ref;
import io.ticticboom.mods.mm.controller.MMControllerRegistry;
import io.ticticboom.mods.mm.controller.single.register.SingleMachineBlockEntity;
import io.ticticboom.mods.mm.setup.MMRegisters;
import io.ticticboom.mods.mm.port.IPortBlockEntity;
import io.ticticboom.mods.mm.port.MMPortRegistry;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * On Forge a block entity answered capability queries itself by overriding getCapability, and MM's
 * port block entities delegated that to their IPortStorage.
 * <p>
 * NeoForge inverts this: capabilities are registered up front against a BlockEntityType and the
 * query is answered by a lookup function. The per-block-entity overrides are therefore gone, and
 * the delegation to IPortStorage happens here instead, once for every port type MM registered.
 * <p>
 * The capability objects are no longer created by the mod either. NeoForge ships the item, fluid
 * and energy block capabilities, so these constants are aliases kept only so the rest of the
 * codebase can carry on referring to MMCapabilities.
 */
@EventBusSubscriber
public class MMCapabilities {
    public static final BlockCapability<IItemHandler, Direction> ITEM = BlockCapability.createSided(Ref.id("item_handler"), IItemHandler.class);
    public static final BlockCapability<IFluidHandler, Direction> FLUID = BlockCapability.createSided(Ref.id("fluid_handler"), IFluidHandler.class);
    public static final BlockCapability<IEnergyStorage, Direction> ENERGY = BlockCapability.createSided(Ref.id("energy_handler"), IEnergyStorage.class);

    @Nullable
    public static IItemHandler itemsAt(Level level, BlockPos pos, Direction side) {
        var own = level.getCapability(ITEM, pos, side);
        if (own != null) {
            return own;
        }
        var handler = level.getCapability(Capabilities.Item.BLOCK, pos, side);
        return handler == null ? null : IItemHandler.of(handler);
    }

    @Nullable
    public static IFluidHandler fluidsAt(Level level, BlockPos pos, Direction side) {
        var own = level.getCapability(FLUID, pos, side);
        if (own != null) {
            return own;
        }
        var handler = level.getCapability(Capabilities.Fluid.BLOCK, pos, side);
        return handler == null ? null : IFluidHandler.of(handler);
    }

    @Nullable
    public static IEnergyStorage energyAt(Level level, BlockPos pos, Direction side) {
        var own = level.getCapability(ENERGY, pos, side);
        if (own != null) {
            return own;
        }
        var handler = level.getCapability(Capabilities.Energy.BLOCK, pos, side);
        return handler == null ? null : IEnergyStorage.of(handler);
    }

    private static <T extends BlockEntity> void registerHandlers(RegisterCapabilitiesEvent event, BlockEntityType<T> type,
                                                                 Function<T, IItemHandler> items,
                                                                 Function<T, IFluidHandler> fluids,
                                                                 Function<T, IEnergyStorage> energy) {
        event.registerBlockEntity(ITEM, type, (be, side) -> items.apply(be));
        event.registerBlockEntity(FLUID, type, (be, side) -> fluids.apply(be));
        event.registerBlockEntity(ENERGY, type, (be, side) -> energy.apply(be));
        event.registerBlockEntity(Capabilities.Item.BLOCK, type, (be, side) -> ItemTransferAdapter.of(items.apply(be)));
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, type, (be, side) -> FluidTransferAdapter.of(fluids.apply(be)));
        event.registerBlockEntity(Capabilities.Energy.BLOCK, type, (be, side) -> EnergyTransferAdapter.of(energy.apply(be)));
    }

    @Nullable
    private static <T> T portCapability(BlockEntity be, BlockCapability<T, Direction> capability) {
        if (be instanceof IPortBlockEntity port) {
            var storage = port.getStorage();
            return storage == null ? null : storage.getCapability(capability);
        }
        return null;
    }

    @SubscribeEvent
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        var capabilities = compatCapabilities();

        // Port block entity types are built from data at load time rather than declared
        // statically, so this walks whatever MMPortRegistry ended up with.
        for (var holder : MMPortRegistry.PORTS) {
            var beType = holder.getBe().get();
            if (beType == null) {
                continue;
            }
            registerHandlers(event, beType, be -> portCapability(be, ITEM), be -> portCapability(be, FLUID), be -> portCapability(be, ENERGY));
            for (var capability : capabilities) {
                registerPortCapability(event, beType, capability);
            }
            if (ModList.get().isLoaded("botania")) {
                BotaniaCapabilities.registerManaPort(event, beType);
            }
            if (ModList.get().isLoaded("ae2")) {
                Ae2Capabilities.registerNodeHost(event, beType);
                Ae2Capabilities.registerItemPortStorage(event, beType);
            }
        }
        for (var holder : MMControllerRegistry.CONTROLLERS) {
            if (Ref.Controller.SINGLE.equals(holder.getRegistryId())) {
                @SuppressWarnings("unchecked")
                var single = (BlockEntityType<SingleMachineBlockEntity>) holder.getBe().get();
                registerHandlers(event, single, SingleMachineBlockEntity::itemHandler, SingleMachineBlockEntity::fluidHandler, SingleMachineBlockEntity::energyHandler);
            }
        }
        event.registerItem(Capabilities.Energy.ITEM, (stack, access) -> new ItemAccessEnergyHandler(access, ToolComponents.ENERGY.get(),
                MMConfig.TOOL_ENERGY_CAPACITY, MMConfig.TOOL_ENERGY_RECEIVE_RATE, MMConfig.TOOL_ENERGY_CAPACITY), MMRegisters.MULTIBLOCK_TOOL.get());
        var gateway = MMRegisters.INPUT_GATEWAY_BE.get();
        registerHandlers(event, gateway, InputGatewayBlockEntity::itemHandler, InputGatewayBlockEntity::fluidHandler, InputGatewayBlockEntity::energyHandler);
    }

    /**
     * The compat ports answer capabilities their own mod owns rather than one of NeoForge's, and a
     * capability nothing registers is a capability nothing can ever query: the Mekanism and
     * PneumaticCraft ports would work inside a machine but be invisible to every pipe.
     * <p>
     * The constants live in separate classes, reached only from inside these branches, so the
     * foreign types are never resolved when the mod is absent.
     */
    private static List<BlockCapability<?, Direction>> compatCapabilities() {
        var result = new ArrayList<BlockCapability<?, Direction>>();
        if (ModList.get().isLoaded("pneumaticcraft")) {
            result.add(PncCapabilities.AIR_HANDLER_MACHINE);
        }
        if (ModList.get().isLoaded("replication")) {
            result.add(ReplicationCapabilities.MATTER_HANDLER);
        }
        if (ModList.get().isLoaded("thaumaturge")) {
            result.add(ThaumaturgeCapabilities.ESSENTIA_TRANSPORT);
            result.add(ThaumaturgeCapabilities.ESSENTIA_STORAGE);
            result.add(ThaumaturgeCapabilities.ESSENTIA_CONTAINER);
        }
        return result;
    }

    private static <T> void registerPortCapability(RegisterCapabilitiesEvent event,
                                                   BlockEntityType<?> beType,
                                                   BlockCapability<T, Direction> capability) {
        @SuppressWarnings("unchecked")
        var typed = (BlockEntityType<BlockEntity>) beType;
        event.registerBlockEntity(capability, typed, (be, side) -> portCapability(be, capability));
    }
}
