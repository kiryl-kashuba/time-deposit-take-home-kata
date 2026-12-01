package org.ikigaidigital;

import java.util.stream.Stream;

public final class DefaultInterestPolicies {
    private DefaultInterestPolicies() {
    }

    public static InterestPolicyRegistry registry() {
        return new InterestPolicyRegistry(Stream.<InterestPolicy>of(
                        new BasicInterestPolicy(),
                        new StudentInterestPolicy(),
                        new PremiumInterestPolicy())

                .map(MinimumTermInterestPolicy::new)
                .toList());
    }
}
