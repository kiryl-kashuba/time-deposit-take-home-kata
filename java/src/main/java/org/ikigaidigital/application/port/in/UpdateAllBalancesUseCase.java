package org.ikigaidigital.application.port.in;

public interface UpdateAllBalancesUseCase {

    /**
     * Credits one month of interest to every time deposit, as one atomic posting.
     * <p>
     * Assumption: each call is a new interest run, so calling it twice credits twice.
     * Idempotency per accrual period is a documented follow-up (see java/README.md).
     */
    void updateAllBalances();
}
