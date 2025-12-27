package com.tmdc.agsol.responses;

import com.tmdc.agsol.enums.AccountStatus;

import java.util.UUID;

public record AuthenticatedFarmer(UUID id, String email, AccountStatus status) {
}
