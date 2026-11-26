package org.ikigaidigital.bootstrap;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class TimeDepositPropertiesTest {

    @ParameterizedTest
    @ValueSource(ints = {1, 1_000, 10_000})
    void acceptsChunkSizesThatKeepPagingBounded(int chunkSize) {
        assertThat(new TimeDepositProperties(chunkSize).chunkSize()).isEqualTo(chunkSize);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 10_001})
    void rejectsChunkSizesThatWouldBreakPagingAtStartup(int chunkSize) {
        assertThatIllegalArgumentException().isThrownBy(() -> new TimeDepositProperties(chunkSize));
    }
}
