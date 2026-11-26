package org.ikigaidigital.application.port.out;

import org.ikigaidigital.TimeDeposit;

import java.util.List;

/** Write side used by the interest posting. Must be called inside one transaction. */
public interface TimeDepositRepository {

    /**
     * Blocks until no other balance update holds the lock. The lock is released when the
     * surrounding transaction commits or rolls back, so it cannot leak.
     */
    void lockForBalanceUpdate();

    /** Keyset pagination: up to {@code limit} deposits with {@code id > afterId}, ordered by id. */
    List<TimeDeposit> findChunkAfter(long afterId, int limit);

    void updateBalances(List<TimeDeposit> deposits);
}
