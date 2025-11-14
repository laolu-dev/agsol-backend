package com.tmdc.agsol.dtos;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.tmdc.agsol.enums.ApiResponseStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import org.springframework.lang.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
public class ApiResponse<T> {
    private ApiResponseStatus status;

    private String message;

    @Nullable
    private T data;

    @Nullable
    private String error;
}