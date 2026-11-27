package com.example.demo.dto;

import java.util.List;

public record CachedRatePage(
    List<HotelRateResponse> content,
    int page,
    int size,
    long totalElements,
    int totalPages
) {
}
