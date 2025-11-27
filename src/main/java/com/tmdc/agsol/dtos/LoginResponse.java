package com.tmdc.agsol.dtos;

import com.tmdc.agsol.models.FarmerEntity;

public record LoginResponse(String jwtToken, FarmerEntity user) {
}
