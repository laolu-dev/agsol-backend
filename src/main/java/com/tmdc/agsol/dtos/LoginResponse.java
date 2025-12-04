package com.tmdc.agsol.dtos;

public record LoginResponse(String jwtToken, FarmerDTO user) {
}
