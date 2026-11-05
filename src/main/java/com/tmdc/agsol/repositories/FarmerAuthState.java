package com.tmdc.agsol.repositories;

import com.tmdc.agsol.enums.AccountStatus;

import java.time.Instant;

/** The columns the auth filter checks on every request, read without loading the entity. */
public record FarmerAuthState(
        boolean emailVerified,
        boolean accountEnabled,
        AccountStatus status,
        Instant tokensValidAfter
) {
}
