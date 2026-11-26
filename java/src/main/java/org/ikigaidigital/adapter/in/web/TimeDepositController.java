package org.ikigaidigital.adapter.in.web;

import org.ikigaidigital.adapter.in.web.api.TimeDepositsApi;
import org.ikigaidigital.adapter.in.web.api.model.TimeDepositDto;
import org.ikigaidigital.adapter.in.web.api.model.WithdrawalDto;
import org.ikigaidigital.application.port.in.GetAllTimeDepositsUseCase;
import org.ikigaidigital.application.port.in.UpdateAllBalancesUseCase;
import org.ikigaidigital.application.readmodel.TimeDepositView;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Implements the interface generated from src/main/resources/openapi/time-deposits.yaml. */
@RestController
class TimeDepositController implements TimeDepositsApi {

    private final GetAllTimeDepositsUseCase getAllTimeDeposits;
    private final UpdateAllBalancesUseCase updateAllBalances;

    TimeDepositController(GetAllTimeDepositsUseCase getAllTimeDeposits, UpdateAllBalancesUseCase updateAllBalances) {
        this.getAllTimeDeposits = getAllTimeDeposits;
        this.updateAllBalances = updateAllBalances;
    }

    @Override
    public ResponseEntity<List<TimeDepositDto>> getAllTimeDeposits() {
        return ResponseEntity.ok(getAllTimeDeposits.getAllTimeDeposits().stream()
                .map(TimeDepositController::toDto)
                .toList());
    }

    @Override
    public ResponseEntity<Void> updateAllBalances() {
        updateAllBalances.updateAllBalances();
        return ResponseEntity.noContent().build();
    }

    private static TimeDepositDto toDto(TimeDepositView view) {
        return new TimeDepositDto(view.id(), view.planType(), view.balance(), view.days(),
                view.withdrawals().stream()
                        .map(w -> new WithdrawalDto(w.id(), w.amount(), w.date()))
                        .toList());
    }
}
