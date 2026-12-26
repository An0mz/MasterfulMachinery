package io.ticticboom.mods.mm.cap.transfer;

import java.util.List;

public interface JournaledHandler extends JournaledGroup {
    TransferJournal journal();

    Object captureContents();

    void restoreContents(Object contents);

    void deferChanges(boolean defer);

    void contentsCommitted();

    @Override
    default List<JournaledHandler> journaledHandlers() {
        return List.of(this);
    }
}
