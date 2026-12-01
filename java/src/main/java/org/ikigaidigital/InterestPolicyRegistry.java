package org.ikigaidigital;

import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class InterestPolicyRegistry {
    private final Map<String, InterestPolicy> policiesByPlanType;

    public InterestPolicyRegistry(Collection<? extends InterestPolicy> policies) {
        this.policiesByPlanType = policies.stream()
                .collect(Collectors.toUnmodifiableMap(InterestPolicy::planType, Function.identity()));
    }

    double monthlyInterest(TimeDeposit deposit) {
        InterestPolicy policy = policiesByPlanType.get(deposit.getPlanType());
        return policy == null ? 0 : policy.monthlyInterest(deposit);
    }
}
