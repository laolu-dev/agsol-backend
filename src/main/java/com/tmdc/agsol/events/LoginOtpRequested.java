package com.tmdc.agsol.events;

public record LoginOtpRequested(String email, String userName, String otpCode) {
}
