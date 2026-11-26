package org.ikigaidigital.bootstrap;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param chunkSize deposits per keyset chunk, for the posting and for GET pages alike. It bounds
 *                  memory per step; the GET page also becomes the size of the withdrawals IN list.
 */
@ConfigurationProperties("time-deposits")
public record TimeDepositProperties(@DefaultValue("1000") int chunkSize) {

    // Upper bound keeps the GET's withdrawals IN list far below PostgreSQL's 32,767 bind parameters.
    static final int MAX_CHUNK_SIZE = 10_000;

    public TimeDepositProperties {
        if (chunkSize < 1 || chunkSize > MAX_CHUNK_SIZE) {
            throw new IllegalArgumentException(
                    "time-deposits.chunk-size must be between 1 and " + MAX_CHUNK_SIZE + " but was " + chunkSize);
        }
    }
}
