package org.ikigaidigital.e2e;

import org.ikigaidigital.adapter.in.web.api.model.TimeDepositDto;
import org.ikigaidigital.application.port.in.UpdateAllBalancesUseCase;
import org.ikigaidigital.application.port.out.TimeDepositReadRepository;
import org.ikigaidigital.application.readmodel.TimeDepositView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A posting that commits while GET is between pages must not show up half-applied:
 * GET reads every page from the snapshot taken at its first query.
 */
@Import(ConsistentSnapshotIT.PostingBetweenPages.class)
class ConsistentSnapshotIT extends ApiTestSupport {

    private static final AtomicReference<Runnable> AFTER_NEXT_PAGE = new AtomicReference<>();

    @Test
    void getSeesAPostingThatCommitsBetweenPagesEitherFullyOrNotAtAll() throws Exception {
        for (int id = 1; id <= 250; id++) {
            insertDeposit(id, "basic", "1200.00", 31);
        }

        List<TimeDepositDto> duringPosting = parse(getAllTimeDeposits().getBody());
        List<TimeDepositDto> afterPosting = parse(getAllTimeDeposits().getBody());

        assertThat(duringPosting).hasSize(250).extracting(TimeDepositDto::getBalance)
                .as("first page was read before the posting, so all pages show the old balances")
                .containsOnly(new BigDecimal("1200.00"));
        assertThat(afterPosting).extracting(TimeDepositDto::getBalance).containsOnly(new BigDecimal("1201.00"));
    }

    /** Commits a full posting, on another thread, right after GET has read its first page. */
    @TestConfiguration(proxyBeanMethods = false)
    static class PostingBetweenPages {

        @Bean
        static BeanPostProcessor postAfterFirstPage(ObjectProvider<UpdateAllBalancesUseCase> posting) {
            AFTER_NEXT_PAGE.set(() -> CompletableFuture.runAsync(() -> posting.getObject().updateAllBalances()).join());
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (bean instanceof TimeDepositReadRepository reads) {
                        return (TimeDepositReadRepository) (afterId, limit) -> {
                            List<TimeDepositView> page = reads.findPageAfter(afterId, limit);
                            Runnable hook = AFTER_NEXT_PAGE.getAndSet(null);
                            if (hook != null) {
                                hook.run();
                            }
                            return page;
                        };
                    }
                    return bean;
                }
            };
        }
    }
}
