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
