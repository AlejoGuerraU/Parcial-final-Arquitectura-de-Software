package com.example.demo.controller;

import com.example.demo.dto.CachedRatePage;
import com.example.demo.dto.CreateHotelRateRequest;
import com.example.demo.dto.HotelRateResponse;
import com.example.demo.service.HotelRateService;
import com.example.demo.web.HotelRateModelAssembler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.IanaLinkRelations;
import org.springframework.hateoas.Link;
import org.springframework.hateoas.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;

@RestController
@RequestMapping("/api")
@Tag(name = "Hotel Rates", description = "Compare hotel prices and register seasonal hotel rates")
public class HotelRateController {

    private final HotelRateService hotelRateService;
    private final HotelRateModelAssembler assembler;

    public HotelRateController(HotelRateService hotelRateService, HotelRateModelAssembler assembler) {
        this.hotelRateService = hotelRateService;
        this.assembler = assembler;
    }

    @GetMapping("/hotels/cheapest")
    @Operation(
        summary = "Get cheapest hotel rates",
        description = "Returns paginated hotel rates ordered by pricePerNight ascending for a single currency, optionally filtered by city and date."
    )
    public ResponseEntity<PagedModel<EntityModel<HotelRateResponse>>> getCheapestRates(
        @RequestParam(required = false) String city,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
        @RequestParam(defaultValue = "USD") String currency,
        @PageableDefault(size = 10) Pageable pageable
    ) {
        CachedRatePage cachedPage = hotelRateService.getCheapestRates(city, date, currency, pageable);

        List<EntityModel<HotelRateResponse>> items = cachedPage.content().stream()
            .map(assembler::toModel)
            .toList();

        PagedModel.PageMetadata metadata = new PagedModel.PageMetadata(
            cachedPage.size(),
            cachedPage.page(),
            cachedPage.totalElements(),
            cachedPage.totalPages()
        );

        List<Link> links = buildPaginationLinks(city, date, currency, cachedPage);
        return ResponseEntity.ok(PagedModel.of(items, metadata, links));
    }

    @PostMapping("/rates")
    @Operation(
        summary = "Register a seasonal hotel rate",
        description = "Creates a new seasonal hotel rate and invalidates the cheapest-hotels Redis cache."
    )
    public ResponseEntity<EntityModel<HotelRateResponse>> createRate(
        @Valid @RequestBody CreateHotelRateRequest request
    ) {
        HotelRateResponse created = hotelRateService.createRate(request);
        EntityModel<HotelRateResponse> model = assembler.toModel(created);
        return ResponseEntity
            .created(model.getRequiredLink(IanaLinkRelations.SELF).toUri())
            .body(model);
    }

    @GetMapping("/rates/{id}")
    @Operation(summary = "Get a hotel rate by ID")
    public ResponseEntity<EntityModel<HotelRateResponse>> getRateById(@PathVariable Long id) {
        HotelRateResponse rate = hotelRateService.getRateById(id);
        return ResponseEntity.ok(assembler.toModel(rate));
    }

    private List<Link> buildPaginationLinks(
        String city,
        LocalDate date,
        String currency,
        CachedRatePage page
    ) {
        List<Link> links = new ArrayList<>();
        int currentPage = page.page();
        int size = page.size();
        int totalPages = page.totalPages();

        links.add(Link.of(buildCheapestUri(city, date, currency, currentPage, size), IanaLinkRelations.SELF));
        if (totalPages > 0) {
            links.add(Link.of(buildCheapestUri(city, date, currency, 0, size), IanaLinkRelations.FIRST));
            if (currentPage > 0) {
                links.add(Link.of(buildCheapestUri(city, date, currency, currentPage - 1, size), IanaLinkRelations.PREV));
            }
            if (currentPage + 1 < totalPages) {
                links.add(Link.of(buildCheapestUri(city, date, currency, currentPage + 1, size), IanaLinkRelations.NEXT));
            }
            links.add(Link.of(buildCheapestUri(city, date, currency, totalPages - 1, size), IanaLinkRelations.LAST));
        }
        return links;
    }

    private String buildCheapestUri(String city, LocalDate date, String currency, int page, int size) {
        UriComponentsBuilder builder = UriComponentsBuilder
            .fromUri(linkTo(HotelRateController.class).slash("hotels").slash("cheapest").toUri())
            .queryParam("currency", currency.trim().toUpperCase())
            .queryParam("page", page)
            .queryParam("size", size);

        if (city != null && !city.isBlank()) {
            builder.queryParam("city", city.trim());
        }
        if (date != null) {
            builder.queryParam("date", date.toString());
        }
        return builder.build().toUriString();
    }
}
