package org.ikigaidigital.adapter.in.web;

import io.swagger.v3.core.util.Yaml;
import io.swagger.v3.oas.models.OpenAPI;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.IOException;
import java.io.InputStream;

/**
 * The hand-written contract is the only API document: it is served raw at /openapi/time-deposits.yaml
 * (shown by Swagger UI) and, through this OpenAPI bean, at springdoc's /v3/api-docs. springdoc's own
 * scanning of the controllers is switched off (springdoc.packages-to-exclude), because a document
 * derived from code cannot describe the streamed GET body and would contradict the contract.
 */
@Configuration
class OpenApiContractWebConfig implements WebMvcConfigurer {

    private static final String CONTRACT = "openapi/time-deposits.yaml";

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/openapi/**").addResourceLocations("classpath:/openapi/");
    }

    @Bean
    OpenAPI timeDepositsContract() throws IOException {
        try (InputStream contract = new ClassPathResource(CONTRACT).getInputStream()) {
            return Yaml.mapper().readValue(contract, OpenAPI.class);
        }
    }
}
