package com.tmdc.agsol.dtos;


import com.fasterxml.jackson.annotation.JsonInclude;
import com.tmdc.agsol.enums.ApiStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.experimental.Accessors;
import org.springframework.lang.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Data
@Builder
@AllArgsConstructor
@Accessors(chain = true)
public class ApiResponse<T> {
    private ApiStatus status;

    private String message;

    private @Nullable T data;
}