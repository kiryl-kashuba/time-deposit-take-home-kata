package org.ikigaidigital;

/** Student plan: 3% a year, credited monthly, and nothing after one year. */
public final class StudentInterestPolicy implements InterestPolicy {

    private static final double ANNUAL_RATE = 0.03;

    // Assumption (from the legacy code, more precise than the README's "no interest after
    // 1 year"): a year is 365 days, so interest stops from day 366. No leap-year handling.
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
