package org.ikigaidigital.application.port.in;

import org.ikigaidigital.application.readmodel.TimeDepositView;

import java.util.List;

public interface GetAllTimeDepositsUseCase {

    /** All time deposits with their withdrawals, ordered by id, from one consistent snapshot. */
    List<TimeDepositView> getAllTimeDeposits();
}
