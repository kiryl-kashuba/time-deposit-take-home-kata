package org.ikigaidigital.bootstrap;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Lives in its own package so the domain package ({@code org.ikigaidigital}) stays free of Spring;
 * component scanning therefore names the base package explicitly.
 */
@SpringBootApplication(scanBasePackages = "org.ikigaidigital")
@ConfigurationPropertiesScan
public class TimeDepositApplication {

    public static void main(String[] args) {
        SpringApplication.run(TimeDepositApplication.class, args);
    }
}
