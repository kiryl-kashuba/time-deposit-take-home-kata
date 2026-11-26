package org.ikigaidigital;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/** The extension point: a new plan is one policy plus its registration, with no calculator change. */
class InterestPolicyExtensionTest {

    /** Example plan used only here: 7% a year, only after 60 days. */
    private static final class VipInterestPolicy implements InterestPolicy {
        @Override
        public String planType() {
            return "vip";
        }

        @Override
        public double monthlyInterest(TimeDeposit deposit) {
            return deposit.getDays() > 60 ? InterestPolicy.monthlyShareOfAnnualRate(deposit.getBalance(), 0.07) : 0;
        }
    }

    @Test
    void aNewPlanIsPricedByItsOwnPolicyWithoutChangingTheCalculator() {
        TimeDepositCalculator calculator = new TimeDepositCalculator(new InterestPolicyRegistry(List.of(
                new MinimumTermInterestPolicy(new BasicInterestPolicy()),
                new MinimumTermInterestPolicy(new VipInterestPolicy()))));
        TimeDeposit vipBeforeDay61 = new TimeDeposit(1, "vip", 1200.00, 60);
        TimeDeposit vipAfterDay60 = new TimeDeposit(2, "vip", 1200.00, 61);
        TimeDeposit basic = new TimeDeposit(3, "basic", 1000.00, 31);

        calculator.updateBalance(List.of(vipBeforeDay61, vipAfterDay60, basic));

        assertThat(vipBeforeDay61.getBalance()).isEqualTo(1200.00);
        assertThat(vipAfterDay60.getBalance()).isEqualTo(1207.00);
        assertThat(basic.getBalance()).isEqualTo(1000.83);
    }

    @Test
    void registeringTwoPoliciesForOnePlanTypeIsRejected() {
        List<InterestPolicy> duplicates = List.of(new BasicInterestPolicy(), new BasicInterestPolicy());

        assertThatIllegalStateException().isThrownBy(() -> new InterestPolicyRegistry(duplicates));
    }
}
