package com.tmdc.agsol.events;

import java.util.List;

/** Storage keys whose database rows were deleted; the files go once the transaction commits. */
public record StoredFilesDeleted(List<String> storagePaths) {
}
