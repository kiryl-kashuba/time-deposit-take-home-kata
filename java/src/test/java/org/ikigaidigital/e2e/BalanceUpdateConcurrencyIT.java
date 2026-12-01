package org.ikigaidigital.e2e;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * N simultaneous postings must equal N sequential postings: no lost updates, no interleaving.
 * Without serialization (the advisory lock and the FOR NO KEY UPDATE row locks both removed) a later run
 * reads balances before an earlier one commits and overwrites them, so months of interest are lost.
 */
class BalanceUpdateConcurrencyIT extends ApiTestSupport {

    private static final int DEPOSITS = 2_000;
    private static final String[] PLANS = {"basic", "student", "premium", "gold"};

    @ParameterizedTest(name = "{0} concurrent posts equal {0} sequential posts")
    @ValueSource(ints = {2, 5})
    void concurrentPostsEqualTheSameNumberOfSequentialPosts(int posts) throws Exception {
        seedPortfolio();
        for (int i = 0; i < posts; i++) {
            updateAllBalances();
        }
        List<BigDecimal> sequential = storedBalances();

        jdbc.sql("TRUNCATE withdrawals, time_deposits").update();
        seedPortfolio();
        ExecutorService callers = Executors.newFixedThreadPool(posts);
        try {
            CyclicBarrier start = new CyclicBarrier(posts);
            List<Future<ResponseEntity<Void>>> responses = IntStream.range(0, posts)
                    .mapToObj(i -> callers.submit(() -> postAfter(start)))
                    .toList();

            for (Future<ResponseEntity<Void>> response : responses) {
                assertThat(response.get(120, TimeUnit.SECONDS).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
            }
        } finally {
            callers.shutdownNow();
        }
        assertThat(storedBalances()).containsExactlyElementsOf(sequential);
    }

    private ResponseEntity<Void> postAfter(CyclicBarrier start) throws Exception {
        start.await(10, TimeUnit.SECONDS);
        return updateAllBalances();
    }

    private void seedPortfolio() {
        for (int id = 1; id <= DEPOSITS; id++) {
            insertDeposit(id, PLANS[id % PLANS.length], (1000 + id * 7) + "." + (id % 100 < 10 ? "0" : "") + id % 100, 25 + id % 400);
        }
    }
}
