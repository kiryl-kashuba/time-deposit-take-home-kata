package org.ikigaidigital.e2e;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Two simultaneous postings must equal two sequential postings: no lost updates, no interleaving.
 * Without the advisory lock the second run would read balances before the first commits and
 * overwrite them, so one month of interest would be lost.
 */
class BalanceUpdateConcurrencyIT extends ApiTestSupport {

    private static final int DEPOSITS = 2_000;
    private static final String[] PLANS = {"basic", "student", "premium", "gold"};

    @Test
    void twoConcurrentPostsEqualTwoSequentialPosts() throws Exception {
        seedPortfolio();
        updateAllBalances();
        updateAllBalances();
        List<BigDecimal> sequential = storedBalances();

        jdbc.sql("TRUNCATE withdrawals, time_deposits").update();
        seedPortfolio();
        CyclicBarrier start = new CyclicBarrier(2);
        CompletableFuture<ResponseEntity<Void>> first = CompletableFuture.supplyAsync(() -> postAfter(start));
        CompletableFuture<ResponseEntity<Void>> second = CompletableFuture.supplyAsync(() -> postAfter(start));

        assertThat(first.get(60, TimeUnit.SECONDS).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(second.get(60, TimeUnit.SECONDS).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(storedBalances()).containsExactlyElementsOf(sequential);
    }

    private ResponseEntity<Void> postAfter(CyclicBarrier start) {
        try {
            start.await(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return updateAllBalances();
    }

    private void seedPortfolio() {
        for (int id = 1; id <= DEPOSITS; id++) {
            insertDeposit(id, PLANS[id % PLANS.length], (1000 + id * 7) + "." + (id % 100 < 10 ? "0" : "") + id % 100, 25 + id % 400);
        }
    }
}
