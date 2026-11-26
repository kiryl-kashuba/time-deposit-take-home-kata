package org.ikigaidigital.application.port.out;

import org.ikigaidigital.application.readmodel.TimeDepositView;

import java.util.List;

/** Read side used by the GET use case. */
public interface TimeDepositReadRepository {

    /**
     * Keyset pagination: up to {@code limit} deposits with {@code id > afterId}, ordered by id,
     * each with its withdrawals. Implementations use a fixed number of queries per page (no N+1).
     */
    List<TimeDepositView> findPageAfter(long afterId, int limit);
}
