package com.tmdc.agsol.dtos;

import java.util.UUID;

public record AuthenticatedUser(
        UUID id,
        String email,
        boolean emailVerified,
        boolean accountEnabled
) {
}
