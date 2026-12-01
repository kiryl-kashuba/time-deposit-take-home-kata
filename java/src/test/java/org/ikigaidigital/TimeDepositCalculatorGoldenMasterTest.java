package org.ikigaidigital;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.DoubleStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Golden master: the production calculator must produce exactly the same doubles
 * (compared bit by bit) as the verbatim legacy oracle, over a deterministic grid.
 */
class TimeDepositCalculatorGoldenMasterTest {

    private static final List<String> PLAN_TYPES = List.of("basic", "student", "premium", "gold", "Basic");
    private static final int MAX_DAYS = 800;
    private static final long SEED = 20_241_126L;

    @Test
    @DisplayName("every plan x days 0..800 x varied balances, three consecutive monthly runs")
    void gridOfPlansDaysAndBalances() {
        List<TimeDeposit> expected = new ArrayList<>();
        List<TimeDeposit> actual = new ArrayList<>();
        int id = 0;
        for (String planType : PLAN_TYPES) {
            for (int days = 0; days <= MAX_DAYS; days++) {
                for (double balance : balances()) {
                    expected.add(new TimeDeposit(id, planType, balance, days));
                    actual.add(new TimeDeposit(id, planType, balance, days));
                    id++;
                }
            }
        }

        for (int run = 0; run < 3; run++) {
            new LegacyTimeDepositCalculator().updateBalance(expected);
            new TimeDepositCalculator().updateBalance(actual);
            assertIdentical(expected, actual);
        }
    }

    @Test
    @DisplayName("every cent value from 0.00 to 2,000.00 for each plan after the minimum term")
    void exhaustiveCentSweep() {
        List<TimeDeposit> expected = new ArrayList<>();
        List<TimeDeposit> actual = new ArrayList<>();
        int id = 0;
        for (String planType : PLAN_TYPES) {
            for (long cents = 0; cents <= 200_000; cents++) {
                expected.add(new TimeDeposit(id, planType, cents / 100.0, 100));
                actual.add(new TimeDeposit(id, planType, cents / 100.0, 100));
                id++;
            }
        }

        new LegacyTimeDepositCalculator().updateBalance(expected);
        new TimeDepositCalculator().updateBalance(actual);

        assertIdentical(expected, actual);
    }

    private static double[] balances() {
        double[] fixed = {0.00, 0.01, 0.99, 1.00, 1.37, 6.00, 6.02, 18.00, 99.99, 1000.00,
                12_345.67, 1_234_567.00, 9_999_999.99, 1_000_000_000.00, 99_999_999_999_999.99,
                // adversarial: binary fractions, signed zero, negatives, the schema limit and 2^44
                0.1, 0.2, 0.1 + 0.2, -0.0, -0.01, -18.00, -1_000.00,
                9_999_999_999_999.99, 17_592_186_044_415.99};
        Random random = new Random(SEED);
        DoubleStream randomCents = random.longs(25, 0, 10_000_000_000L).mapToDouble(cents -> cents / 100.0);
        return DoubleStream.concat(DoubleStream.of(fixed), randomCents).toArray();
    }

    private static void assertIdentical(List<TimeDeposit> expected, List<TimeDeposit> actual) {
        List<String> mismatches = new ArrayList<>();
        for (int i = 0; i < expected.size(); i++) {
            TimeDeposit e = expected.get(i);
            TimeDeposit a = actual.get(i);
            if (Double.doubleToRawLongBits(e.getBalance()) != Double.doubleToRawLongBits(a.getBalance())) {
                mismatches.add(e.getPlanType() + "/" + e.getDays() + " days: expected " + e.getBalance()
                        + " but was " + a.getBalance());
            }
        }
        assertThat(mismatches).as("deposits whose balance differs from the legacy oracle").isEmpty();
    }
}
