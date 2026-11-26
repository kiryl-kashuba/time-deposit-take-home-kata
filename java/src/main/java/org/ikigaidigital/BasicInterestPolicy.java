package org.ikigaidigital;

/** Basic plan: 1% a year, credited monthly. */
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
