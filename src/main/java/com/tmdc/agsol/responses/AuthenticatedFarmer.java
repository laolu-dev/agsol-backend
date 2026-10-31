package com.tmdc.agsol.responses;

import com.tmdc.agsol.enums.AccountStatus;
import com.tmdc.agsol.exception.ForbiddenException;

import java.util.UUID;

public record AuthenticatedFarmer(UUID id, String email, AccountStatus status) {

    /** Rejects a farmer ID taken from the URL unless it is the caller's own. */
    public void requireSelf(UUID farmerId) {
        if (!id.equals(farmerId)) {
            throw new ForbiddenException("You can only access your own account");
        }
    }
}
