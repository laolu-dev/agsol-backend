package com.tmdc.agsol.events;

public record VerificationEmailRequested(String email, String userName, String confirmationUrl) {
}
