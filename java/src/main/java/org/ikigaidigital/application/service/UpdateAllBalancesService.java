package org.ikigaidigital.application.service;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.TimeDepositCalculator;
import org.ikigaidigital.application.port.in.UpdateAllBalancesUseCase;
import org.ikigaidigital.application.port.out.TimeDepositRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public class UpdateAllBalancesService implements UpdateAllBalancesUseCase {
    private final TimeDepositRepository repository;
    private final TimeDepositCalculator calculator;
    private final int chunkSize;

    public UpdateAllBalancesService(TimeDepositRepository repository, TimeDepositCalculator calculator, int chunkSize) {
        this.repository = repository;
        this.calculator = calculator;
        this.chunkSize = chunkSize;
    }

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
