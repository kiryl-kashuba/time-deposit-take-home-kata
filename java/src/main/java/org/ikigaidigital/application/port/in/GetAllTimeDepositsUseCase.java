package org.ikigaidigital.application.port.in;

import org.ikigaidigital.application.readmodel.TimeDepositView;

import java.util.function.Consumer;

public interface GetAllTimeDepositsUseCase {

    /**
     * Passes every time deposit, with its withdrawals, to {@code action} in id order, all from one
     * consistent snapshot. Only one page is held in memory at a time, so a caller can stream the
     * portfolio instead of materialising it: a list of millions of deposits does not fit a small heap.
     */
    void forEachTimeDeposit(Consumer<TimeDepositView> action);
}
