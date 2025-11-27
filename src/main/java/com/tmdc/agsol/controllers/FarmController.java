package com.tmdc.agsol.controllers;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.dtos.CreateFarmRequest;
import com.tmdc.agsol.dtos.UpdateFarmRequest;
import com.tmdc.agsol.enums.ApiStatus;
import com.tmdc.agsol.models.FarmEntity;
import com.tmdc.agsol.services.FarmService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/farms")
public class FarmController {
    private final FarmService farmService;
    public FarmController(FarmService farmService) {
        this.farmService = farmService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<FarmEntity>> createFarm(
            @Valid @RequestBody CreateFarmRequest request
    ) {
        FarmEntity farm = farmService.createFarm(request);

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
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<FarmEntity>> getFarm(@PathVariable Long id) {
        FarmEntity farm = farmService.getFarmById(id);

        ApiResponse<FarmEntity> response = ApiResponse.<FarmEntity>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully retrieved farm.")
                .data(farm)
                .build();

        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<FarmEntity>> updateFarm(
            @PathVariable Long id,
            @Valid @RequestBody UpdateFarmRequest request
    ) {
        FarmEntity farm = farmService.updateFarm(id, request);

        ApiResponse<FarmEntity> response = ApiResponse.<FarmEntity>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully updated farm.")
                .data(farm)
                .build();

        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Object>> deleteFarm(@PathVariable Long id) {
        farmService.deleteFarm(id);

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
