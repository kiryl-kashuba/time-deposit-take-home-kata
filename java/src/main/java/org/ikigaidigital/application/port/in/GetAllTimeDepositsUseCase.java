package org.ikigaidigital.application.port.in;

import org.ikigaidigital.application.readmodel.TimeDepositView;

import java.util.function.Consumer;

public interface GetAllTimeDepositsUseCase {
    void forEachTimeDeposit(Consumer<TimeDepositView> action);
}
