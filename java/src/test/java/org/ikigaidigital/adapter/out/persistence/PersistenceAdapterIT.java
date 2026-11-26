package org.ikigaidigital.adapter.out.persistence;

import org.flywaydb.core.Flyway;
import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.application.readmodel.TimeDepositView;
import org.ikigaidigital.application.readmodel.WithdrawalView;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** The persistence adapter against a real PostgreSQL with the real Flyway migrations. */
@Testcontainers
class PersistenceAdapterIT {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static PGSimpleDataSource dataSource;
    private static final AtomicInteger STATEMENTS = new AtomicInteger();

    private NamedParameterJdbcTemplate jdbc;
    private JdbcTimeDepositRepository repository;
    private JdbcTimeDepositReadRepository readRepository;

    @BeforeAll
    static void migrate() {
        dataSource = new PGSimpleDataSource();
        dataSource.setUrl(POSTGRES.getJdbcUrl());
        dataSource.setUser(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).load().migrate();
    }

    @BeforeEach
    void setUp() {
        jdbc = new NamedParameterJdbcTemplate(new StatementCountingDataSource(dataSource));
        jdbc.getJdbcOperations().execute("TRUNCATE withdrawals, time_deposits");
        repository = new JdbcTimeDepositRepository(jdbc);
        readRepository = new JdbcTimeDepositReadRepository(jdbc);
        STATEMENTS.set(0);
    }

    @Test
    void keysetChunksCoverEveryRowOnceWhenTheCountIsNotAMultipleOfTheChunkSize() {
        insertDeposits(2_503);

        List<Integer> chunkSizes = new ArrayList<>();
        List<Integer> ids = new ArrayList<>();
        long afterId = Long.MIN_VALUE;
        List<TimeDeposit> chunk;
        do {
            chunk = repository.findChunkAfter(afterId, 1_000);
            chunkSizes.add(chunk.size());
            chunk.forEach(d -> ids.add(d.getId()));
            afterId = chunk.isEmpty() ? afterId : chunk.get(chunk.size() - 1).getId();
        } while (!chunk.isEmpty());

        assertThat(chunkSizes).containsExactly(1_000, 1_000, 503, 0);
        assertThat(ids).hasSize(2_503).doesNotHaveDuplicates().isSorted();
    }

    @Test
    void readsDecimalColumnsIntoTheLegacyDomain() {
        insertDeposit(1, "premium", "1234567.89", 46);

        assertThat(repository.findChunkAfter(Long.MIN_VALUE, 10))
                .singleElement()
                .satisfies(d -> {
                    assertThat(d.getId()).isEqualTo(1);
                    assertThat(d.getPlanType()).isEqualTo("premium");
                    assertThat(d.getBalance()).isEqualTo(1234567.89);
                    assertThat(d.getDays()).isEqualTo(46);
                });
    }

    @Test
    void writesAllBalancesOfAChunkInOneBatchRoundedHalfUpToCents() {
        insertDeposit(1, "basic", "6.02", 100);
        insertDeposit(2, "basic", "1000.00", 100);
        insertDeposit(3, "basic", "50.00", 100);
        STATEMENTS.set(0);

        repository.updateBalances(List.of(
                new TimeDeposit(1, "basic", 6.029999999999999, 100),
                new TimeDeposit(2, "basic", 1000.83, 100)));

        assertThat(STATEMENTS.get()).as("one prepared statement for the whole batch").isEqualTo(1);
        assertThat(storedBalances()).containsExactly(
                new BigDecimal("6.03"), new BigDecimal("1000.83"), new BigDecimal("50.00"));
    }

    @Test
    void readPagesLoadEachDepositWithItsOwnWithdrawalsUsingTwoQueriesPerPage() {
        insertDeposit(1, "basic", "100.00", 10);
        insertDeposit(2, "student", "200.00", 20);
        insertDeposit(3, "premium", "300.00", 30);
        insertWithdrawal(10, 1, "1.50", LocalDate.of(2024, 1, 31));
        insertWithdrawal(11, 1, "2.00", LocalDate.of(2024, 2, 29));
        insertWithdrawal(12, 3, "3.25", LocalDate.of(2024, 3, 1));
        STATEMENTS.set(0);

        List<TimeDepositView> page = readRepository.findPageAfter(Long.MIN_VALUE, 1_000);

        assertThat(STATEMENTS.get()).isEqualTo(2);
        assertThat(page).containsExactly(
                new TimeDepositView(1, "basic", new BigDecimal("100.00"), 10, List.of(
                        new WithdrawalView(10, new BigDecimal("1.50"), LocalDate.of(2024, 1, 31)),
                        new WithdrawalView(11, new BigDecimal("2.00"), LocalDate.of(2024, 2, 29)))),
                new TimeDepositView(2, "student", new BigDecimal("200.00"), 20, List.of()),
                new TimeDepositView(3, "premium", new BigDecimal("300.00"), 30, List.of(
                        new WithdrawalView(12, new BigDecimal("3.25"), LocalDate.of(2024, 3, 1)))));
    }

    @Test
    void readPagesFollowTheKeyset() {
        insertDeposits(5);

        assertThat(readRepository.findPageAfter(2, 2)).extracting(TimeDepositView::id).containsExactly(3, 4);
        assertThat(readRepository.findPageAfter(5, 2)).isEmpty();
    }

    @Test
    void theBalanceUpdateLockIsHeldUntilTheOwningTransactionEnds() throws Exception {
        TransactionTemplate transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        JdbcTimeDepositRepository plainRepository = new JdbcTimeDepositRepository(new NamedParameterJdbcTemplate(dataSource));
        CountDownLatch firstHoldsLock = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);

        CompletableFuture<Void> first = CompletableFuture.runAsync(() -> transactions.executeWithoutResult(status -> {
            plainRepository.lockForBalanceUpdate();
            firstHoldsLock.countDown();
            await(releaseFirst);
        }));
        assertThat(firstHoldsLock.await(10, TimeUnit.SECONDS)).isTrue();
        CompletableFuture<Void> second = CompletableFuture.runAsync(() ->
                transactions.executeWithoutResult(status -> plainRepository.lockForBalanceUpdate()));

        Thread.sleep(500);
        assertThat(second).as("second run waits while the first holds the lock").isNotDone();

        releaseFirst.countDown();
        first.get(10, TimeUnit.SECONDS);
        second.get(10, TimeUnit.SECONDS);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void insertDeposits(int count) {
        SqlParameterSource[] rows = IntStream.rangeClosed(1, count)
                .mapToObj(id -> new MapSqlParameterSource()
                        .addValue("id", id).addValue("planType", "basic")
                        .addValue("balance", new BigDecimal("100.00")).addValue("days", 40))
                .toArray(SqlParameterSource[]::new);
        jdbc.batchUpdate("INSERT INTO time_deposits (id, plan_type, balance, days) VALUES (:id, :planType, :balance, :days)", rows);
    }

    private void insertDeposit(int id, String planType, String balance, int days) {
        jdbc.update("INSERT INTO time_deposits (id, plan_type, balance, days) VALUES (:id, :planType, :balance, :days)",
                new MapSqlParameterSource().addValue("id", id).addValue("planType", planType)
                        .addValue("balance", new BigDecimal(balance)).addValue("days", days));
    }

    private void insertWithdrawal(int id, int depositId, String amount, LocalDate date) {
        jdbc.update("INSERT INTO withdrawals (id, time_deposit_id, amount, date) VALUES (:id, :depositId, :amount, :date)",
                new MapSqlParameterSource().addValue("id", id).addValue("depositId", depositId)
                        .addValue("amount", new BigDecimal(amount)).addValue("date", date));
    }

    private List<BigDecimal> storedBalances() {
        return jdbc.getJdbcOperations().queryForList("SELECT balance FROM time_deposits ORDER BY id", BigDecimal.class);
    }

    /** Counts prepared statements, to prove batch writes and the absence of N+1 reads. */
    private static final class StatementCountingDataSource extends DelegatingDataSource {

        StatementCountingDataSource(javax.sql.DataSource target) {
            super(target);
        }

        @Override
        public Connection getConnection() throws java.sql.SQLException {
            Connection connection = super.getConnection();
            return (Connection) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Connection.class},
                    (proxy, method, args) -> {
                        if (method.getName().equals("prepareStatement")) {
                            STATEMENTS.incrementAndGet();
                        }
                        try {
                            return method.invoke(connection, args);
                        } catch (java.lang.reflect.InvocationTargetException e) {
                            throw e.getCause();
                        }
                    });
        }
    }
}
