package com.tmdc.agsol.responses;

import java.util.UUID;

public record AuthenticatedFarmer(UUID id, String email) {
}
