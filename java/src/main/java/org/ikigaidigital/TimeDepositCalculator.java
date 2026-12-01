package org.ikigaidigital;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public class TimeDepositCalculator {
    private final InterestPolicyRegistry interestPolicies;

    public TimeDepositCalculator() {
        this(DefaultInterestPolicies.registry());
    }

    public TimeDepositCalculator(InterestPolicyRegistry interestPolicies) {
        this.interestPolicies = interestPolicies;
    }

    public void updateBalance(List<TimeDeposit> xs) {
        for (TimeDeposit deposit : xs) {
            double interest = interestPolicies.monthlyInterest(deposit);

            // Booked legacy behaviour, kept bit-for-bit: new BigDecimal(double) rounds the exact binary value.
            double roundedInterest = new BigDecimal(interest).setScale(2, RoundingMode.HALF_UP).doubleValue();
            deposit.setBalance(deposit.getBalance() + roundedInterest);
        }
    }
}
