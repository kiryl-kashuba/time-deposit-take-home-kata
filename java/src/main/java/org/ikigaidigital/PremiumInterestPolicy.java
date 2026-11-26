package org.ikigaidigital;

/** Premium plan: 5% a year, credited monthly, starting after 45 days. */
public final class PremiumInterestPolicy implements InterestPolicy {

    private static final double ANNUAL_RATE = 0.05;

    // "Interest starts after 45 days": day 46 is the first day with interest (legacy: days > 45).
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
