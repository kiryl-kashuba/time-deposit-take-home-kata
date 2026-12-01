package org.ikigaidigital;

public interface InterestPolicy {
    int MONTHS_PER_YEAR = 12;

    String planType();

    double monthlyInterest(TimeDeposit deposit);

    static double monthlyShareOfAnnualRate(double balance, double annualRate) {
        return balance * annualRate / MONTHS_PER_YEAR;
    }
}
