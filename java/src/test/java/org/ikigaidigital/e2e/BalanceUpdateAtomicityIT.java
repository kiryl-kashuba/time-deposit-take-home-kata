package org.ikigaidigital.e2e;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpServerErrorException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/** A posting that fails in a later chunk must leave every balance untouched: all or nothing. */
class BalanceUpdateAtomicityIT extends ApiTestSupport {

    private static final int POISONED_ID = 250;

    @AfterEach
    void removeFailureTrigger() {
        jdbc.sql("DROP TRIGGER IF EXISTS fail_posting ON time_deposits").update();
        jdbc.sql("DROP FUNCTION IF EXISTS fail_posting()").update();
    }

    @Test
    void aFailureInTheThirdChunkRollsBackTheFirstTwo() {
        for (int id = 1; id <= 300; id++) {
            insertDeposit(id, "basic", "1200.00", 31);
        }
        jdbc.sql("""
                CREATE FUNCTION fail_posting() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN
                    IF NEW.id = %d THEN RAISE EXCEPTION 'simulated failure in chunk 3'; END IF;
                    RETURN NEW;
                END $$""".formatted(POISONED_ID)).update();
        jdbc.sql("CREATE TRIGGER fail_posting BEFORE UPDATE ON time_deposits FOR EACH ROW EXECUTE FUNCTION fail_posting()")
                .update();

        assertThatExceptionOfType(HttpServerErrorException.class).isThrownBy(this::updateAllBalances);

        assertThat(storedBalances()).hasSize(300).containsOnly(new BigDecimal("1200.00"));
    }
}
