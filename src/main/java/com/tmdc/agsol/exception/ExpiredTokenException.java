package com.tmdc.agsol.exception;

import org.springframework.http.HttpStatus;

public class ExpiredTokenException extends ApiException {
    public ExpiredTokenException(String message) {
        super(message, HttpStatus.UNAUTHORIZED);
    }
}
