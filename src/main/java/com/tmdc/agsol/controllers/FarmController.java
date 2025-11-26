package com.tmdc.agsol.controllers;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.dtos.RegisterFarmRequest;
import com.tmdc.agsol.services.FarmService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/farms")
public class FarmController {
    private final FarmService farmService;

    public FarmController(FarmService farmService) {
        this.farmService = farmService;
    }
//
//    @PostMapping
//    public ResponseEntity<ApiResponse<FarmResponse>> createFarm(
//            @RequestParam String userEmail,
//            @Valid @RequestBody RegisterFarmRequest request) {
//        ApiResponse<FarmResponse> response = farmService.createFarm(userEmail, request);
//        HttpStatus status = response.getStatus() == ApiResponseStatus.SUCCESS
//                ? HttpStatus.CREATED
//                : HttpStatus.BAD_REQUEST;
//        return ResponseEntity.status(status).body(response);
//    }
//
//    @GetMapping
//    public ResponseEntity<ApiResponse<List<FarmResponse>>> getAllFarms(@RequestParam String userEmail) {
//        ApiResponse<List<FarmResponse>> response = farmService.getAllFarmsByUser(userEmail);
//        return ResponseEntity.ok(response);
//    }
//
//    @GetMapping("/{farmId}")
//    public ResponseEntity<ApiResponse<FarmResponse>> getFarm(
//            @PathVariable Long farmId,
//            @RequestParam String userEmail) {
//        ApiResponse<FarmResponse> response = farmService.getFarmById(farmId, userEmail);
//        HttpStatus status = response.getStatus() == ApiResponseStatus.SUCCESS
//                ? HttpStatus.OK
//                : HttpStatus.NOT_FOUND;
//        return ResponseEntity.status(status).body(response);
//    }
//
//    @PutMapping("/{farmId}")
//    public ResponseEntity<ApiResponse<FarmResponse>> updateFarm(
//            @PathVariable Long farmId,
//            @RequestParam String userEmail,
//            @Valid @RequestBody RegisterFarmRequest request) {
//        ApiResponse<FarmResponse> response = farmService.updateFarm(farmId, userEmail, request);
//        HttpStatus status = response.getStatus() == ApiResponseStatus.SUCCESS
//                ? HttpStatus.OK
//                : HttpStatus.BAD_REQUEST;
//        return ResponseEntity.status(status).body(response);
//    }
//
//    @DeleteMapping("/{farmId}")
//    public ResponseEntity<ApiResponse<Void>> deleteFarm(
//            @PathVariable Long farmId,
//            @RequestParam String userEmail) {
//        ApiResponse<Void> response = farmService.deleteFarm(farmId, userEmail);
//        HttpStatus status = response.getStatus() == ApiResponseStatus.SUCCESS
//                ? HttpStatus.OK
//                : HttpStatus.BAD_REQUEST;
//        return ResponseEntity.status(status).body(response);
//    }
//
//    @GetMapping("/search")
//    public ResponseEntity<ApiResponse<List<FarmResponse>>> searchFarms(
//            @RequestParam String userEmail,
//            @RequestParam String query) {
//        ApiResponse<List<FarmResponse>> response = farmService.searchFarms(userEmail, query);
//        return ResponseEntity.ok(response);
//    }

}
