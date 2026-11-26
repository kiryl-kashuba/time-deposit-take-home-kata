package org.ikigaidigital.application.service;

import org.ikigaidigital.application.port.out.TimeDepositReadRepository;
import org.ikigaidigital.application.readmodel.TimeDepositView;
import org.ikigaidigital.application.readmodel.WithdrawalView;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class GetAllTimeDepositsServiceTest {

    @Test
    void returnsEveryDepositInIdOrderAcrossPagesWhoseCountIsNotAMultipleOfThePageSize() {
        List<TimeDepositView> stored = IntStream.rangeClosed(1, 5)
                .mapToObj(id -> new TimeDepositView(id, "basic", new BigDecimal("100.00"), 40,
                        List.of(new WithdrawalView(id * 10, new BigDecimal("1.50"), LocalDate.of(2024, 1, id)))))
                .toList();
        TimeDepositReadRepository repository = (afterId, limit) -> stored.stream()
                .filter(view -> view.id() > afterId)
                .limit(limit)
                .toList();

        List<TimeDepositView> all = new GetAllTimeDepositsService(repository, 2).getAllTimeDeposits();

        assertThat(all).containsExactlyElementsOf(stored);
    }

    @Test
    void anEmptyPortfolioGivesAnEmptyList() {
        assertThat(new GetAllTimeDepositsService((afterId, limit) -> List.of(), 2).getAllTimeDeposits()).isEmpty();
    }
}
