package com.tmdc.agsol.exception;

import org.springframework.http.HttpStatus;

public class JwtAuthenticationException extends ApiException {
    public JwtAuthenticationException(String message) {
        super(message, HttpStatus.UNAUTHORIZED);
    }
}
