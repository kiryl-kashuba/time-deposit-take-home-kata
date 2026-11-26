package org.ikigaidigital.adapter.out.persistence;

import org.ikigaidigital.application.port.out.TimeDepositReadRepository;
import org.ikigaidigital.application.readmodel.TimeDepositView;
import org.ikigaidigital.application.readmodel.WithdrawalView;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Two queries per page, whatever the page size: deposits, then all their withdrawals. */
@Repository
class JdbcTimeDepositReadRepository implements TimeDepositReadRepository {

    private final NamedParameterJdbcTemplate jdbc;

    JdbcTimeDepositReadRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<TimeDepositView> findPageAfter(long afterId, int limit) {
        List<DepositRow> deposits = jdbc.query("""
                        SELECT id, plan_type, balance, days
                        FROM time_deposits
                        WHERE id > :afterId
                        ORDER BY id
                        LIMIT :limit""",
                new MapSqlParameterSource().addValue("afterId", afterId).addValue("limit", limit),
                (rs, rowNum) -> new DepositRow(
                        rs.getInt("id"), rs.getString("plan_type"), rs.getBigDecimal("balance"), rs.getInt("days")));
        if (deposits.isEmpty()) {
            return List.of();
        }

        Map<Integer, List<WithdrawalView>> withdrawalsByDeposit = jdbc.query("""
                                SELECT id, time_deposit_id, amount, date
                                FROM withdrawals
                                WHERE time_deposit_id IN (:ids)
                                ORDER BY time_deposit_id, id""",
                        new MapSqlParameterSource("ids", deposits.stream().map(DepositRow::id).toList()),
                        (rs, rowNum) -> new WithdrawalRow(rs.getInt("time_deposit_id"), new WithdrawalView(
                                rs.getInt("id"), rs.getBigDecimal("amount"), rs.getObject("date", LocalDate.class))))
                .stream()
                .collect(Collectors.groupingBy(WithdrawalRow::timeDepositId,
                        Collectors.mapping(WithdrawalRow::withdrawal, Collectors.toList())));

        return deposits.stream()
                .map(d -> new TimeDepositView(d.id(), d.planType(), d.balance(), d.days(),
                        withdrawalsByDeposit.getOrDefault(d.id(), List.of())))
                .toList();
    }

    private record DepositRow(int id, String planType, BigDecimal balance, int days) {
    }

    private record WithdrawalRow(int timeDepositId, WithdrawalView withdrawal) {
    }
}
