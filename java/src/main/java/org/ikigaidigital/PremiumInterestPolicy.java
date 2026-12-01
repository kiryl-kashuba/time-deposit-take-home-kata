package org.ikigaidigital;

public final class PremiumInterestPolicy implements InterestPolicy {
    private static final double ANNUAL_RATE = 0.05;

    private static final int DAYS_WITHOUT_INTEREST = 45;

    @Override
    public String planType() {
        return "premium";
    }

    @Override
    public double monthlyInterest(TimeDeposit deposit) {
        if (deposit.getDays() <= DAYS_WITHOUT_INTEREST) {
            return 0;
        }
        return InterestPolicy.monthlyShareOfAnnualRate(deposit.getBalance(), ANNUAL_RATE);
    }
}
