package io.ticticboom.mods.mm.cap.transfer;

import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jetbrains.annotations.Nullable;

public final class EnergyTransferAdapter<H extends IEnergyStorage & JournaledGroup> implements EnergyHandler {
    private final H handler;

    private EnergyTransferAdapter(H handler) {
        this.handler = handler;
    }

    @Nullable
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static EnergyHandler of(@Nullable IEnergyStorage handler) {
        return handler instanceof JournaledGroup ? new EnergyTransferAdapter(handler) : null;
    }

    @Override
    public long getAmountAsLong() {
        return handler instanceof LongEnergy energy ? energy.getStored() : handler.getEnergyStored();
    }

    @Override
    public long getCapacityAsLong() {
        return handler instanceof LongEnergy energy ? energy.getCapacity() : handler.getMaxEnergyStored();
    }

    @Override
    public int insert(int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonNegative(amount);
        if (handler.receiveEnergy(amount, true) <= 0) {
            return 0;
        }
        return JournaledGroup.run(handler, transaction, () -> handler.receiveEnergy(amount, false));
    }

    @Override
    public int extract(int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonNegative(amount);
        if (handler.extractEnergy(amount, true) <= 0) {
            return 0;
        }
        return JournaledGroup.run(handler, transaction, () -> handler.extractEnergy(amount, false));
    }

    public interface LongEnergy {
        long getStored();

        long getCapacity();
    }
}
