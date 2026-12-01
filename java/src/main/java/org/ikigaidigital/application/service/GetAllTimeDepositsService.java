package org.ikigaidigital.application.service;

import org.ikigaidigital.application.port.in.GetAllTimeDepositsUseCase;
import org.ikigaidigital.application.port.out.TimeDepositReadRepository;
import org.ikigaidigital.application.readmodel.TimeDepositView;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.function.Consumer;

public class GetAllTimeDepositsService implements GetAllTimeDepositsUseCase {
    private final TimeDepositReadRepository repository;
    private final int pageSize;

    public GetAllTimeDepositsService(TimeDepositReadRepository repository, int pageSize) {
        this.repository = repository;
        this.pageSize = pageSize;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public void forEachTimeDeposit(Consumer<TimeDepositView> action) {
        long afterId = Long.MIN_VALUE;
        while (true) {
            List<TimeDepositView> page = repository.findPageAfter(afterId, pageSize);
            page.forEach(action);
            if (page.size() < pageSize) {
                return;
            }
            afterId = page.get(page.size() - 1).id();
        }
    }
}
