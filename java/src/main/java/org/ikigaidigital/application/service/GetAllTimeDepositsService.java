package org.ikigaidigital.application.service;

import org.ikigaidigital.application.port.in.GetAllTimeDepositsUseCase;
import org.ikigaidigital.application.port.out.TimeDepositReadRepository;
import org.ikigaidigital.application.readmodel.TimeDepositView;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Assumption: the README schema describes one list, so the whole portfolio is returned as one array,
 * read page by page with bounded queries. Streaming or cursor pagination is the documented next step.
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
    public List<TimeDepositView> getAllTimeDeposits() {
        List<TimeDepositView> all = new ArrayList<>();
        long afterId = Long.MIN_VALUE;
        while (true) {
            List<TimeDepositView> page = repository.findPageAfter(afterId, pageSize);
            all.addAll(page);
            if (page.size() < pageSize) {
                return all;
            }
            afterId = page.get(page.size() - 1).id();
        }
    }
}
