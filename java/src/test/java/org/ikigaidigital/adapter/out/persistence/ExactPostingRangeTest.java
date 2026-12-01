package org.ikigaidigital.adapter.out.persistence;

import org.ikigaidigital.BasicInterestPolicy;
import org.ikigaidigital.InterestPolicy;
import org.ikigaidigital.PremiumInterestPolicy;
import org.ikigaidigital.StudentInterestPolicy;
import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.TimeDepositCalculator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Evidence for the schema limit |balance| < 1e13 (migration V1): below 2^44 a posting computed by the
 * legacy double arithmetic and stored by {@link Money} is exactly "balance + booked interest" in decimal.
 * From 2^44 on that stops being true, because the errors of the double balance, the double interest,
 * their double sum and the final decimal conversion can add up to more than half a cent.
 */
class ExactPostingRangeTest {

    // the plans' own policies, so this test does not repeat (and silently pin) their rates
    private static final List<InterestPolicy> POLICIES =
            List.of(new BasicInterestPolicy(), new StudentInterestPolicy(), new PremiumInterestPolicy());
    private static final int SAMPLES = 300_000;

    @Test
    void belowTwoToTheFortyFourthEveryPostingIsStoredAsExactlyBalancePlusBookedInterest() {
        assertThat(postingsStoredACentOff(0, Math.pow(2, 44), 2024)).isZero();
    }

    @Test
    void justAboveTwoToTheFortyFourthSomePostingsWouldBeStoredACentOffWhichIsWhyTheLimitExists() {
        assertThat(postingsStoredACentOff(Math.pow(2, 44), Math.pow(2, 45), 2024)).isPositive();
    }

    private static int postingsStoredACentOff(double from, double to, long seed) {
        Random random = new Random(seed);
        TimeDepositCalculator calculator = new TimeDepositCalculator();
        int wrong = 0;
        for (int i = 0; i < SAMPLES; i++) {
            BigDecimal balance = BigDecimal.valueOf((long) ((from + random.nextDouble() * (to - from)) * 100), 2);
            InterestPolicy policy = POLICIES.get(i % POLICIES.size());
            TimeDeposit deposit = new TimeDeposit(i, policy.planType(), Money.toDouble(balance), 100);
            // the booked interest, rounded exactly as the calculator rounds it
            BigDecimal bookedInterest = new BigDecimal(policy.monthlyInterest(deposit)).setScale(2, RoundingMode.HALF_UP);

            calculator.updateBalance(List.of(deposit));

            if (Money.toDecimal(deposit.getBalance()).compareTo(balance.add(bookedInterest)) != 0) {
                wrong++;
            }
        }
        return wrong;
    }
}
