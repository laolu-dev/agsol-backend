package com.tmdc.agsol.requests;

public record UpdateFarmerRequest(
        String firstName,
        String lastName,
        String imageUrl
) {
}
