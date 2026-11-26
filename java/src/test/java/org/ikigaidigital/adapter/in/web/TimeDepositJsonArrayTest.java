package org.ikigaidigital.adapter.in.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.ikigaidigital.application.port.in.GetAllTimeDepositsUseCase;
import org.ikigaidigital.application.readmodel.TimeDepositView;
import org.ikigaidigital.application.readmodel.WithdrawalView;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TimeDepositJsonArrayTest {

    private final ObjectMapper mapper = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    @Test
    void writesTheDepositsAsTheContractsJsonArray() throws Exception {
        GetAllTimeDepositsUseCase deposits = action -> action.accept(new TimeDepositView(7, "basic",
                new BigDecimal("1000.83"), 31, List.of(new WithdrawalView(3, new BigDecimal("10.00"), LocalDate.of(2024, 1, 31)))));

        String json = mapper.writeValueAsString(new TimeDepositJsonArray(deposits));

        assertThat(json).isEqualTo("[{\"id\":7,\"planType\":\"basic\",\"balance\":1000.83,\"days\":31,"
                + "\"withdrawals\":[{\"id\":3,\"amount\":10.00,\"date\":\"2024-01-31\"}]}]");
    }

    @Test
    void aClientThatGoesAwayEndsTheStreamWithTheOriginalIOException() {
        GetAllTimeDepositsUseCase manyDeposits = action -> IntStream.rangeClosed(1, 10_000).forEach(id ->
                action.accept(new TimeDepositView(id, "basic", new BigDecimal("1000.00"), 31, List.of())));
        OutputStream disconnectedClient = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw new IOException("connection reset by peer");
            }
        };

        assertThatThrownBy(() -> mapper.writeValue(disconnectedClient, new TimeDepositJsonArray(manyDeposits)))
                .isInstanceOf(IOException.class)
                .hasMessage("connection reset by peer");
    }

    @Test
    void aReadFailureIsRethrownUnchanged() {
        IllegalStateException databaseDown = new IllegalStateException("Could not open JDBC Connection");
        GetAllTimeDepositsUseCase failing = action -> {
            throw databaseDown;
        };

        assertThatThrownBy(() -> mapper.writeValueAsString(new TimeDepositJsonArray(failing))).hasRootCause(databaseDown);
    }
}
