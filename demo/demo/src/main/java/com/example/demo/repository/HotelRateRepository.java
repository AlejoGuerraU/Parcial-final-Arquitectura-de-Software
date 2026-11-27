package com.example.demo.repository;

import com.example.demo.model.HotelRate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface HotelRateRepository extends JpaRepository<HotelRate, Long>, JpaSpecificationExecutor<HotelRate> {

    @Query("SELECT r FROM HotelRate r JOIN FETCH r.hotel WHERE r.id = :id")
    Optional<HotelRate> findByIdWithHotel(@Param("id") Long id);
}
