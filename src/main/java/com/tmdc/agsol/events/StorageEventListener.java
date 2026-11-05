package com.tmdc.agsol.events;

import com.tmdc.agsol.services.CloudStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Deletes stored files only after the rows pointing at them are gone for good, so a
 * rolled-back delete never leaves a row pointing at a missing file. A failure here
 * only orphans a file in the bucket, so it is logged rather than surfaced.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StorageEventListener {
    private final CloudStorageService storageService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onStoredFilesDeleted(StoredFilesDeleted event) {
        if (event.storagePaths().isEmpty()) {
            return;
        }
        try {
            storageService.deleteAll(event.storagePaths());
        } catch (RuntimeException e) {
            log.error("Could not delete stored files {}; they are now orphaned", event.storagePaths(), e);
        }
    }
}
