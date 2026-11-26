package org.ikigaidigital.bootstrap;

import org.ikigaidigital.TimeDepositCalculator;
import org.ikigaidigital.application.port.in.GetAllTimeDepositsUseCase;
import org.ikigaidigital.application.port.in.UpdateAllBalancesUseCase;
import org.ikigaidigital.application.port.out.TimeDepositReadRepository;
import org.ikigaidigital.application.port.out.TimeDepositRepository;
import org.ikigaidigital.application.service.GetAllTimeDepositsService;
import org.ikigaidigital.application.service.UpdateAllBalancesService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the framework-free domain and application layers into Spring. */
@Configuration
class ApplicationConfiguration {

    /** The same default policy set as {@code new TimeDepositCalculator()} everywhere else. */
    @Bean
    TimeDepositCalculator timeDepositCalculator() {
        return new TimeDepositCalculator();
    }

    @Bean
    UpdateAllBalancesUseCase updateAllBalancesUseCase(TimeDepositRepository repository,
                                                      TimeDepositCalculator calculator,
                                                      TimeDepositProperties properties) {
        return new UpdateAllBalancesService(repository, calculator, properties.chunkSize());
    }

    @Bean
    GetAllTimeDepositsUseCase getAllTimeDepositsUseCase(TimeDepositReadRepository repository,
                                                        TimeDepositProperties properties) {
        return new GetAllTimeDepositsService(repository, properties.chunkSize());
    }
}
