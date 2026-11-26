package org.ikigaidigital;

/**
 * Interest rule of one plan type: the unrounded monthly interest, in the legacy
 * {@code double} arithmetic. Rounding and crediting stay in {@link TimeDepositCalculator}.
 * <p>
 * The input is the whole deposit, not just its balance, so that future rules (tiered rates,
 * rate tables) can use any of its attributes without changing this contract.
 */
public interface InterestPolicy {

    int MONTHS_PER_YEAR = 12;

    String planType();

    double monthlyInterest(TimeDeposit deposit);

    /**
     * {@code balance * annualRate / 12}, in exactly this order. The operation order is part of
     * the booked behaviour: {@code balance * (annualRate / 12)} gives different doubles.
     */
    static double monthlyShareOfAnnualRate(double balance, double annualRate) {
        return balance * annualRate / MONTHS_PER_YEAR;
    }
}
