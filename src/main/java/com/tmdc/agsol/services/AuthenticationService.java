package com.tmdc.agsol.services;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.enums.ApiResponseStatus;
import com.tmdc.agsol.models.MyUserEntity;
import com.tmdc.agsol.records.CreateAccountRequest;
import com.tmdc.agsol.repositories.AuthenticationRepository;
import org.springframework.stereotype.Service;

@Service
public class AuthenticationService {
    final AuthenticationRepository repository;

    public AuthenticationService(AuthenticationRepository repository) {
        this.repository = repository;
    }

    public ApiResponse<MyUserEntity> createAccount(CreateAccountRequest request) {
        ApiResponse<MyUserEntity> response = new ApiResponse<>();

        if (repository.findByEmail(request.email()) != null) {
            response.setError("Email already registered");
            response.setStatus(ApiResponseStatus.failure);
            return response;
        }

        MyUserEntity user = MyUserEntity.builder()
                .firstName(request.firstName())
                .surname(request.surname())
                .email(request.email())
                .build();


        MyUserEntity savedUser = repository.save(user);
        response.setData(savedUser);
        response.setMessage("Account created successfully");
        response.setStatus(ApiResponseStatus.success);
        return response;
    }
}
