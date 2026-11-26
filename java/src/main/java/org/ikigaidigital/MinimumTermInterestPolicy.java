package org.ikigaidigital;

/**
 * Cross-cutting rule, stated once: no interest is paid during the first 30 days.
 * It decorates a plan's own policy, so a plan states only what is specific to it.
 * <p>
 * The README limits the rule to "existing plans", so it is applied per plan at
 * registration (see {@link DefaultInterestPolicies}) instead of inside the calculator.
 * A future plan may opt out by not being wrapped.
 */
public final class MinimumTermInterestPolicy implements InterestPolicy {

    // Legacy: days > 30, so day 31 is the first day with interest.
    private static final int DAYS_WITHOUT_INTEREST = 30;

    private final InterestPolicy delegate;

    public MinimumTermInterestPolicy(InterestPolicy delegate) {
        this.delegate = delegate;
    }

    @Override
    public String planType() {
        return delegate.planType();
    }

    @Override
    public double monthlyInterest(TimeDeposit deposit) {
        if (deposit.getDays() <= DAYS_WITHOUT_INTEREST) {
            return 0;
        }
        return delegate.monthlyInterest(deposit);
    }
}
