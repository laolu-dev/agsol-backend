package com.tmdc.agsol.dtos;

public record AuthenticatedUser(
        Long id,
        String email,
        boolean emailVerified,
        boolean accountEnabled
) {
}
