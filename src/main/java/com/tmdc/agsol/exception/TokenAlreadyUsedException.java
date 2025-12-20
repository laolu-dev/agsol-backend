package com.tmdc.agsol.exception;

import org.springframework.http.HttpStatus;

public class TokenAlreadyUsedException extends ApiException {
    public TokenAlreadyUsedException(String message) {
        super(message, HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
