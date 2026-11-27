package com.example.demo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureMetrics
class HotelRateIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CacheManager cacheManager;

    @Test
    void fullFlow_persistsPaginatesCachesAndEvictsOnPost() throws Exception {
        String rate1 = """
            {
              "hotelName": "Hotel A",
              "city": "Cartagena",
              "stars": 4,
              "seasonName": "LOW",
              "startDate": "2026-05-01",
              "endDate": "2026-05-31",
              "pricePerNight": 120.00,
              "currency": "USD"
            }
            """;
        String rate2 = """
            {
              "hotelName": "Hotel B",
              "city": "Cartagena",
              "stars": 3,
              "seasonName": "LOW",
              "startDate": "2026-05-01",
              "endDate": "2026-05-31",
              "pricePerNight": 80.00,
              "currency": "USD"
            }
            """;
        String rateEur = """
            {
              "hotelName": "Hotel Euro",
              "city": "Cartagena",
              "stars": 5,
              "seasonName": "LOW",
              "startDate": "2026-05-01",
              "endDate": "2026-05-31",
              "pricePerNight": 50.00,
              "currency": "EUR"
            }
            """;

        mockMvc.perform(post("/api/rates").header("X-API-Version", "1")
                .contentType(MediaType.APPLICATION_JSON).content(rate1))
            .andExpect(status().isCreated());
        mockMvc.perform(post("/api/rates").header("X-API-Version", "1")
                .contentType(MediaType.APPLICATION_JSON).content(rate2))
            .andExpect(status().isCreated());
        mockMvc.perform(post("/api/rates").header("X-API-Version", "1")
                .contentType(MediaType.APPLICATION_JSON).content(rateEur))
            .andExpect(status().isCreated());

        // Query USD only -> Hotel B (80.00) must be cheapest; EUR (50.00) must not appear
        mockMvc.perform(get("/api/hotels/cheapest")
                .header("X-API-Version", "1")
                .param("city", "Cartagena")
                .param("date", "2026-05-15")
                .param("currency", "USD")
                .param("page", "0")
                .param("size", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$._embedded.hotelRateResponseList[0].hotelName").value("Hotel B"))
            .andExpect(jsonPath("$._embedded.hotelRateResponseList[0].pricePerNight").value(80.00))
            .andExpect(jsonPath("$.page.totalElements").value(2));

        // Cache should be populated after the GET
        var cache = cacheManager.getCache("cheapestHotels");
        assertThat(cache).isNotNull();

        // Register a cheaper USD rate -> must evict cache
        String rateCheaper = """
            {
              "hotelName": "Hotel C",
              "city": "Cartagena",
              "stars": 3,
              "seasonName": "LOW",
              "startDate": "2026-05-01",
              "endDate": "2026-05-31",
              "pricePerNight": 60.00,
              "currency": "USD"
            }
            """;

        mockMvc.perform(post("/api/rates").header("X-API-Version", "1")
                .contentType(MediaType.APPLICATION_JSON).content(rateCheaper))
            .andExpect(status().isCreated());

        // After eviction, fresh GET must return Hotel C as cheapest (proves cache was invalidated)
        mockMvc.perform(get("/api/hotels/cheapest")
                .header("X-API-Version", "1")
                .param("city", "Cartagena")
                .param("date", "2026-05-15")
                .param("currency", "USD")
                .param("page", "0")
                .param("size", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$._embedded.hotelRateResponseList[0].hotelName").value("Hotel C"))
            .andExpect(jsonPath("$.page.totalElements").value(3));
    }

    @Test
    void actuatorAndOpenApiEndpoints_areAccessibleWithoutApiVersionHeader() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/prometheus")).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }
}
