package org.ikigaidigital.adapter.out.persistence;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Conversion between the legacy {@code Double} domain and {@code DECIMAL(19,2)} columns. */
final class Money {

    private static final int SCALE = 2;

    private Money() {
    }

    /**
     * The legacy calculator produces a double sum that is not always a whole cent
     * (e.g. 6.02 + 0.01 = 6.029999999999999), so the stored value is rounded to cents.
     * {@code BigDecimal.valueOf} starts from the shortest decimal that identifies the double,
     * which is the value the calculator meant; HALF_UP matches the calculator's own rounding.
     */
    static BigDecimal toDecimal(double amount) {
        return BigDecimal.valueOf(amount).setScale(SCALE, RoundingMode.HALF_UP);
    }

    static double toDouble(BigDecimal amount) {
        return amount.doubleValue();
    }
}
