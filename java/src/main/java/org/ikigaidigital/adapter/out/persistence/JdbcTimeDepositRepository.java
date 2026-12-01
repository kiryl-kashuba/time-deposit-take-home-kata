package org.ikigaidigital.adapter.out.persistence;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.application.port.out.TimeDepositRepository;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Spring JDBC rather than JPA: the posting needs explicit keyset queries and JDBC batch
 * updates with bounded memory, and a persistence context would only add dirty checking
 * and first-level-cache growth over millions of rows.
 */
@Repository
class JdbcTimeDepositRepository implements TimeDepositRepository {

    /**
     * Application-wide key of the advisory lock that serializes whole balance-update runs. The
     * FOR NO KEY UPDATE row locks below also make a second run wait today (both runs walk the ids in the same
     * order, so the second blocks on the first chunk until the first commits), but only as a side
     * effect of that order. The advisory lock states the rule explicitly, still holds if chunks are
     * ever processed in another order or in parallel, and stops the second run before it reads anything.
     * It does not block unrelated writers (as LOCK TABLE would) and is released on commit or rollback.
     * Lock order is always: advisory lock, then rows by ascending id, so two runs cannot deadlock.
     */
    private static final long BALANCE_UPDATE_LOCK_KEY = 4_216_001L;

    private static final RowMapper<TimeDeposit> TIME_DEPOSIT = (rs, rowNum) -> new TimeDeposit(
            rs.getInt("id"),
            rs.getString("plan_type"),
            Money.toDouble(rs.getBigDecimal("balance")),
            rs.getInt("days"));

    private final NamedParameterJdbcTemplate jdbc;

    JdbcTimeDepositRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void lockForBalanceUpdate() {
        jdbc.query("SELECT pg_advisory_xact_lock(:key)",
                new MapSqlParameterSource("key", BALANCE_UPDATE_LOCK_KEY),
                rs -> null);
    }

    /**
     * FOR NO KEY UPDATE: every row read here is updated in the same transaction anyway, so locking it
     * at read time costs nothing extra and stops any other writer of a balance from being overwritten
     * between this read and the batch update. Not FOR UPDATE: that mode also conflicts with the
     * FOR KEY SHARE lock a foreign-key check takes, so recording a withdrawal for an already locked
     * deposit would wait for the whole run. The UPDATE of the non-key balance column takes the same
     * FOR NO KEY UPDATE level, so the run never escalates to a lock that blocks withdrawals.
     */
    @Override
    public List<TimeDeposit> findChunkAfter(long afterId, int limit) {
        return jdbc.query("""
                        SELECT id, plan_type, balance, days
                        FROM time_deposits
                        WHERE id > :afterId
                        ORDER BY id
                        LIMIT :limit
                        FOR NO KEY UPDATE""",
                new MapSqlParameterSource().addValue("afterId", afterId).addValue("limit", limit),
                TIME_DEPOSIT);
    }

    @Override
    public void updateBalances(List<TimeDeposit> deposits) {
        SqlParameterSource[] batch = deposits.stream()
                .map(deposit -> new MapSqlParameterSource()
                        .addValue("id", deposit.getId())
                        .addValue("balance", Money.toDecimal(deposit.getBalance())))
                .toArray(SqlParameterSource[]::new);
        jdbc.batchUpdate("UPDATE time_deposits SET balance = :balance WHERE id = :id", batch);
    }
}
