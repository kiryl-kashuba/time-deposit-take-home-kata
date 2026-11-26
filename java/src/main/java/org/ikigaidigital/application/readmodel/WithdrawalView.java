package org.ikigaidigital.application.readmodel;

import java.math.BigDecimal;
import java.time.LocalDate;

public record WithdrawalView(int id, BigDecimal amount, LocalDate date) {
}
