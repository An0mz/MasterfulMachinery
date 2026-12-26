package io.ticticboom.mods.mm.cap.transfer;

import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;

public interface JournaledGroup {
    List<JournaledHandler> journaledHandlers();

    static List<JournaledHandler> collect(Iterable<?> handlers) {
        var result = new ArrayList<JournaledHandler>();
        for (Object handler : handlers) {
            if (handler instanceof JournaledGroup group) {
                result.addAll(group.journaledHandlers());
            }
        }
        return result;
    }

    static int run(JournaledGroup group, TransactionContext transaction, IntSupplier action) {
        var handlers = group.journaledHandlers();
        for (var handler : handlers) {
            handler.journal().updateSnapshots(transaction);
            handler.deferChanges(true);
        }
        try {
            return action.getAsInt();
        } finally {
            for (var handler : handlers) {
                handler.deferChanges(false);
            }
        }
    }
}
