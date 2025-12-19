package com.tmdc.agsol.responses;

import com.tmdc.agsol.dtos.FarmerDTO;

public record LoginResponse(String jwtToken, FarmerDTO user) {
}
