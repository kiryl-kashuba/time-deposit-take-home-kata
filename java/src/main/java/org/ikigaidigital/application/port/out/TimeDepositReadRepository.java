package org.ikigaidigital.application.port.out;

import org.ikigaidigital.application.readmodel.TimeDepositView;

import java.util.List;

public interface TimeDepositReadRepository {
    List<TimeDepositView> findPageAfter(long afterId, int limit);
}
