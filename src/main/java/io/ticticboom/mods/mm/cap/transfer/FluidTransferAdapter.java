package io.ticticboom.mods.mm.cap.transfer;

import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

public final class FluidTransferAdapter<H extends IFluidHandler & JournaledGroup> implements ResourceHandler<FluidResource> {
    private final H handler;

    private FluidTransferAdapter(H handler) {
        this.handler = handler;
    }

    @Nullable
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ResourceHandler<FluidResource> of(@Nullable IFluidHandler handler) {
        return handler instanceof JournaledGroup ? new FluidTransferAdapter(handler) : null;
    }

    @Override
    public int size() {
        return handler.getTanks();
    }

    @Override
    public FluidResource getResource(int index) {
        return FluidResource.of(handler.getFluidInTank(checked(index)));
    }

    @Override
    public long getAmountAsLong(int index) {
        return handler.getFluidInTank(checked(index)).getAmount();
    }

    @Override
    public long getCapacityAsLong(int index, FluidResource resource) {
        return handler.getTankCapacity(checked(index));
    }

    @Override
    public boolean isValid(int index, FluidResource resource) {
        TransferPreconditions.checkNonEmpty(resource);
        return handler.isFluidValid(checked(index), resource.toStack(1));
    }

    @Override
    public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        checked(index);
        return insert(resource, amount, transaction);
    }

    @Override
    public int insert(FluidResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (amount == 0) {
            return 0;
        }
        var stack = resource.toStack(amount);
        if (handler.fill(stack, FluidAction.SIMULATE) <= 0) {
            return 0;
        }
        return JournaledGroup.run(handler, transaction, () -> handler.fill(stack, FluidAction.EXECUTE));
    }

    @Override
    public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        var stored = handler.getFluidInTank(checked(index));
        return resource.matches(stored) ? extract(resource, Math.min(amount, stored.getAmount()), transaction) : 0;
    }

    @Override
    public int extract(FluidResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (amount == 0) {
            return 0;
        }
        var stack = resource.toStack(amount);
        if (handler.drain(stack, FluidAction.SIMULATE).isEmpty()) {
            return 0;
        }
        return JournaledGroup.run(handler, transaction, () -> handler.drain(stack, FluidAction.EXECUTE).getAmount());
    }

    private int checked(int index) {
        return Objects.checkIndex(index, handler.getTanks());
    }
}
