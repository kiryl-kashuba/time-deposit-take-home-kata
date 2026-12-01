package org.ikigaidigital;

public final class StudentInterestPolicy implements InterestPolicy {
    private static final double ANNUAL_RATE = 0.03;

    private static final int LAST_DAY_WITH_INTEREST = 365;

    @Override
    public String planType() {
        return "student";
    }

    @Override
    public double monthlyInterest(TimeDeposit deposit) {
        if (deposit.getDays() > LAST_DAY_WITH_INTEREST) {
            return 0;
        }
        return InterestPolicy.monthlyShareOfAnnualRate(deposit.getBalance(), ANNUAL_RATE);
    }
}
