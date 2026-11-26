package org.ikigaidigital.application.service;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.TimeDepositCalculator;
import org.ikigaidigital.application.port.in.UpdateAllBalancesUseCase;
import org.ikigaidigital.application.port.out.TimeDepositRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Interest posting over the whole portfolio in bounded memory: deposits are read in
 * keyset-paginated chunks, priced by the unchanged {@link TimeDepositCalculator} and
 * written back in batches.
 * <p>
 * Assumptions: {@code days} is supplied data and is not incremented by a run (the legacy calculator
 * does not age deposits); withdrawals are not read here because no current interest rule uses them.
 */
public class UpdateAllBalancesService implements UpdateAllBalancesUseCase {

    private final TimeDepositRepository repository;
    private final TimeDepositCalculator calculator;
    private final int chunkSize;

    public UpdateAllBalancesService(TimeDepositRepository repository, TimeDepositCalculator calculator, int chunkSize) {
        this.repository = repository;
        this.calculator = calculator;
        this.chunkSize = chunkSize;
    }

    /**
     * One transaction makes the posting atomic: every deposit is credited, or none is.
     * The lock is taken before the first read, so a concurrent run waits and then reads the
     * balances this run committed: two concurrent runs equal two sequential runs.
     */
    @Override
    @Transactional
    public void updateAllBalances() {
        repository.lockForBalanceUpdate();
        long afterId = Long.MIN_VALUE;
        while (true) {
            List<TimeDeposit> chunk = repository.findChunkAfter(afterId, chunkSize);
            if (chunk.isEmpty()) {
                return;
            }
            calculator.updateBalance(chunk);
            repository.updateBalances(chunk);
            if (chunk.size() < chunkSize) {
                return;
            }
            afterId = chunk.get(chunk.size() - 1).getId();
        }
    }
}
