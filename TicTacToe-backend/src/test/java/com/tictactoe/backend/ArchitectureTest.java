package com.tictactoe.backend;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Structural rules that survive team turnover. Run on every build — the only
 * memory of the layering intent if the team changes.
 *
 * <p>These rules do NOT pretend this project is a full hexagonal monolith
 * (it's too small for that). They encode the pragmatic boundaries that are
 * actually meaningful here:
 * <ul>
 *   <li>Use cases / domain types never depend on the {@code web} package.</li>
 *   <li>The {@code web} package holds no repository or jOOQ access.</li>
 *   <li>No package imports the OpenAPI-generated DTO package except {@code web}.</li>
 *   <li>Google-specific types are quarantined to {@code auth.google}.</li>
 *   <li>{@code System.currentTimeMillis} / {@code Instant.now} / {@code LocalDateTime.now}
 *       are forbidden — inject a {@link java.time.Clock} instead.</li>
 * </ul>
 */
class ArchitectureTest {

    private static JavaClasses production;

    @BeforeAll
    static void importClasses() {
        production = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_JARS)
                // jOOQ-generated code lives under build/generated-src and
                // openapi-generated code under build/generated; both are
                // infrastructure we don't want to audit with hand-written
                // layering rules.
                .withImportOption(location ->
                        !location.contains("/build/generated")
                                && !location.contains("/build/generated-src"))
                .importPackages("com.tictactoe.backend");
    }

    @Test
    void use_cases_and_domain_types_must_not_depend_on_the_web_package() {
        ArchRuleDefinition.noClasses()
                .that().resideInAnyPackage(
                        "com.tictactoe.backend.auth..",
                        "com.tictactoe.backend.score..",
                        "com.tictactoe.backend.user..",
                        "com.tictactoe.backend.session..")
                .and().resideOutsideOfPackage("com.tictactoe.backend.web..")
                .should().dependOnClassesThat()
                .resideInAPackage("com.tictactoe.backend.web..")
                .check(production);
    }

    @Test
    void domain_and_use_case_packages_must_not_import_the_generated_DTO_package() {
        // DTOs are transport types. Letting them leak into use cases reintroduces
        // the coupling the contract-first split is there to prevent.
        ArchRuleDefinition.noClasses()
                .that().resideInAnyPackage(
                        "com.tictactoe.backend.auth..",
                        "com.tictactoe.backend.score..",
                        "com.tictactoe.backend.user..",
                        "com.tictactoe.backend.session..")
                .should().dependOnClassesThat()
                .resideInAPackage("com.tictactoe.backend.api.model..")
                .check(production);
    }

    @Test
    void the_web_package_must_not_use_jOOQ_directly() {
        // Repositories are the only correct entry point to jOOQ. Controllers /
        // advice / mappers must never import DSLContext or a jOOQ Tables class.
        ArchRuleDefinition.noClasses()
                .that().resideInAPackage("com.tictactoe.backend.web..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("org.jooq..", "com.tictactoe.backend.jooq..")
                .check(production);
    }

    @Test
    void the_web_package_must_not_depend_on_repositories_directly_only_via_use_cases() {
        // Controllers talk to use cases; repositories are an implementation
        // detail below the use-case layer. Importing a repository from a
        // controller is a common first step toward business logic leaking
        // into the HTTP layer.
        ArchRuleDefinition.noClasses()
                .that().resideInAPackage("com.tictactoe.backend.web..")
                .should().dependOnClassesThat()
                .haveSimpleNameEndingWith("Repository")
                .check(production);
    }

    @Test
    void only_the_google_oauth_adapter_may_import_google_api_client_classes() {
        // Quarantines the provider SDK to a single adapter package. Adding a
        // second provider must not spread google.* imports across the codebase.
        ArchRuleDefinition.noClasses()
                .that().resideOutsideOfPackage("com.tictactoe.backend.auth.google..")
                .should().dependOnClassesThat()
                .resideInAPackage("com.google.api..")
                .check(production);
    }

    @Test
    void no_direct_wall_clock_access_in_production_code() {
        // Must use the injected java.time.Clock. System.currentTimeMillis,
        // Instant.now(), LocalDateTime.now() — all break testability.
        ArchRuleDefinition.noClasses()
                .should().callMethod(System.class, "currentTimeMillis")
                .orShould().callMethod(java.time.Instant.class, "now")
                .orShould().callMethod(java.time.LocalDateTime.class, "now")
                .orShould().callMethod(java.time.LocalDate.class, "now")
                .orShould().callMethod(java.time.OffsetDateTime.class, "now")
                .orShould().callMethod(java.time.ZonedDateTime.class, "now")
                .check(production);
    }

    @Test
    void domain_exceptions_must_not_depend_on_spring_web_status_types() {
        // HTTP status mapping lives in ApiExceptionHandler. Domain exceptions
        // that reach for ResponseStatusException or @ResponseStatus are a
        // layering smell — the use case is deciding transport semantics.
        // Use ".." so future sub-packages (e.g. auth.github) are also covered.
        ArchRuleDefinition.noClasses()
                .that().resideInAnyPackage(
                        "com.tictactoe.backend.auth..",
                        "com.tictactoe.backend.user..",
                        "com.tictactoe.backend.score..")
                .and().haveSimpleNameEndingWith("Exception")
                .should().dependOnClassesThat()
                .resideInAPackage("org.springframework.web..")
                .check(production);
    }
}
