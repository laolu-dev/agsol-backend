package com.tmdc.agsol.config;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.enums.ApiStatus;
import com.tmdc.agsol.exception.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.io.IOException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ApiResponse<Object>> handleRuntimeException(RuntimeException ex) {
        final ApiResponse<Object> response = ApiResponse.builder()
                .status(ApiStatus.ERROR)
                .message(ex.getMessage())
                .build();

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(response);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Object>> handleAccessDeniedException(AccessDeniedException ex) {
        final ApiResponse<Object> response = ApiResponse.builder()
                .status(ApiStatus.ERROR)
                .message(ex.getMessage())
                .build();

        return ResponseEntity
                .status(ex.getHttpStatus())
                .body(response);
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ApiResponse<Object>> handleForbiddenException(ForbiddenException ex) {
        final ApiResponse<Object> response = ApiResponse.builder()
                .status(ApiStatus.ERROR)
                .message(ex.getMessage())
                .build();

        return ResponseEntity
                .status(ex.getHttpStatus())
                .body(response);
    }

    @ExceptionHandler(InternalServerException.class)
    public ResponseEntity<ApiResponse<Object>> handleInternalServerException(InternalServerException ex) {
        final ApiResponse<Object> response = ApiResponse.builder()
                .status(ApiStatus.ERROR)
                .message(ex.getMessage())
                .build();

        return ResponseEntity
                .status(ex.getHttpStatus())
                .body(response);
    }

    @ExceptionHandler(JwtAuthenticationException.class)
    public ResponseEntity<ApiResponse<Object>> handleJwtAuthenticationException(JwtAuthenticationException ex) {
        final ApiResponse<Object> response = ApiResponse.builder()
                .status(ApiStatus.ERROR)
                .message(ex.getMessage())
                .build();

        return ResponseEntity
                .status(ex.getHttpStatus())
                .body(response);
    }

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ApiResponse<Object>> handleNotFoundException(NotFoundException ex) {
        final ApiResponse<Object> response = ApiResponse.builder()
                .status(ApiStatus.ERROR)
                .message(ex.getMessage())
                .build();

        return ResponseEntity
                .status(ex.getHttpStatus())
                .body(response);
    }

    @ExceptionHandler(ResourceAlreadyExistsException.class)
    public ResponseEntity<ApiResponse<Object>> handleResourceAlreadyExistsException(
            ResourceAlreadyExistsException ex
    ) {
        final ApiResponse<Object> response = ApiResponse.builder()
                .status(ApiStatus.ERROR)
                .message(ex.getMessage())
                .build();

        return ResponseEntity
                .status(ex.getHttpStatus())
                .body(response);
    }

    @ExceptionHandler(CloudStorageException.class)
    public ResponseEntity<ApiResponse<Object>> handleStorageException(CloudStorageException ex) {
        final ApiResponse<Object> response = ApiResponse.builder()
                .status(ApiStatus.ERROR)
                .message(ex.getMessage())
                .build();

        return ResponseEntity
                .status(ex.getHttpStatus())
                .body(response);
    }

    @ExceptionHandler(TokenAlreadyUsedException.class)
    public ResponseEntity<ApiResponse<Object>> handleTokenAlreadyUsedException(
            TokenAlreadyUsedException ex
    ) {
        final ApiResponse<Object> response = ApiResponse.builder()
                .status(ApiStatus.ERROR)
                .message(ex.getMessage())
                .build();

        return ResponseEntity
                .status(ex.getHttpStatus())
                .body(response);
    }

    @ExceptionHandler(TokenExpiredException.class)
    public ResponseEntity<ApiResponse<Object>> handleTokenExpiredException(
            TokenExpiredException ex
    ) {
        final ApiResponse<Object> response = ApiResponse.builder()
                .status(ApiStatus.ERROR)
                .message(ex.getMessage())
                .build();

        return ResponseEntity
                .status(ex.getHttpStatus())
                .body(response);
    }


    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ApiResponse<Object>> handleUnauthorizedException(UnauthorizedException ex) {
        final ApiResponse<Object> response = ApiResponse.builder()
                .status(ApiStatus.ERROR)
                .message(ex.getMessage())
                .build();
        return ResponseEntity
                .status(ex.getHttpStatus())
                .body(response);
    }


    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<ApiResponse<Object>> handleValidationException(
            ValidationException ex
    ) {
        final ApiResponse<Object> response = ApiResponse.builder()
                .status(ApiStatus.ERROR)
                .message(ex.getMessage())
                .build();

        return ResponseEntity
                .status(ex.getHttpStatus())
                .body(response);
    }


    @ExceptionHandler(IOException.class)
    public ResponseEntity<ApiResponse<Object>> handleIOException(IOException ex) {
        final ApiResponse<Object> response = ApiResponse.builder()
                .status(ApiStatus.ERROR)
                .message(ex.getMessage())
                .build();

        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(response);
    }


    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Object>> handleGenericException(Exception ex) {
        final ApiResponse<Object> response = ApiResponse.builder()
                .status(ApiStatus.ERROR)
                .message("An error occurred: " + ex.getMessage())
                .build();

        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(response);
    }
}