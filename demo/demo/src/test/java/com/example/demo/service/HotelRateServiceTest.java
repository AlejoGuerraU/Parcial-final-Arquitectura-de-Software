package com.example.demo.service;

import com.example.demo.dto.CachedRatePage;
import com.example.demo.dto.CreateHotelRateRequest;
import com.example.demo.dto.HotelRateResponse;
import com.example.demo.exception.BadRequestException;
import com.example.demo.exception.ResourceNotFoundException;
import com.example.demo.model.Hotel;
import com.example.demo.model.HotelRate;
import com.example.demo.repository.HotelRateRepository;
import com.example.demo.repository.HotelRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HotelRateServiceTest {

    @Mock
    private HotelRepository hotelRepository;

    @Mock
    private HotelRateRepository hotelRateRepository;

    private HotelRateService service;

    @BeforeEach
    void setUp() {
        service = new HotelRateService(hotelRepository, hotelRateRepository);
    }

    @Test
    void createRate_rejectsEndDateBeforeStartDate() {
        CreateHotelRateRequest request = new CreateHotelRateRequest(
            1L, null, null, null, null,
            "HIGH",
            LocalDate.of(2026, 12, 10),
            LocalDate.of(2026, 12, 5),
            new BigDecimal("120.00"),
            "USD"
        );

        assertThatThrownBy(() -> service.createRate(request))
            .isInstanceOf(BadRequestException.class)
            .hasMessageContaining("endDate");
    }

    @Test
    void createRate_createsNewHotelWhenHotelIdIsNull() {
        Hotel savedHotel = new Hotel("Hotel Sol", "Bogota", "Cra 7 # 10", 4);
        ReflectionTestUtils.setField(savedHotel, "id", 10L);

        HotelRate savedRate = new HotelRate(
            savedHotel,
            "LOW",
            LocalDate.of(2026, 5, 1),
            LocalDate.of(2026, 5, 31),
            new BigDecimal("85.50"),
            "USD"
        );
        ReflectionTestUtils.setField(savedRate, "id", 100L);

        when(hotelRepository.findByNameIgnoreCaseAndCityIgnoreCase("Hotel Sol", "Bogota"))
            .thenReturn(Optional.empty());
        when(hotelRepository.save(any(Hotel.class))).thenReturn(savedHotel);
        when(hotelRateRepository.save(any(HotelRate.class))).thenReturn(savedRate);

        CreateHotelRateRequest request = new CreateHotelRateRequest(
            null, "Hotel Sol", "Bogota", "Cra 7 # 10", 4,
            "LOW",
            LocalDate.of(2026, 5, 1),
            LocalDate.of(2026, 5, 31),
            new BigDecimal("85.50"),
            "usd"
        );

        HotelRateResponse response = service.createRate(request);

        assertThat(response.rateId()).isEqualTo(100L);
        assertThat(response.hotelId()).isEqualTo(10L);
        assertThat(response.currency()).isEqualTo("USD");
        assertThat(response.pricePerNight()).isEqualByComparingTo("85.50");
    }

    @Test
    void getRateById_throwsNotFoundWhenMissing() {
        when(hotelRateRepository.findByIdWithHotel(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getRateById(999L))
            .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getCheapestRates_normalizesFiltersAndReturnsPage() {
        Hotel hotel = new Hotel("Hotel Caribe", "Cartagena", "Centro", 5);
        ReflectionTestUtils.setField(hotel, "id", 1L);
        HotelRate rate = new HotelRate(
            hotel, "SUMMER",
            LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30),
            new BigDecimal("99.00"), "USD"
        );
        ReflectionTestUtils.setField(rate, "id", 2L);

        PageRequest pageable = PageRequest.of(0, 5);
        PageRequest expectedPageable = PageRequest.of(0, 5, Sort.by(Sort.Order.asc("pricePerNight"), Sort.Order.asc("id")));
        when(hotelRateRepository.findAll(any(Specification.class), eq(expectedPageable)))
            .thenReturn(new PageImpl<>(List.of(rate), expectedPageable, 1));

        CachedRatePage result = service.getCheapestRates(" Cartagena ", LocalDate.of(2026, 6, 15), "usd", pageable);

        assertThat(result.content()).hasSize(1);
        assertThat(result.totalElements()).isEqualTo(1);
        verify(hotelRateRepository).findAll(any(Specification.class), eq(expectedPageable));
    }

    @Test
    void getCheapestRates_rejectsUnknownSortProperty() {
        assertThatThrownBy(() -> service.getCheapestRates(
                null, null, "USD", PageRequest.of(0, 10, Sort.by("foo"))))
            .isInstanceOf(BadRequestException.class)
            .hasMessageContaining("sort property not allowed: foo");
    }
}
