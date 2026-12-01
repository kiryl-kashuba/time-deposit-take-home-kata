package org.ikigaidigital.adapter.out.persistence;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.application.port.out.TimeDepositRepository;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
class JdbcTimeDepositRepository implements TimeDepositRepository {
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
