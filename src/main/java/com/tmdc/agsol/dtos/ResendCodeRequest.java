package com.tmdc.agsol.dtos;

import jakarta.validation.constraints.Email;

public record ResendCodeRequest(@Email String email) {
}
