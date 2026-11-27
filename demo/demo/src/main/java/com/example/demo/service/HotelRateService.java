package com.example.demo.service;

import com.example.demo.config.CacheConfig;
import com.example.demo.dto.CachedRatePage;
import com.example.demo.dto.CreateHotelRateRequest;
import com.example.demo.dto.HotelRateResponse;
import com.example.demo.exception.BadRequestException;
import com.example.demo.exception.ResourceNotFoundException;
import com.example.demo.model.Hotel;
import com.example.demo.model.HotelRate;
import com.example.demo.repository.HotelRateRepository;
import com.example.demo.repository.HotelRepository;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class HotelRateService {

    /** Propiedades permitidas en el parametro ?sort= (evita 500 por propiedades inexistentes). */
    static final Set<String> SORTABLE_PROPERTIES = Set.of("pricePerNight", "startDate", "endDate", "seasonName", "id");

    private final HotelRepository hotelRepository;
    private final HotelRateRepository hotelRateRepository;

    public HotelRateService(HotelRepository hotelRepository, HotelRateRepository hotelRateRepository) {
        this.hotelRepository = hotelRepository;
        this.hotelRateRepository = hotelRateRepository;
    }

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.CHEAPEST_HOTELS_CACHE, allEntries = true)
    public HotelRateResponse createRate(CreateHotelRateRequest request) {
        if (request.endDate().isBefore(request.startDate())) {
            throw new BadRequestException("endDate must not be before startDate");
        }

        Hotel hotel = resolveHotel(request);
        String normalizedCurrency = request.currency().trim().toUpperCase(Locale.ROOT);

        HotelRate rate = new HotelRate(
            hotel,
            request.seasonName().trim(),
            request.startDate(),
            request.endDate(),
            request.pricePerNight(),
            normalizedCurrency
        );

        HotelRate saved = hotelRateRepository.save(rate);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public HotelRateResponse getRateById(Long id) {
        HotelRate rate = hotelRateRepository.findByIdWithHotel(id)
            .orElseThrow(() -> new ResourceNotFoundException("Rate not found with id: " + id));
        return toResponse(rate);
    }

    @Transactional(readOnly = true)
    @Cacheable(
        cacheNames = CacheConfig.CHEAPEST_HOTELS_CACHE,
        key = "(#city != null && !#city.isBlank() ? #city.trim().toUpperCase() : 'ALL') + ':' + "
            + "(#date != null ? #date.toString() : 'ALL') + ':' + "
            + "#currency.trim().toUpperCase() + ':' + "
            + "#pageable.pageNumber + ':' + #pageable.pageSize + ':' + #pageable.sort.toString()"
    )
    public CachedRatePage getCheapestRates(String city, LocalDate date, String currency, Pageable pageable) {
        if (currency == null || !currency.trim().matches("^[A-Za-z]{3}$")) {
            throw new BadRequestException("currency must be a 3-letter ISO code");
        }

        pageable.getSort().forEach(order -> {
            if (!SORTABLE_PROPERTIES.contains(order.getProperty())) {
                throw new BadRequestException("sort property not allowed: " + order.getProperty()
                    + ". Allowed: " + String.join(", ", SORTABLE_PROPERTIES.stream().sorted().toList()));
            }
        });

        String normalizedCity = (city == null || city.isBlank()) ? null : city.trim();
        String normalizedCurrency = currency.trim().toUpperCase(Locale.ROOT);

        Pageable effectivePageable = pageable.getSort().isSorted()
            ? pageable
            : PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                Sort.by(Sort.Order.asc("pricePerNight"), Sort.Order.asc("id"))
            );

        Specification<HotelRate> spec = (root, query, cb) -> {
            if (query != null && query.getResultType() != Long.class && query.getResultType() != long.class) {
                root.fetch("hotel", JoinType.INNER);
            }

            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(cb.upper(root.get("currency")), normalizedCurrency));

            if (normalizedCity != null) {
                predicates.add(cb.equal(cb.upper(root.get("hotel").get("city")), normalizedCity.toUpperCase(Locale.ROOT)));
            }
            if (date != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("startDate"), date));
                predicates.add(cb.greaterThanOrEqualTo(root.get("endDate"), date));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<HotelRate> page = hotelRateRepository.findAll(spec, effectivePageable);

        return new CachedRatePage(
            page.getContent().stream().map(this::toResponse).toList(),
            page.getNumber(),
            page.getSize(),
            page.getTotalElements(),
            page.getTotalPages()
        );
    }

    private Hotel resolveHotel(CreateHotelRateRequest request) {
        if (request.hotelId() != null) {
            return hotelRepository.findById(request.hotelId())
                .orElseThrow(() -> new ResourceNotFoundException("Hotel not found with id: " + request.hotelId()));
        }

        if (request.hotelName() == null || request.hotelName().isBlank()
            || request.city() == null || request.city().isBlank()) {
            throw new BadRequestException("Provide either hotelId or both hotelName and city");
        }

        String name = request.hotelName().trim();
        String city = request.city().trim();

        return hotelRepository.findByNameIgnoreCaseAndCityIgnoreCase(name, city)
            .orElseGet(() -> hotelRepository.save(
                new Hotel(name, city, request.address(), request.stars())
            ));
    }

    private HotelRateResponse toResponse(HotelRate rate) {
        Hotel hotel = rate.getHotel();
        return new HotelRateResponse(
            rate.getId(),
            hotel.getId(),
            hotel.getName(),
            hotel.getCity(),
            hotel.getAddress(),
            hotel.getStars(),
            rate.getSeasonName(),
            rate.getStartDate(),
            rate.getEndDate(),
            rate.getPricePerNight(),
            rate.getCurrency()
        );
    }
}
