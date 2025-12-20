package com.tmdc.agsol.controllers;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.dtos.FarmDTO;
import com.tmdc.agsol.enums.ApiStatus;
import com.tmdc.agsol.requests.CreateFarmRequest;
import com.tmdc.agsol.requests.UpdateFarmRequest;
import com.tmdc.agsol.services.FarmService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/farms")
public class FarmController {
    private final FarmService farmService;

    @PostMapping()
    public ResponseEntity<ApiResponse<FarmDTO>> createFarm(@RequestBody CreateFarmRequest request) {
        FarmDTO farm = farmService.createFarm(request);

        ApiResponse<FarmDTO> response = ApiResponse.<FarmDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully added farm.")
                .data(farm)
                .build();

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }


    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<FarmDTO>> getFarm(@PathVariable UUID id) {
        FarmDTO farm = farmService.getFarmById(id);

        ApiResponse<FarmDTO> response = ApiResponse.<FarmDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully retrieved farm.")
                .data(farm)
                .build();

        return ResponseEntity.ok(response);
    }


    @GetMapping("/farmer/{id}")
    public ResponseEntity<ApiResponse<List<FarmDTO>>> getFarmsByFarmerId(@PathVariable UUID id) {
        List<FarmDTO> farms = farmService.getFarmsByFarmerId(id);

        ApiResponse<List<FarmDTO>> response = ApiResponse.<List<FarmDTO>>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully fetched all farms for user.")
                .data(farms)
                .build();

        return ResponseEntity.ok(response);
    }

    @GetMapping("/search/farmer/{id}")
    public ResponseEntity<ApiResponse<List<FarmDTO>>> searchUserFarms(
            @PathVariable UUID id,
            @RequestParam String query
    ) {
        List<FarmDTO> farms = farmService.searchMyFarms(id, query);

        ApiResponse<List<FarmDTO>> response = ApiResponse.<List<FarmDTO>>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully searched farms.")
                .data(farms)
                .build();

        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{id}")
    public ResponseEntity<ApiResponse<FarmDTO>> updateFarm(
            @PathVariable UUID id,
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

    @DeleteMapping("/{id}/farmer/{farmerId}")
    public ResponseEntity<ApiResponse<Void>> deleteFarm(
            @PathVariable UUID id,
            @PathVariable UUID farmerId
    ) {
        farmService.deleteFarm(id, farmerId);

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully deleted farm.")
                .build();

        return ResponseEntity.ok(response);
    }
}
