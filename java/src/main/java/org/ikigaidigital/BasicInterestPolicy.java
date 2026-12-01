package org.ikigaidigital;

public final class BasicInterestPolicy implements InterestPolicy {
    private static final double ANNUAL_RATE = 0.01;

    @Override
    public String planType() {
        return "basic";
    }

    @Override
    public double monthlyInterest(TimeDeposit deposit) {
        return InterestPolicy.monthlyShareOfAnnualRate(deposit.getBalance(), ANNUAL_RATE);
    }
}
