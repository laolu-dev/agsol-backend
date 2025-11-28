package com.tmdc.agsol.controllers;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.dtos.CreateFarmRequest;
import com.tmdc.agsol.dtos.FarmDTO;
import com.tmdc.agsol.dtos.UpdateFarmRequest;
import com.tmdc.agsol.enums.ApiStatus;
import com.tmdc.agsol.services.FarmService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/farms")
public class FarmController {
    private final FarmService farmService;

    @PostMapping
    public ResponseEntity<ApiResponse<FarmDTO>> createFarm(@Valid @RequestBody CreateFarmRequest request) {
        FarmDTO farm = farmService.createFarm(request);

        ApiResponse<FarmDTO> response = ApiResponse.<FarmDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully added farm.")
                .data(farm)
                .build();

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("farmer/{id}")
    public ResponseEntity<ApiResponse<List<FarmDTO>>> getAllFarmsByUser(@PathVariable Long id) {
        List<FarmDTO> farms = farmService.getFarmsByFarmerId(id);

        ApiResponse<List<FarmDTO>> response = ApiResponse.<List<FarmDTO>>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully fetched all farms for user.")
                .data(farms)
                .build();

        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<FarmDTO>> getFarm(@PathVariable Long id) {
        FarmDTO farm = farmService.getFarmById(id);

        ApiResponse<FarmDTO> response = ApiResponse.<FarmDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully retrieved farm.")
                .data(farm)
                .build();

        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<FarmDTO>> updateFarm(
            @PathVariable Long id,
            @Valid @RequestBody UpdateFarmRequest request
    ) {
        FarmDTO farm = farmService.updateFarm(id, request);

        ApiResponse<FarmDTO> response = ApiResponse.<FarmDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully updated farm.")
                .data(farm)
                .build();

        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteFarm(@PathVariable Long id) {
        farmService.deleteFarm(id);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully deleted farm.")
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
