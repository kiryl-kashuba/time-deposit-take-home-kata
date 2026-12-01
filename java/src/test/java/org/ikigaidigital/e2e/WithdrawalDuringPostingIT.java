package org.ikigaidigital.e2e;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.application.port.out.TimeDepositRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A posting run holds row locks on every deposit it has already read until it commits. Inserting a
 * withdrawal takes a FOR KEY SHARE lock on its deposit (foreign key check), which conflicts with
 * FOR UPDATE but not with FOR NO KEY UPDATE. So a run must not block normal banking operations such as
 * recording a withdrawal for a deposit it has already credited.
 */
@Import(WithdrawalDuringPostingIT.PauseAfterFirstChunk.class)
class WithdrawalDuringPostingIT extends ApiTestSupport {

    private static final AtomicReference<CountDownLatch> FIRST_CHUNK_WRITTEN = new AtomicReference<>();
    private static final AtomicReference<CountDownLatch> RELEASE_POSTING = new AtomicReference<>();

    @Autowired
    private DataSource dataSource;

    @Test
    void aWithdrawalCanBeRecordedForADepositThatAnOpenPostingRunHasAlreadyLocked() throws Exception {
        for (int id = 1; id <= 150; id++) {
            insertDeposit(id, "basic", "1200.00", 31);
        }
        CountDownLatch firstChunkWritten = new CountDownLatch(1);
        CountDownLatch releasePosting = new CountDownLatch(1);
        FIRST_CHUNK_WRITTEN.set(firstChunkWritten);
        RELEASE_POSTING.set(releasePosting);
        CompletableFuture<ResponseEntity<Void>> posting = CompletableFuture.supplyAsync(this::updateAllBalances);
        try {
            assertThat(firstChunkWritten.await(30, TimeUnit.SECONDS)).as("posting paused after chunk 1").isTrue();

            insertWithdrawalWithLockTimeout(50);
        } finally {
            releasePosting.countDown();
        }

        assertThat(posting.get(60, TimeUnit.SECONDS).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(storedBalances()).hasSize(150).containsOnly(new BigDecimal("1201.00"));
        assertThat(jdbc.sql("SELECT count(*) FROM withdrawals WHERE time_deposit_id = 50").query(Long.class).single())
                .isEqualTo(1L);
    }

    /** Fails with "lock timeout" (SQL state 55P03) instead of waiting for the whole run, if the row is blocked. */
    private void insertWithdrawalWithLockTimeout(int depositId) throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                statement.execute("SET LOCAL lock_timeout = '2s'");
            }
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO withdrawals (id, time_deposit_id, amount, date) VALUES (1, ?, 25.00, ?)")) {
                insert.setInt(1, depositId);
                insert.setDate(2, Date.valueOf(LocalDate.of(2024, 12, 1)));
                insert.executeUpdate();
            }
            connection.commit();
        }
    }

    /** Pauses the posting, inside its transaction, right after the first chunk has been written. */
    @TestConfiguration(proxyBeanMethods = false)
    static class PauseAfterFirstChunk {

        @Bean
        static BeanPostProcessor pausePostingAfterFirstChunk() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (!(bean instanceof TimeDepositRepository repository)) {
                        return bean;
                    }
                    return new TimeDepositRepository() {
                        @Override
                        public void lockForBalanceUpdate() {
                            repository.lockForBalanceUpdate();
                        }

                        @Override
                        public List<TimeDeposit> findChunkAfter(long afterId, int limit) {
                            return repository.findChunkAfter(afterId, limit);
                        }

                        @Override
                        public void updateBalances(List<TimeDeposit> deposits) {
                            repository.updateBalances(deposits);
                            CountDownLatch written = FIRST_CHUNK_WRITTEN.getAndSet(null);
                            if (written != null) {
                                written.countDown();
                                await(RELEASE_POSTING.get());
                            }
                        }
                    };
                }
            };
        }

        private static void await(CountDownLatch latch) {
            try {
                latch.await(60, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
