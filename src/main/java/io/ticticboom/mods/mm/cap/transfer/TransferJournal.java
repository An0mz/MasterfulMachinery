package io.ticticboom.mods.mm.cap.transfer;

import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;

public final class TransferJournal extends SnapshotJournal<Object> {
    private final JournaledHandler handler;

    public TransferJournal(JournaledHandler handler) {
        this.handler = handler;
    }

    @Override
    protected Object createSnapshot() {
        return handler.captureContents();
    }

    @Override
    protected void revertToSnapshot(Object snapshot) {
        handler.restoreContents(snapshot);
    }

    @Override
    protected void onRootCommit(Object originalState) {
        handler.contentsCommitted();
    }
}
