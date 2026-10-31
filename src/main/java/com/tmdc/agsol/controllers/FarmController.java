package com.tmdc.agsol.controllers;

import com.tmdc.agsol.dtos.ApiResponse;
import com.tmdc.agsol.dtos.FarmDTO;
import com.tmdc.agsol.enums.ApiStatus;
import com.tmdc.agsol.exception.ValidationException;
import com.tmdc.agsol.requests.CreateFarmRequest;
import com.tmdc.agsol.requests.UpdateFarmRequest;
import com.tmdc.agsol.responses.AuthenticatedFarmer;
import com.tmdc.agsol.services.FarmService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/farms")
public class FarmController {
    private final FarmService farmService;

    @PostMapping()
    public ResponseEntity<ApiResponse<FarmDTO>> createFarm(
            @AuthenticationPrincipal AuthenticatedFarmer farmer,
            @Valid @RequestBody CreateFarmRequest request
    ) {
        FarmDTO farm = farmService.createFarm(request, farmer.id());

        ApiResponse<FarmDTO> response = ApiResponse.<FarmDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully added farm.")
                .data(farm)
                .build();

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }


    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<FarmDTO>> getFarm(
            @AuthenticationPrincipal AuthenticatedFarmer farmer,
            @PathVariable UUID id
    ) {
        FarmDTO farm = farmService.getFarmById(id, farmer.id());

        ApiResponse<FarmDTO> response = ApiResponse.<FarmDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully retrieved farm.")
                .data(farm)
                .build();

        return ResponseEntity.ok(response);
    }


    @GetMapping("/farmer/{id}")
    public ResponseEntity<ApiResponse<List<FarmDTO>>> getFarmsByFarmerId(
            @AuthenticationPrincipal AuthenticatedFarmer farmer,
            @PathVariable UUID id,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        farmer.requireSelf(id);
        List<FarmDTO> farms = farmService.getFarmsByFarmerId(id, pageOf(page, size));

        ApiResponse<List<FarmDTO>> response = ApiResponse.<List<FarmDTO>>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully fetched all farms for user.")
                .data(farms)
                .build();

        return ResponseEntity.ok(response);
    }

    @GetMapping("/search/farmer/{id}")
    public ResponseEntity<ApiResponse<List<FarmDTO>>> searchUserFarms(
            @AuthenticationPrincipal AuthenticatedFarmer farmer,
            @PathVariable UUID id,
            @RequestParam String query,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        farmer.requireSelf(id);
        List<FarmDTO> farms = farmService.searchMyFarms(id, query, pageOf(page, size));

        ApiResponse<List<FarmDTO>> response = ApiResponse.<List<FarmDTO>>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully searched farms.")
                .data(farms)
                .build();

        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{id}")
    public ResponseEntity<ApiResponse<FarmDTO>> updateFarm(
            @AuthenticationPrincipal AuthenticatedFarmer farmer,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateFarmRequest request
    ) {
        FarmDTO farm = farmService.updateFarm(id, request, farmer.id());

        ApiResponse<FarmDTO> response = ApiResponse.<FarmDTO>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully updated farm.")
                .data(farm)
                .build();

        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}/farmer/{farmerId}")
    public ResponseEntity<ApiResponse<Void>> deleteFarm(
            @AuthenticationPrincipal AuthenticatedFarmer farmer,
            @PathVariable UUID id,
            @PathVariable UUID farmerId
    ) {
        farmer.requireSelf(farmerId);
        farmService.deleteFarm(id, farmer.id());

        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(ApiStatus.SUCCESS)
                .message("Successfully deleted farm.")
                .build();

        return ResponseEntity.ok(response);
    }

    /**
     * Paging is optional, so existing clients keep getting every farm (newest first).
     * With ?page= the list is cut to one page of ?size= (default 20, at most 100).
     */
    private static Pageable pageOf(Integer page, Integer size) {
        if (page == null && size == null) {
            return Pageable.unpaged();
        }
        int pageNumber = page == null ? 0 : page;
        int pageSize = size == null ? 20 : size;
        if (pageNumber < 0 || pageSize < 1 || pageSize > 100) {
            throw new ValidationException("page must be 0 or more, and size between 1 and 100");
        }
        return PageRequest.of(pageNumber, pageSize);
    }
}
