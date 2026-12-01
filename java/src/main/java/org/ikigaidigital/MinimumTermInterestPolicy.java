package org.ikigaidigital;

public final class MinimumTermInterestPolicy implements InterestPolicy {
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
