package org.ikigaidigital.application.port.out;

import org.ikigaidigital.TimeDeposit;

import java.util.List;

public interface TimeDepositRepository {
    void lockForBalanceUpdate();

    List<TimeDeposit> findChunkAfter(long afterId, int limit);

    void updateBalances(List<TimeDeposit> deposits);
}
