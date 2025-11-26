package com.tmdc.agsol.dtos;

import com.tmdc.agsol.models.FarmerEntity;
import jakarta.validation.constraints.Email;

public record ResendCodeRequest(@Email String email) {
}
