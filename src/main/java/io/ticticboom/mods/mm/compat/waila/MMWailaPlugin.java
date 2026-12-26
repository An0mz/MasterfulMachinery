package io.ticticboom.mods.mm.compat.waila;

import net.minecraft.world.level.block.Block;
import io.ticticboom.mods.mm.controller.machine.register.MachineControllerBlock;
import io.ticticboom.mods.mm.controller.machine.register.MachineControllerBlockEntity;
import io.ticticboom.mods.mm.port.common.AbstractPortBlockEntity;
import io.ticticboom.mods.mm.port.item.register.ItemPortBlock;
import io.ticticboom.mods.mm.port.fluid.register.FluidPortBlock;
import io.ticticboom.mods.mm.port.energy.register.EnergyPortBlock;
import io.ticticboom.mods.mm.port.pneumaticcraft.air.register.PneumaticAirPortBlock;
import io.ticticboom.mods.mm.port.botania.mana.register.BotaniaManaPortBlock;
import io.ticticboom.mods.mm.port.botania.mana.register.BotaniaManaPortBlockEntity;
import io.ticticboom.mods.mm.port.replication.matter.register.ReplicationMatterPortBlock;
import net.neoforged.fml.ModList;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import io.ticticboom.mods.mm.port.thaumaturge.essentia.register.ThaumaturgeEssentiaPortBlock;
import io.ticticboom.mods.mm.port.entity.register.EntityPortBlock;
import io.ticticboom.mods.mm.port.nuclear.radiation.register.NuclearRadiationPortBlock;


@WailaPlugin
public class MMWailaPlugin implements IWailaPlugin {

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(ControllerDataProvider.INSTANCE, MachineControllerBlockEntity.class);
        registration.registerBlockDataProvider(PortPriorityDataProvider.INSTANCE, AbstractPortBlockEntity.class);
        registration.registerBlockDataProvider(PortContentsDataProvider.INSTANCE, AbstractPortBlockEntity.class);
        registration.registerBlockDataProvider(PortMachineDataProvider.INSTANCE, AbstractPortBlockEntity.class);
        if (ModList.get().isLoaded("botania")) {
            registration.registerBlockDataProvider(PortContentsDataProvider.INSTANCE, BotaniaManaPortBlockEntity.class);
        }
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(ControllerDataProvider.TooltipProvider.INSTANCE, MachineControllerBlock.class);
        registration.registerBlockComponent(PortMachineDataProvider.TooltipProvider.INSTANCE, Block.class);

        // register port priority tooltip for known port block classes
        registration.registerBlockComponent(PortPriorityDataProvider.TooltipProvider.INSTANCE, ItemPortBlock.class);
        registration.registerBlockComponent(PortPriorityDataProvider.TooltipProvider.INSTANCE, FluidPortBlock.class);
        registration.registerBlockComponent(PortPriorityDataProvider.TooltipProvider.INSTANCE, EnergyPortBlock.class);
        registration.registerBlockComponent(PortPriorityDataProvider.TooltipProvider.INSTANCE, PneumaticAirPortBlock.class);
        registration.registerBlockComponent(PortPriorityDataProvider.TooltipProvider.INSTANCE, BotaniaManaPortBlock.class);

        registration.registerBlockComponent(PortContentsDataProvider.TooltipProvider.INSTANCE, EntityPortBlock.class);
        // Unlike the other port blocks this one implements a Titanium interface, so naming the
        // class at all resolves it. Behind the check it stays unloaded when Replication is absent.
        if (ModList.get().isLoaded("replication")) {
            registration.registerBlockComponent(PortPriorityDataProvider.TooltipProvider.INSTANCE, ReplicationMatterPortBlock.class);
            registration.registerBlockComponent(PortContentsDataProvider.TooltipProvider.INSTANCE, ReplicationMatterPortBlock.class);
        }
        if (ModList.get().isLoaded("botania")) {
            registration.registerBlockComponent(PortContentsDataProvider.TooltipProvider.INSTANCE, BotaniaManaPortBlock.class);
        }
        if (ModList.get().isLoaded("thaumaturge")) {
            registration.registerBlockComponent(PortPriorityDataProvider.TooltipProvider.INSTANCE, ThaumaturgeEssentiaPortBlock.class);
            registration.registerBlockComponent(PortContentsDataProvider.TooltipProvider.INSTANCE, ThaumaturgeEssentiaPortBlock.class);
        }
        if (ModList.get().isLoaded("nuclear_radiation")) {
            registration.registerBlockComponent(PortContentsDataProvider.TooltipProvider.INSTANCE, NuclearRadiationPortBlock.class);
        }
    }
}
