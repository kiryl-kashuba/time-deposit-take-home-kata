package org.ikigaidigital.adapter.out.persistence;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class Money {
    private static final int SCALE = 2;

    private Money() {
    }

    static BigDecimal toDecimal(double amount) {
        return BigDecimal.valueOf(amount).setScale(SCALE, RoundingMode.HALF_UP);
    }

    static double toDouble(BigDecimal amount) {
        return amount.doubleValue();
    }
}
