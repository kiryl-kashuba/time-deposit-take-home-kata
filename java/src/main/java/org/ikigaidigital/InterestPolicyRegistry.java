package org.ikigaidigital;

import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Interest policies keyed by plan type. Plan types are matched case-sensitively, as in the legacy code. */
public final class InterestPolicyRegistry {

    private final Map<String, InterestPolicy> policiesByPlanType;

    /** Two policies for the same plan type are a configuration error and are rejected here. */
    public InterestPolicyRegistry(Collection<? extends InterestPolicy> policies) {
        this.policiesByPlanType = policies.stream()
                .collect(Collectors.toUnmodifiableMap(InterestPolicy::planType, Function.identity()));
    }

    /**
     * Unknown plan types earn no interest and keep their balance, as in the legacy code.
     * A null plan type is invalid input (out of scope); the NOT NULL column keeps it out of the database.
     */
    double monthlyInterest(TimeDeposit deposit) {
        InterestPolicy policy = policiesByPlanType.get(deposit.getPlanType());
        return policy == null ? 0 : policy.monthlyInterest(deposit);
    }
}
