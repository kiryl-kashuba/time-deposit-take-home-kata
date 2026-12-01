package org.ikigaidigital.bootstrap;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("time-deposits")
public record TimeDepositProperties(@DefaultValue("1000") int chunkSize) {
    static final int MAX_CHUNK_SIZE = 10_000;

    public TimeDepositProperties {
        if (chunkSize < 1 || chunkSize > MAX_CHUNK_SIZE) {
            throw new IllegalArgumentException(
                    "time-deposits.chunk-size must be between 1 and " + MAX_CHUNK_SIZE + " but was " + chunkSize);
        }
    }
}
