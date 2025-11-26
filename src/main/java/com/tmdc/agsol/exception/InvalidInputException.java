package com.tmdc.agsol.exception;

import org.springframework.http.HttpStatus;

public class InvalidInputException extends ApiException {
    public InvalidInputException(String message) {
        super(message, HttpStatus.BAD_REQUEST);
    }
}

