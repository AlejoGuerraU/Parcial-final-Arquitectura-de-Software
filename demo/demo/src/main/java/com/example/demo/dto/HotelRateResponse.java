package com.example.demo.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record HotelRateResponse(
    Long rateId,
    Long hotelId,
    String hotelName,
    String city,
    String address,
    Integer stars,
    String seasonName,
    LocalDate startDate,
    LocalDate endDate,
    BigDecimal pricePerNight,
    String currency
) {
}
