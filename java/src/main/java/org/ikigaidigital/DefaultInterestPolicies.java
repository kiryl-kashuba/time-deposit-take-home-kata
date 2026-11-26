package org.ikigaidigital;

import java.util.stream.Stream;

/**
 * The plans the bank offers today. Adding a plan means writing one {@link InterestPolicy}
 * and adding it here; the calculator does not change.
 */
public final class DefaultInterestPolicies {

    private DefaultInterestPolicies() {
    }

    public static InterestPolicyRegistry registry() {
        return new InterestPolicyRegistry(Stream.<InterestPolicy>of(
                        new BasicInterestPolicy(),
                        new StudentInterestPolicy(),
                        new PremiumInterestPolicy())
                // README: "No interest is applied for the first 30 days for any existing plans."
                .map(MinimumTermInterestPolicy::new)
                .toList());
    }
}
