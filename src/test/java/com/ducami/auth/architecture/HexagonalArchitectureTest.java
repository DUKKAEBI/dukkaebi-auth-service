package com.ducami.auth.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.ducami.auth.AuthApplication;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Enforces the hexagonal layer rules described in docs/CONVENTIONS.md. Keep this file identical
 * across services (only the base package differs).
 *
 * <pre>
 *   adapter.in  ->  application.port.in  <-  application.service  ->  application.port.out  <-  adapter.out
 *                                  \________________ domain ________________/
 * </pre>
 */
@AnalyzeClasses(
        packagesOf = AuthApplication.class,
        importOptions = ImportOption.DoNotIncludeTests.class)
class HexagonalArchitectureTest {

    private static final String SERVICE_PACKAGE = AuthApplication.class.getPackageName();
    private static final String COMMON_EXCEPTION = "com.ducami.common.core.exception..";
    private static final String COMMON_REST = "com.ducami.common.web..";
    private static final String COMMON_PERSISTENCE = SERVICE_PACKAGE + ".common.persistence..";
    private static final String INFRA = SERVICE_PACKAGE + ".infra..";
    private static final String CONFIG = SERVICE_PACKAGE + ".config..";
    private static final String TRANSACTIONAL =
            "org.springframework.transaction.annotation.Transactional";

    // ---------- common: independent of service-specific code ----------
    @ArchTest
    static final ArchRule common_does_not_depend_on_service_layers =
            noClasses()
                    .that()
                    .resideInAPackage(SERVICE_PACKAGE + ".common..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(
                            SERVICE_PACKAGE + ".domain..",
                            SERVICE_PACKAGE + ".application..",
                            SERVICE_PACKAGE + ".adapter..",
                            INFRA,
                            CONFIG)
                    .allowEmptyShould(true);

    // ---------- domain and shared exceptions: pure Java ----------
    @ArchTest
    static final ArchRule domain_and_common_exceptions_depend_on_no_outer_layer_or_framework =
            noClasses()
                    .that()
                    .resideInAnyPackage("..domain..", COMMON_EXCEPTION)
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(
                            "..application..",
                            "..adapter..",
                            INFRA,
                            CONFIG,
                            COMMON_REST,
                            COMMON_PERSISTENCE,
                            "org.springframework..",
                            "jakarta..",
                            "org.hibernate..",
                            "com.fasterxml..",
                            "tools.jackson..")
                    .allowEmptyShould(true)
                    .because(
                            "domain and common exceptions must be framework-free (no Spring, JPA, Jackson)");

    // ---------- application: only domain + ports ----------
    @ArchTest
    static final ArchRule application_does_not_depend_on_adapters_or_infrastructure =
            noClasses()
                    .that()
                    .resideInAPackage("..application..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(
                            "..adapter..", INFRA, CONFIG, COMMON_REST, COMMON_PERSISTENCE)
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule application_does_not_use_web_persistence_or_messaging_frameworks =
            noClasses()
                    .that()
                    .resideInAPackage("..application..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(
                            "org.springframework.web..",
                            "org.springframework.http..",
                            "org.springframework.data..",
                            "org.springframework.amqp..",
                            "org.springframework.jdbc..",
                            "jakarta.persistence..",
                            "org.hibernate..")
                    .allowEmptyShould(true)
                    .because("application only talks to the outside through ports");

    @ArchTest
    static final ArchRule inbound_ports_are_interfaces_named_UseCase_or_Query =
            classes()
                    .that()
                    .resideInAPackage("..application.port.in..")
                    .and()
                    .areTopLevelClasses()
                    .and()
                    .areInterfaces()
                    .should()
                    .haveSimpleNameEndingWith("UseCase")
                    .orShould()
                    .haveSimpleNameEndingWith("Query")
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule outbound_ports_are_interfaces_named_Port =
            classes()
                    .that()
                    .resideInAPackage("..application.port.out..")
                    .and()
                    .areTopLevelClasses()
                    .should()
                    .beInterfaces()
                    .andShould()
                    .haveSimpleNameEndingWith("Port")
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule services_are_named_Service =
            classes()
                    .that()
                    .resideInAPackage("..application.service..")
                    .and()
                    .areTopLevelClasses()
                    .should()
                    .haveSimpleNameEndingWith("Service")
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule domain_events_are_named_Event =
            classes()
                    .that()
                    .resideInAPackage("..domain.event..")
                    .and()
                    .areTopLevelClasses()
                    .should()
                    .haveSimpleNameEndingWith("Event")
                    .allowEmptyShould(true);

    // ---------- adapters ----------
    @ArchTest
    static final ArchRule inbound_adapters_use_ports_not_services_or_outbound_adapters =
            noClasses()
                    .that()
                    .resideInAnyPackage("..adapter.in..", COMMON_REST)
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(
                            "..adapter.out..",
                            COMMON_PERSISTENCE,
                            "..application.service..",
                            "..application.port.out..")
                    .allowEmptyShould(true)
                    .because("controllers/listeners depend on inbound ports (UseCase/Query) only");

    @ArchTest
    static final ArchRule outbound_adapters_do_not_depend_on_inbound_side =
            noClasses()
                    .that()
                    .resideInAnyPackage("..adapter.out..", COMMON_PERSISTENCE)
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(
                            "..adapter.in..",
                            COMMON_REST,
                            "..application.service..",
                            "..application.port.in..")
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule controllers_live_in_adapter_in_rest =
            classes()
                    .that()
                    .areAnnotatedWith("org.springframework.web.bind.annotation.RestController")
                    .or()
                    .areAnnotatedWith("org.springframework.stereotype.Controller")
                    .should()
                    .resideInAPackage(SERVICE_PACKAGE + ".adapter.in.rest..")
                    .andShould()
                    .haveSimpleNameEndingWith("Controller")
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule jpa_entities_live_in_persistence_adapter =
            classes()
                    .that()
                    .areAnnotatedWith("jakarta.persistence.Entity")
                    .should()
                    .resideInAPackage("..adapter.out.persistence..")
                    .andShould()
                    .haveSimpleNameEndingWith("Entity")
                    .allowEmptyShould(true)
                    .because("domain models are separate from JPA entities");

    // ---------- infrastructure wiring ----------
    @ArchTest
    static final ArchRule service_layers_do_not_depend_on_infrastructure =
            noClasses()
                    .that()
                    .resideOutsideOfPackages(INFRA, CONFIG)
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(INFRA, CONFIG)
                    .allowEmptyShould(true)
                    .because(
                            "service infrastructure wires together the business and adapter layers");

    // ---------- transactions ----------
    @ArchTest
    static final ArchRule transactional_only_on_application_services =
            noClasses()
                    .that()
                    .resideOutsideOfPackage("..application.service..")
                    .should()
                    .beAnnotatedWith(TRANSACTIONAL)
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule transactional_methods_only_on_application_services =
            methods()
                    .that()
                    .areAnnotatedWith(TRANSACTIONAL)
                    .should()
                    .beDeclaredInClassesThat()
                    .resideInAPackage("..application.service..")
                    .allowEmptyShould(true);
}
