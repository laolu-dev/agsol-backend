package com.tmdc.agsol.exception;

import org.springframework.http.HttpStatus;

public class CloudStorageException extends ApiException {
    public CloudStorageException(String message) {
        super(message, HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
