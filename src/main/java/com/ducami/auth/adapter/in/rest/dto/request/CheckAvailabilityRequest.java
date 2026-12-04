package com.ducami.auth.adapter.in.rest.dto.request;

import com.ducami.auth.application.port.in.AvailabilityQuery;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CheckAvailabilityRequest(
        @NotNull
        AvailabilityQuery.Field field,
        @NotBlank
        @Size(max = 254)
        String value
) {}
