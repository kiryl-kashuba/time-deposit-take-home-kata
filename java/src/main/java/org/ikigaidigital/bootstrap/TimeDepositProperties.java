package org.ikigaidigital.bootstrap;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param chunkSize deposits per keyset chunk, for the posting and for GET pages alike. It bounds
 *                  memory per step; the GET page also becomes the size of the withdrawals IN list.
 */
@ConfigurationProperties("time-deposits")
public record TimeDepositProperties(@DefaultValue("1000") int chunkSize) {
}
