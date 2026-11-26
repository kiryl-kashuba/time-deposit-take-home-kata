package org.ikigaidigital.application.service;

import org.ikigaidigital.application.port.out.TimeDepositReadRepository;
import org.ikigaidigital.application.readmodel.TimeDepositView;
import org.ikigaidigital.application.readmodel.WithdrawalView;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class GetAllTimeDepositsServiceTest {

    private final List<TimeDepositView> stored = IntStream.rangeClosed(1, 5)
            .mapToObj(id -> new TimeDepositView(id, "basic", new BigDecimal("100.00"), 40,
                    List.of(new WithdrawalView(id * 10, new BigDecimal("1.50"), LocalDate.of(2024, 1, id)))))
            .toList();
    private final List<String> events = new ArrayList<>();
    private final TimeDepositReadRepository repository = (afterId, limit) -> {
        events.add("read page after " + afterId);
        return stored.stream().filter(view -> view.id() > afterId).limit(limit).toList();
    };

    @Test
    void handsOverEveryDepositInIdOrderAcrossPagesWhoseCountIsNotAMultipleOfThePageSize() {
        List<TimeDepositView> received = new ArrayList<>();

        new GetAllTimeDepositsService(repository, 2).forEachTimeDeposit(received::add);

        assertThat(received).containsExactlyElementsOf(stored);
    }

    @Test
    void handsOverEachPageBeforeReadingTheNextSoOnlyOnePageIsHeldInMemory() {
        new GetAllTimeDepositsService(repository, 2).forEachTimeDeposit(view -> events.add("deposit " + view.id()));

        assertThat(events).containsExactly(
                "read page after " + Long.MIN_VALUE, "deposit 1", "deposit 2",
                "read page after 2", "deposit 3", "deposit 4",
                "read page after 4", "deposit 5");
    }

    @Test
    void anEmptyPortfolioHandsOverNothing() {
        List<TimeDepositView> received = new ArrayList<>();

        new GetAllTimeDepositsService((afterId, limit) -> List.of(), 2).forEachTimeDeposit(received::add);

        assertThat(received).isEmpty();
    }
}
