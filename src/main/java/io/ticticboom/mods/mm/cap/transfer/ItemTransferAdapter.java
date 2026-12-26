package io.ticticboom.mods.mm.cap.transfer;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

public final class ItemTransferAdapter<H extends IItemHandler & JournaledGroup> implements ResourceHandler<ItemResource> {
    private final H handler;

    private ItemTransferAdapter(H handler) {
        this.handler = handler;
    }

    @Nullable
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ResourceHandler<ItemResource> of(@Nullable IItemHandler handler) {
        return handler instanceof JournaledGroup ? new ItemTransferAdapter(handler) : null;
    }

    @Override
    public int size() {
        return handler.getSlots();
    }

    @Override
    public ItemResource getResource(int index) {
        return ItemResource.of(handler.getStackInSlot(checked(index)));
    }

    @Override
    public long getAmountAsLong(int index) {
        return handler.getStackInSlot(checked(index)).getCount();
    }

    @Override
    public long getCapacityAsLong(int index, ItemResource resource) {
        return handler.getSlotLimit(checked(index));
    }

    @Override
    public boolean isValid(int index, ItemResource resource) {
        TransferPreconditions.checkNonEmpty(resource);
        return handler.isItemValid(checked(index), resource.toStack());
    }

    @Override
    public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        checked(index);
        if (amount == 0) {
            return 0;
        }
        ItemStack stack = resource.toStack(amount);
        if (handler.insertItem(index, stack, true).getCount() >= amount) {
            return 0;
        }
        return JournaledGroup.run(handler, transaction, () -> amount - handler.insertItem(index, stack, false).getCount());
    }

    @Override
    public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        checked(index);
        if (amount == 0 || !resource.matches(handler.getStackInSlot(index)) || handler.extractItem(index, amount, true).isEmpty()) {
            return 0;
        }
        return JournaledGroup.run(handler, transaction, () -> {
            int extracted = 0;
            while (extracted < amount) {
                int taken = handler.extractItem(index, amount - extracted, false).getCount();
                if (taken <= 0) {
                    break;
                }
                extracted += taken;
            }
            return extracted;
        });
    }

    private int checked(int index) {
        return Objects.checkIndex(index, handler.getSlots());
    }
}
