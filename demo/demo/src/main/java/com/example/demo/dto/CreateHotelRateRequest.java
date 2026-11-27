package com.example.demo.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CreateHotelRateRequest(
    Long hotelId,
    @Size(max = 150, message = "hotelName must be at most 150 characters")
    String hotelName,
    @Size(max = 100, message = "city must be at most 100 characters")
    String city,
    @Size(max = 255, message = "address must be at most 255 characters")
    String address,
    @Min(value = 1, message = "stars must be between 1 and 5")
    @Max(value = 5, message = "stars must be between 1 and 5")
    Integer stars,
    @NotBlank(message = "seasonName is required")
    @Size(max = 100, message = "seasonName must be at most 100 characters")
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
