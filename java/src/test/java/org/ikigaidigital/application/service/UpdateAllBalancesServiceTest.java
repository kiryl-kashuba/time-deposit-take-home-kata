package org.ikigaidigital.application.service;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.TimeDepositCalculator;
import org.ikigaidigital.application.port.out.TimeDepositRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class UpdateAllBalancesServiceTest {

    private static final int CHUNK_SIZE = 3;

    private final InMemoryTimeDepositRepository repository = new InMemoryTimeDepositRepository();
    private final UpdateAllBalancesService service =
            new UpdateAllBalancesService(repository, new TimeDepositCalculator(), CHUNK_SIZE);

    @ParameterizedTest(name = "{0} deposits in chunks of 3")
    @ValueSource(ints = {1, 3, 10})
    void creditsEveryDepositExactlyOnceAcrossChunks(int count) {
        List<TimeDeposit> expected = IntStream.rangeClosed(1, count).mapToObj(this::sampleDeposit).toList();
        expected.forEach(d -> repository.save(sampleDeposit(d.getId())));
        new TimeDepositCalculator().updateBalance(expected);

        service.updateAllBalances();

        assertThat(repository.balances()).containsExactlyElementsOf(expected.stream().map(TimeDeposit::getBalance).toList());
    }

    @Test
    void neverHoldsMoreThanOneChunkInMemory() {
        IntStream.rangeClosed(1, 10).forEach(id -> repository.save(sampleDeposit(id)));

        service.updateAllBalances();

        assertThat(repository.largestChunkRead).isEqualTo(CHUNK_SIZE);
    }

    @Test
    void anEmptyPortfolioIsANoOp() {
        service.updateAllBalances();

        assertThat(repository.balances()).isEmpty();
    }

    private TimeDeposit sampleDeposit(int id) {
        String[] plans = {"basic", "student", "premium", "gold"};
        return new TimeDeposit(id, plans[id % plans.length], 1000.00 + id, 25 + id * 7);
    }

    private static final class InMemoryTimeDepositRepository implements TimeDepositRepository {

        private final Map<Integer, TimeDeposit> rows = new TreeMap<>();
        private int largestChunkRead;

        void save(TimeDeposit deposit) {
            rows.put(deposit.getId(), deposit);
        }

        List<Double> balances() {
            return rows.values().stream().map(TimeDeposit::getBalance).toList();
        }

        @Override
        public void lockForBalanceUpdate() {
            // single-threaded fake: nothing to serialize
        }

        @Override
        public List<TimeDeposit> findChunkAfter(long afterId, int limit) {
            List<TimeDeposit> chunk = new ArrayList<>();
            for (TimeDeposit row : rows.values()) {
                if (row.getId() > afterId && chunk.size() < limit) {
                    // copies, like rows read from a database
                    chunk.add(new TimeDeposit(row.getId(), row.getPlanType(), row.getBalance(), row.getDays()));
                }
            }
            largestChunkRead = Math.max(largestChunkRead, chunk.size());
            return chunk;
        }

        @Override
        public void updateBalances(List<TimeDeposit> deposits) {
            deposits.forEach(d -> rows.get(d.getId()).setBalance(d.getBalance()));
        }
    }
}
