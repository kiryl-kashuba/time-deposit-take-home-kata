package org.ikigaidigital.application.service;

import org.ikigaidigital.application.port.in.GetAllTimeDepositsUseCase;
import org.ikigaidigital.application.port.out.TimeDepositReadRepository;
import org.ikigaidigital.application.readmodel.TimeDepositView;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.function.Consumer;

/**
 * Assumption: the README schema describes one list, so the API returns the whole portfolio as one
 * JSON array. It is read page by page with bounded queries and handed on page by page, so memory
 * stays bounded by one page; cursor pagination is the documented next step for very large portfolios.
 */
public class GetAllTimeDepositsService implements GetAllTimeDepositsUseCase {

    private final TimeDepositReadRepository repository;
    private final int pageSize;

    public GetAllTimeDepositsService(TimeDepositReadRepository repository, int pageSize) {
        this.repository = repository;
        this.pageSize = pageSize;
    }

    /**
     * REPEATABLE READ gives every page the same snapshot, so a posting that commits while the
     * pages are being read is seen completely or not at all, never half-applied.
     */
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
