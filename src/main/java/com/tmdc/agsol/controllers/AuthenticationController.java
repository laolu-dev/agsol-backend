package com.tmdc.agsol.controllers;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.models.MyUserEntity;
import com.tmdc.agsol.records.CreateAccountRequest;
import com.tmdc.agsol.services.AuthenticationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("api/v1/auth")
public class AuthenticationController {
    private final AuthenticationService service;

    public AuthenticationController(AuthenticationService service) {
        this.service = service;
    }

    @PostMapping("/register")
    ResponseEntity<ApiResponse<MyUserEntity>> createUserAccount(@RequestBody CreateAccountRequest request) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(service.createAccount(request));
    }
}
