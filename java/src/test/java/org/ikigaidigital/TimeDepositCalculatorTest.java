package org.ikigaidigital;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Characterization tests: they pin the booked behaviour of {@link TimeDepositCalculator},
 * including its floating-point quirks. Expected values are exact doubles.
 */
class TimeDepositCalculatorTest {

    private final TimeDepositCalculator calculator = new TimeDepositCalculator();

    private double balanceAfterUpdate(String planType, double balance, int days) {
        TimeDeposit deposit = new TimeDeposit(1, planType, balance, days);
        calculator.updateBalance(List.of(deposit));
        return deposit.getBalance();
    }

    @Nested
    @DisplayName("no interest is paid while days <= 30, for every plan")
    class MinimumTerm {

        @ParameterizedTest(name = "{0} plan at {1} days keeps 1000.00")
        @CsvSource({
                "basic,   0", "basic,   29", "basic,   30",
                "student, 0", "student, 29", "student, 30",
                "premium, 0", "premium, 29", "premium, 30"
        })
        void noInterestUpToDay30(String planType, int days) {
            assertThat(balanceAfterUpdate(planType, 1000.00, days)).isEqualTo(1000.00);
        }
    }

    @Nested
    @DisplayName("basic plan: 1% a year, paid monthly, from day 31")
    class BasicPlan {

        @ParameterizedTest(name = "basic at {0} days -> {1}")
        @CsvSource({
                "29,  1000.00",
                "30,  1000.00",
                "31,  1000.83",
                "45,  1000.83",
                "46,  1000.83",
                "365, 1000.83",
                "366, 1000.83",
                "800, 1000.83"
        })
        void boundaries(int days, double expected) {
            assertThat(balanceAfterUpdate("basic", 1000.00, days)).isEqualTo(expected);
        }

        @Test
        void largeBalanceFromTheOriginalExample() {
            assertThat(balanceAfterUpdate("basic", 1234567.00, 45)).isEqualTo(1235595.81);
        }
    }

    @Nested
    @DisplayName("student plan: 3% a year, paid monthly, from day 31 while days < 366")
    class StudentPlan {

        @ParameterizedTest(name = "student at {0} days -> {1}")
        @CsvSource({
                "29,  1000.00",
                "30,  1000.00",
                "31,  1002.50",
                "45,  1002.50",
                "46,  1002.50",
                "364, 1002.50",
                "365, 1002.50",
                "366, 1000.00",
                "800, 1000.00"
        })
        void boundaries(int days, double expected) {
            assertThat(balanceAfterUpdate("student", 1000.00, days)).isEqualTo(expected);
        }
    }

    @Nested
    @DisplayName("premium plan: 5% a year, paid monthly, only when days > 45")
    class PremiumPlan {

        @ParameterizedTest(name = "premium at {0} days -> {1}")
        @CsvSource({
                "29,  1000.00",
                "30,  1000.00",
                "31,  1000.00",
                "44,  1000.00",
                "45,  1000.00",
                "46,  1004.17",
                "365, 1004.17",
                "366, 1004.17",
                "800, 1004.17"
        })
        void boundaries(int days, double expected) {
            assertThat(balanceAfterUpdate("premium", 1000.00, days)).isEqualTo(expected);
        }
    }

    @Nested
    @DisplayName("unknown plan types earn nothing")
    class UnknownPlan {

        @ParameterizedTest(name = "plan type \"{0}\" keeps its balance")
        @ValueSource(strings = {"gold", "", "Basic", "PREMIUM", " student"})
        void balanceUnchanged(String planType) {
            assertThat(balanceAfterUpdate(planType, 1000.00, 100)).isEqualTo(1000.00);
        }
    }

    @Nested
    @DisplayName("zero balance")
    class ZeroBalance {

        @ParameterizedTest(name = "{0} plan keeps a zero balance at zero")
        @ValueSource(strings = {"basic", "student", "premium"})
        void staysZero(String planType) {
            assertThat(balanceAfterUpdate(planType, 0.00, 100)).isEqualTo(0.00);
        }
    }

    @Nested
    @DisplayName("interest is rounded HALF_UP to cents on the exact binary value of the double")
    class Rounding {

        @Test
        void basicOn6RoundsUpBecauseTheDoubleIsJustAboveHalfACent() {
            // 6 * 0.01 / 12 = 0.005000000000000000104... as a double
            assertThat(balanceAfterUpdate("basic", 6.00, 100)).isEqualTo(6.01);
        }

        @Test
        void basicOn18RoundsDownBecauseTheDoubleIsJustBelowOneAndAHalfCents() {
            // 18 * 0.01 / 12 = 0.01499999999999999944... as a double: 0.01 is booked, not 0.02
            assertThat(balanceAfterUpdate("basic", 18.00, 100)).isEqualTo(18.01);
        }

        @Test
        void studentOn6RoundsDownBecauseTheDoubleIsJustBelowOneAndAHalfCents() {
            assertThat(balanceAfterUpdate("student", 6.00, 100)).isEqualTo(6.01);
        }

        @Test
        void premiumOn18RoundsDownBecauseTheDoubleIsJustBelowSevenAndAHalfCents() {
            assertThat(balanceAfterUpdate("premium", 18.00, 100)).isEqualTo(18.07);
        }

        @Test
        void interestBelowHalfACentIsNotPaid() {
            assertThat(balanceAfterUpdate("premium", 0.01, 100)).isEqualTo(0.01);
        }

        @Test
        void theNewBalanceIsADoubleSumAndNeedNotBeAWholeCentValue() {
            // 6.02 + 0.01 in double arithmetic; storage must round this back to cents
            assertThat(balanceAfterUpdate("basic", 6.02, 100)).isEqualTo(6.029999999999999);
        }
    }

    @Test
    @DisplayName("every deposit in the list is updated in place, in one call")
    void updatesEveryDepositInPlace() {
        TimeDeposit basic = new TimeDeposit(1, "basic", 1000.00, 31);
        TimeDeposit student = new TimeDeposit(2, "student", 1000.00, 366);
        TimeDeposit premium = new TimeDeposit(3, "premium", 1000.00, 46);
        TimeDeposit unknown = new TimeDeposit(4, "gold", 1000.00, 100);
        List<TimeDeposit> deposits = List.of(basic, student, premium, unknown);

        calculator.updateBalance(deposits);

        assertThat(deposits).containsExactly(basic, student, premium, unknown);
        assertThat(deposits)
                .extracting(TimeDeposit::getId, TimeDeposit::getPlanType, TimeDeposit::getBalance, TimeDeposit::getDays)
                .containsExactly(
                        tuple(1, "basic", 1000.83, 31),
                        tuple(2, "student", 1000.00, 366),
                        tuple(3, "premium", 1004.17, 46),
                        tuple(4, "gold", 1000.00, 100));
    }
}
