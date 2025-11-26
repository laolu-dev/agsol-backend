package com.tmdc.agsol.controllers;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.dtos.CreateFarmRequest;
import com.tmdc.agsol.enums.ApiStatus;
import com.tmdc.agsol.models.FarmEntity;
import com.tmdc.agsol.repositories.FarmRepository;
import com.tmdc.agsol.services.FarmService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/farms")
public class FarmController {
    private final FarmService farmService;
    private final FarmRepository farmRepository;

    public FarmController(FarmService farmService, FarmRepository farmRepository) {
        this.farmService = farmService;
        this.farmRepository = farmRepository;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<FarmEntity>> createFarm(
            @RequestParam Long farmerId,
            @Valid @RequestBody CreateFarmRequest request) {

        FarmEntity farm = farmService.createFarm(farmerId, request);

        ApiResponse<FarmEntity> response = ApiResponse.<FarmEntity>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully added farm.")
                .data(farm)
                .build();

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    //    @GetMapping
//    public ResponseEntity<ApiResponse<List<FarmResponse>>> getAllFarms(@RequestParam String userEmail) {
//        ApiResponse<List<FarmResponse>> response = farmService.getAllFarmsByUser(userEmail);
//        return ResponseEntity.ok(response);
//    }
//
    @GetMapping("/{farmerId}/{farmId}")
    public ResponseEntity<ApiResponse<FarmEntity>> getFarm(
            @PathVariable Long farmerId,
            @PathVariable Long farmId
    ) {
        FarmEntity farm = farmService.getFarmById(farmerId, farmId);
        ApiResponse<FarmEntity> response = ApiResponse.<FarmEntity>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully retrieved farm.")
                .data(farm)
                .build();

        return ResponseEntity.ok(response);
    }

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
    @DeleteMapping("/{farmerId}/{farmId}")
    public ResponseEntity<ApiResponse<Object>> deleteFarm(
            @PathVariable Long farmerId,
            @PathVariable Long farmId
    ) {
        farmService.deleteFarm(farmerId, farmId);
        ApiResponse<Object> response = ApiResponse.<Object>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully retrieved farm.")
                .build();

        return ResponseEntity.ok(response);
    }
//
//    @GetMapping("/search")
//    public ResponseEntity<ApiResponse<List<FarmResponse>>> searchFarms(
//            @RequestParam String userEmail,
//            @RequestParam String query) {
//        ApiResponse<List<FarmResponse>> response = farmService.searchFarms(userEmail, query);
//        return ResponseEntity.ok(response);
//    }

}
