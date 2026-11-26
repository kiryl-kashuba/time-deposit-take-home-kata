package org.ikigaidigital.application.readmodel;

import java.math.BigDecimal;
import java.util.List;

/**
 * Read model for the GET use case. The legacy {@code TimeDeposit} cannot carry withdrawals
 * without a breaking change, so reads use this record and the domain class is used for postings.
 */
public record TimeDepositView(int id, String planType, BigDecimal balance, int days, List<WithdrawalView> withdrawals) {

    public TimeDepositView {
        withdrawals = List.copyOf(withdrawals);
    }
}
