package org.ikigaidigital.adapter.out.persistence;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.TimeDepositCalculator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Evidence for the schema limit |balance| < 1e13 (migration V1): within it, a posting computed by the
 * legacy double arithmetic and stored by {@link Money} is exactly "balance + booked interest" in decimal.
 * Above 2^44 that stops being true, because the errors of the double balance, the double interest and
 * their double sum can add up to more than half a cent.
 */
class ExactPostingRangeTest {

    private static final String[] PLANS = {"basic", "student", "premium"};
    private static final double[] ANNUAL_RATES = {0.01, 0.03, 0.05};
    private static final int SAMPLES = 300_000;

    @Test
    void belowTheSchemaLimitEveryPostingIsStoredAsExactlyBalancePlusBookedInterest() {
        assertThat(postingsStoredACentOff(0, 1e13, 2024)).isZero();
    }

    @Test
    void aboveTwoToTheFortyFifthSomePostingsWouldBeStoredACentOffWhichIsWhyTheLimitExists() {
        assertThat(postingsStoredACentOff(Math.pow(2, 45), Math.pow(2, 46), 2024)).isPositive();
    }

    private static int postingsStoredACentOff(double from, double to, long seed) {
        Random random = new Random(seed);
        TimeDepositCalculator calculator = new TimeDepositCalculator();
        int wrong = 0;
        for (int i = 0; i < SAMPLES; i++) {
            BigDecimal balance = BigDecimal.valueOf((long) ((from + random.nextDouble() * (to - from)) * 100), 2);
            int plan = i % PLANS.length;
            TimeDeposit deposit = new TimeDeposit(i, PLANS[plan], Money.toDouble(balance), 100);

            calculator.updateBalance(List.of(deposit));

            // the booked interest, exactly as the legacy calculator rounds it
            BigDecimal bookedInterest = new BigDecimal(balance.doubleValue() * ANNUAL_RATES[plan] / 12)
                    .setScale(2, RoundingMode.HALF_UP);
            if (Money.toDecimal(deposit.getBalance()).compareTo(balance.add(bookedInterest)) != 0) {
                wrong++;
            }
        }
        return wrong;
    }
}
