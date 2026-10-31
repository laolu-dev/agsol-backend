package com.tmdc.agsol.responses;

import com.tmdc.agsol.enums.AccountStatus;
import com.tmdc.agsol.exception.NotFoundException;

import java.util.UUID;

public record AuthenticatedFarmer(UUID id, String email, AccountStatus status) {

    /**
     * Rejects a farmer ID taken from the URL unless it is the caller's own. Answers 404
     * rather than 403 so callers can't probe which IDs exist.
     */
    public void requireSelf(UUID farmerId) {
        if (!id.equals(farmerId)) {
            throw new NotFoundException("User not found");
        }
    }
}
