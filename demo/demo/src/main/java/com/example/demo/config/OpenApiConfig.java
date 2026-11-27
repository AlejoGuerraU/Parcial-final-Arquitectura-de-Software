package com.example.demo.config;

import com.example.demo.web.ApiVersionFilter;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI hotelPriceComparatorOpenApi() {
        return new OpenAPI()
            .info(new Info()
                .title("Hotel Price Comparator API")
                .version("1")
                .description("RESTful API for comparing hotel prices and registering seasonal rates."));
    }

    @Bean
    public OperationCustomizer apiVersionHeaderCustomizer() {
        return (operation, handlerMethod) -> {
            Parameter versionHeader = new Parameter()
                .in("header")
                .name(ApiVersionFilter.API_VERSION_HEADER)
                .description("Mandatory API version header")
                .required(true)
                .schema(new StringSchema()._default(ApiVersionFilter.SUPPORTED_VERSION));
            operation.addParametersItem(versionHeader);
            return operation;
        };
    }
}
