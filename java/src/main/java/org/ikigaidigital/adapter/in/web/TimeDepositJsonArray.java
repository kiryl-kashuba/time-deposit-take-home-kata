package org.ikigaidigital.adapter.in.web;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializable;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.jsontype.TypeSerializer;
import org.ikigaidigital.adapter.in.web.api.model.TimeDepositDto;
import org.ikigaidigital.adapter.in.web.api.model.WithdrawalDto;
import org.ikigaidigital.application.port.in.GetAllTimeDepositsUseCase;
import org.ikigaidigital.application.readmodel.TimeDepositView;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * The GET response body: the {@code TimeDepositList} array of time-deposits.yaml (mapped to this class
 * with the generator's schemaMappings), written to the response while it is being read, one page at a
 * time. Memory stays bounded by one page, whatever the size of the portfolio.
 * <p>
 * Trade-off: the 200 status is sent before the last page is read, so a database failure in the middle
 * of the stream truncates the body (invalid JSON for the client) instead of becoming a 500.
 */
public final class TimeDepositJsonArray implements JsonSerializable {

    private final GetAllTimeDepositsUseCase timeDeposits;

    TimeDepositJsonArray(GetAllTimeDepositsUseCase timeDeposits) {
        this.timeDeposits = timeDeposits;
    }

    @Override
    public void serialize(JsonGenerator generator, SerializerProvider serializers) throws IOException {
        generator.writeStartArray();
        try {
            timeDeposits.forEachTimeDeposit(view -> write(toDto(view), generator, serializers));
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        generator.writeEndArray();
    }

    @Override
    public void serializeWithType(JsonGenerator generator, SerializerProvider serializers, TypeSerializer typeSerializer)
            throws IOException {
        serialize(generator, serializers);
    }

    private static void write(TimeDepositDto dto, JsonGenerator generator, SerializerProvider serializers) {
        try {
            serializers.defaultSerializeValue(dto, generator);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static TimeDepositDto toDto(TimeDepositView view) {
        return new TimeDepositDto(view.id(), view.planType(), view.balance(), view.days(),
                view.withdrawals().stream()
                        .map(w -> new WithdrawalDto(w.id(), w.amount(), w.date()))
                        .toList());
    }
}
