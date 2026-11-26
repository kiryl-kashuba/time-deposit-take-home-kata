package org.ikigaidigital;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class TimeDepositCalculator {

    private final Map<String, InterestPolicy> policiesByPlanType = Stream.of(
                    new BasicInterestPolicy(),
                    new StudentInterestPolicy(),
                    new PremiumInterestPolicy())
            .collect(Collectors.toMap(InterestPolicy::planType, Function.identity()));

    public void updateBalance(List<TimeDeposit> xs) {
        for (TimeDeposit deposit : xs) {
            double interest = 0;
            if (deposit.getDays() > 30) {
                InterestPolicy policy = policiesByPlanType.get(deposit.getPlanType());
                if (policy != null) {
                    interest = policy.monthlyInterest(deposit);
                }
            }
            double roundedInterest = new BigDecimal(interest).setScale(2, RoundingMode.HALF_UP).doubleValue();
            deposit.setBalance(deposit.getBalance() + roundedInterest);
        }
    }
}
