package org.ikigaidigital;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Dependencies point inward. The domain is the exact package {@code org.ikigaidigital}
 * (a pattern without ".." does not include sub-packages), because moving
 * {@code TimeDeposit} and {@code TimeDepositCalculator} would be a breaking change.
 */
@AnalyzeClasses(packages = "org.ikigaidigital", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String DOMAIN = "org.ikigaidigital";
    private static final String APPLICATION = "org.ikigaidigital.application..";
    private static final String WEB_ADAPTER = "org.ikigaidigital.adapter.in..";
    private static final String PERSISTENCE_ADAPTER = "org.ikigaidigital.adapter.out..";
    private static final String BOOTSTRAP = "org.ikigaidigital.bootstrap..";

    @ArchTest
    static final ArchRule domainIsPlainJava = classes().that().resideInAPackage(DOMAIN)
            .should().onlyDependOnClassesThat().resideInAnyPackage("java..", DOMAIN);

    @ArchTest
    static final ArchRule applicationDependsOnlyOnTheDomainAndTransactionDemarcation =
            classes().that().resideInAPackage(APPLICATION)
                    .should().onlyDependOnClassesThat().resideInAnyPackage(
                            "java..", DOMAIN, APPLICATION, "org.springframework.transaction.annotation..");

    @ArchTest
    static final ArchRule webAdapterDoesNotUsePersistence = noClasses().that().resideInAPackage(WEB_ADAPTER)
            .should().dependOnClassesThat().resideInAPackage(PERSISTENCE_ADAPTER);

    @ArchTest
    static final ArchRule persistenceAdapterDoesNotUseWeb = noClasses().that().resideInAPackage(PERSISTENCE_ADAPTER)
            .should().dependOnClassesThat().resideInAPackage(WEB_ADAPTER);

    @ArchTest
    static final ArchRule adaptersReachTheCoreOnlyThroughPorts = noClasses()
            .that().resideInAnyPackage(WEB_ADAPTER, PERSISTENCE_ADAPTER)
            .should().dependOnClassesThat().resideInAPackage("org.ikigaidigital.application.service..");

    @ArchTest
    static final ArchRule onlyBootstrapKnowsBootstrap = noClasses().that().resideOutsideOfPackage(BOOTSTRAP)
            .should().dependOnClassesThat().resideInAPackage(BOOTSTRAP);
}
