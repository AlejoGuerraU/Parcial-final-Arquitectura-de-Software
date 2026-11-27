package com.example.demo.controller;

import com.example.demo.dto.CachedRatePage;
import com.example.demo.dto.HotelRateResponse;
import com.example.demo.exception.GlobalExceptionHandler;
import com.example.demo.exception.ResourceNotFoundException;
import com.example.demo.service.HotelRateService;
import com.example.demo.web.ApiVersionFilter;
import com.example.demo.web.HotelRateModelAssembler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HotelRateController.class)
@Import({ApiVersionFilter.class, HotelRateModelAssembler.class, GlobalExceptionHandler.class})
class HotelRateControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HotelRateService hotelRateService;

    @Test
    void missingApiVersionHeader_returns400() throws Exception {
        mockMvc.perform(get("/api/hotels/cheapest"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Missing or unsupported X-API-Version header. Expected: 1"));
    }

    @Test
    void wrongApiVersionHeader_returns400() throws Exception {
        mockMvc.perform(get("/api/hotels/cheapest").header("X-API-Version", "2"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void createRate_returns201WithLocationAndHateoasLinks() throws Exception {
        HotelRateResponse response = new HotelRateResponse(
            10L, 1L, "Hotel Andino", "Bogota", "Calle 100", 4,
            "HIGH", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31),
            new BigDecimal("150.00"), "USD"
        );
        when(hotelRateService.createRate(any())).thenReturn(response);

        String body = """
            {
              "hotelName": "Hotel Andino",
              "city": "Bogota",
              "address": "Calle 100",
              "stars": 4,
              "seasonName": "HIGH",
              "startDate": "2026-12-01",
              "endDate": "2026-12-31",
              "pricePerNight": 150.00,
              "currency": "USD"
            }
            """;

        mockMvc.perform(post("/api/rates")
                .header("X-API-Version", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", "http://localhost/api/rates/10"))
            .andExpect(jsonPath("$.rateId").value(10))
            .andExpect(jsonPath("$.pricePerNight").value(150.00))
            .andExpect(jsonPath("$._links.self.href").value("http://localhost/api/rates/10"))
            .andExpect(jsonPath("$._links.cheapest.href").exists());
    }

    @Test
    void getRateById_returns404WhenNotFound() throws Exception {
        when(hotelRateService.getRateById(99L)).thenThrow(new ResourceNotFoundException("Rate not found with id: 99"));

        mockMvc.perform(get("/api/rates/99").header("X-API-Version", "1"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void getCheapestRates_returnsPagedHateoasModel() throws Exception {
        HotelRateResponse item = new HotelRateResponse(
            5L, 2L, "Hostal Centro", "Medellin", "Cra 43", 3,
            "LOW", LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31),
            new BigDecimal("45.00"), "USD"
        );
        CachedRatePage page = new CachedRatePage(List.of(item), 0, 1, 3, 3);
        when(hotelRateService.getCheapestRates(eq("Medellin"), eq(null), eq("USD"), eq(PageRequest.of(0, 1))))
            .thenReturn(page);

        mockMvc.perform(get("/api/hotels/cheapest")
                .header("X-API-Version", "1")
                .param("city", "Medellin")
                .param("currency", "USD")
                .param("page", "0")
                .param("size", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$._embedded.hotelRateResponseList[0].rateId").value(5))
            .andExpect(jsonPath("$._embedded.hotelRateResponseList[0]._links.self.href").value("http://localhost/api/rates/5"))
            .andExpect(jsonPath("$._links.self.href").exists())
            .andExpect(jsonPath("$._links.next.href").exists())
            .andExpect(jsonPath("$._links.last.href").exists())
            .andExpect(jsonPath("$.page.totalElements").value(3))
            .andExpect(jsonPath("$.page.totalPages").value(3));
    }

    @Test
    void createRate_returns400WhenHotelNameTooLong() throws Exception {
        String body = """
            {
              "hotelName": "%s",
              "city": "Bogota",
              "seasonName": "HIGH",
              "startDate": "2026-12-01",
              "endDate": "2026-12-31",
              "pricePerNight": 150.00,
              "currency": "USD"
            }
            """.formatted("a".repeat(151));

        mockMvc.perform(post("/api/rates")
                .header("X-API-Version", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("hotelName: hotelName must be at most 150 characters"));
    }
}
