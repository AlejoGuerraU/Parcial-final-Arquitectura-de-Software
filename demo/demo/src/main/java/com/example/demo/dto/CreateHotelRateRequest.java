package com.example.demo.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CreateHotelRateRequest(
    Long hotelId,
    String hotelName,
    String city,
    String address,
    @Min(value = 1, message = "stars must be between 1 and 5")
    @Max(value = 5, message = "stars must be between 1 and 5")
    Integer stars,
    @NotBlank(message = "seasonName is required")
    String seasonName,
    @NotNull(message = "startDate is required")
    LocalDate startDate,
    @NotNull(message = "endDate is required")
    LocalDate endDate,
    @NotNull(message = "pricePerNight is required")
    @DecimalMin(value = "0.01", message = "pricePerNight must be greater than 0")
    BigDecimal pricePerNight,
    @NotBlank(message = "currency is required")
    @Pattern(regexp = "^[A-Za-z]{3}$", message = "currency must be a 3-letter ISO code")
    String currency
) {
}
