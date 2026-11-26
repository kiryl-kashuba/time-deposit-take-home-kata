package org.ikigaidigital.e2e;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.ikigaidigital.adapter.in.web.api.model.TimeDepositDto;
import org.ikigaidigital.bootstrap.TimeDepositApplication;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** The whole application over HTTP, against PostgreSQL in Testcontainers. Small chunks force paging. */
@SpringBootTest(classes = TimeDepositApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "time-deposits.chunk-size=100")
@Import(TestcontainersConfiguration.class)
abstract class ApiTestSupport {

    @LocalServerPort
    private int port;

    @Autowired
    protected JdbcClient jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    protected RestClient http;

    @BeforeEach
    void resetDatabaseAndClient() {
        http = RestClient.create("http://localhost:" + port);
        jdbc.sql("TRUNCATE withdrawals, time_deposits").update();
    }

    protected ResponseEntity<String> getAllTimeDeposits() {
        return http.get().uri("/time-deposits").retrieve().toEntity(String.class);
    }

    protected ResponseEntity<Void> updateAllBalances() {
        return http.post().uri("/time-deposits/balance-updates").retrieve().toBodilessEntity();
    }

    protected List<TimeDepositDto> parse(String json) throws Exception {
        return List.of(objectMapper.readValue(json, TimeDepositDto[].class));
    }

    protected void insertDeposit(int id, String planType, String balance, int days) {
        jdbc.sql("INSERT INTO time_deposits (id, plan_type, balance, days) VALUES (?, ?, ?, ?)")
                .params(id, planType, new BigDecimal(balance), days)
                .update();
    }

    protected void insertWithdrawal(int id, int depositId, String amount, LocalDate date) {
        jdbc.sql("INSERT INTO withdrawals (id, time_deposit_id, amount, date) VALUES (?, ?, ?, ?)")
                .params(id, depositId, new BigDecimal(amount), date)
                .update();
    }

    protected List<BigDecimal> storedBalances() {
        return jdbc.sql("SELECT balance FROM time_deposits ORDER BY id").query(BigDecimal.class).list();
    }
}
