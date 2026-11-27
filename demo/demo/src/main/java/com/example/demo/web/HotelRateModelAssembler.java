package com.example.demo.web;

import com.example.demo.controller.HotelRateController;
import com.example.demo.dto.HotelRateResponse;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.Link;
import org.springframework.hateoas.server.RepresentationModelAssembler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

@Component
public class HotelRateModelAssembler
    implements RepresentationModelAssembler<HotelRateResponse, EntityModel<HotelRateResponse>> {

    @Override
    public EntityModel<HotelRateResponse> toModel(HotelRateResponse rate) {
        Link selfLink = linkTo(methodOn(HotelRateController.class).getRateById(rate.rateId())).withSelfRel();

        String cheapestUri = UriComponentsBuilder
            .fromUri(linkTo(HotelRateController.class).slash("hotels").slash("cheapest").toUri())
            .queryParam("city", rate.city())
            .queryParam("currency", rate.currency())
            .queryParam("page", 0)
            .queryParam("size", 10)
            .build()
            .toUriString();

        return EntityModel.of(
            rate,
            selfLink,
            Link.of(cheapestUri, "cheapest")
        );
    }
}
