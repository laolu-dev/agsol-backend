package com.tmdc.agsol.services;

import com.tmdc.agsol.repositories.FarmBoundaryRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Deletes boundary files that reached storage but were never recorded: a direct upload the
 * client never confirmed, or a multipart upload whose instance stopped before saving it.
 * Only files older than the grace period are touched, well past the 2-hour lifetime of an
 * upload URL, so an upload still being confirmed is never removed.
 */
@Slf4j
@Service
public class AbandonedUploadCleanup {
    static final String ROOT = "farm-boundaries";
    private static final int PATHS_PER_QUERY = 500;

    private final CloudStorageService storage;
    private final FarmBoundaryRepository boundaries;
    private final Duration gracePeriod;

    public AbandonedUploadCleanup(CloudStorageService storage, FarmBoundaryRepository boundaries,
                                  @Value("${app.storage.abandoned-upload-age:24h}") Duration gracePeriod) {
        this.storage = storage;
        this.boundaries = boundaries;
        this.gracePeriod = gracePeriod;
    }

    /** @return how many files were deleted */
    public int deleteAbandonedUploads() {
        Instant cutoff = Instant.now().minus(gracePeriod);

        // Storage calls run with no database connection held; each lookup is its own short query
        List<String> candidates = new ArrayList<>();
        for (CloudStorageService.StoredObject farmFolder : storage.list(ROOT)) {
            if (!farmFolder.isFolder()) {
                continue;
            }
            String folder = ROOT + "/" + farmFolder.name();
            for (CloudStorageService.StoredObject file : storage.list(folder)) {
                // Skips subfolders, and the placeholder the Supabase dashboard puts in new folders
                if (!file.isFolder() && !file.name().startsWith(".") && file.createdAt().isBefore(cutoff)) {
                    candidates.add(folder + "/" + file.name());
                }
            }
        }

        List<String> abandoned = new ArrayList<>();
        for (int from = 0; from < candidates.size(); from += PATHS_PER_QUERY) {
            List<String> batch = candidates.subList(from, Math.min(from + PATHS_PER_QUERY, candidates.size()));
            Set<String> recorded = new HashSet<>(boundaries.findExistingFilePaths(batch));
            batch.stream().filter(path -> !recorded.contains(path)).forEach(abandoned::add);
        }

        if (!abandoned.isEmpty()) {
            storage.deleteAll(abandoned);
        }
        log.info("Deleted {} abandoned uploads ({} files older than {} checked)",
                abandoned.size(), candidates.size(), gracePeriod);
        return abandoned.size();
    }
}
