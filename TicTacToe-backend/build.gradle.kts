import org.jooq.meta.jaxb.Logging
import org.jooq.meta.jaxb.Property

plugins {
    java
    id("org.springframework.boot") version "4.0.2"
    id("io.spring.dependency-management") version "1.1.7"
    id("nu.studer.jooq") version "10.2"
    id("org.openapi.generator") version "7.21.0"
}

group = "com.tictactoe"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

repositories {
    mavenCentral()
}

// Override Flyway to 12.4.0 so we can use the community SQLite module
// (`flyway-database-nc-sqlite`, only published for 12.x). Spring Boot 4.0.2's
// default pin (11.14.1) does not ship SQLite support.
//
// Note: `extra["<name>.version"]` is *the* Spring Boot dependency-management
// override knob — the spring-dependency-management plugin reads these keys
// and uses them to override the Spring Boot BOM's `<name>.version` property.
// Not a generic Gradle convention; it only works because of that plugin.
extra["flyway.version"] = "12.4.0"

val jooqVersion = "3.19.29" // matches Spring Boot 4.0.2 BOM pin
val flywayVersion = "12.4.0"

dependencies {
    // --- Spring Boot starters ---
    implementation("org.springframework.boot:spring-boot-starter-web")
    // Spring Boot 4 / Jackson 3 — exposes `tools.jackson.databind.ObjectMapper`
    // on the compile classpath (starter-web only depends on Jackson at runtime).
    implementation("org.springframework.boot:spring-boot-starter-jackson")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-jooq")

    // --- Persistence ---
    // Spring Boot 4.0 moved Flyway autoconfig into its own starter module.
    // Without this starter, FlywayAutoConfiguration is not loaded and
    // migrations never run.
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.flywaydb:flyway-database-nc-sqlite:$flywayVersion")
    runtimeOnly("org.xerial:sqlite-jdbc") // version managed by SB BOM

    // --- Google ID token verification ---
    implementation("com.google.api-client:google-api-client:2.9.0")

    // --- JWT session tokens ---
    implementation("io.jsonwebtoken:jjwt-api:0.13.0")
    runtimeOnly("io.jsonwebtoken:jjwt-impl:0.13.0")
    runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.13.0")

    // --- Needed by OpenAPI-generated interfaces ---
    implementation("jakarta.validation:jakarta.validation-api")
    compileOnly("jakarta.annotation:jakarta.annotation-api")

    // --- jOOQ code generator: read schema from Flyway migration SQL ---
    jooqGenerator("org.jooq:jooq-meta-extensions:$jooqVersion")

    // --- Test ---
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    // Spring Boot 4 moved @WebMvcTest / @AutoConfigureMockMvc / MockMvc slice
    // support into a dedicated starter (`spring-boot-starter-webmvc-test`) —
    // without it the test slice annotations aren't on the classpath.
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.security:spring-security-test")
    // ArchUnit — structural/layering tests. Runs on every build (fast) and is
    // the only memory of hexagonal boundaries that survives team turnover.
    // 1.4.1+ is required for Java 25 class-file (major version 69) support;
    // 1.4.2 is the current release.
    testImplementation("com.tngtech.archunit:archunit-junit5:1.4.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// -------------------------------------------------------------------
// OpenAPI: generate Spring controller interfaces + DTOs from the
// shared contract at ../contract/openapi.yaml. Controllers implement
// the generated *Api interfaces; DTOs are never hand-written.
// -------------------------------------------------------------------
openApiGenerate {
    generatorName.set("spring")
    inputSpec.set(file("../contract/openapi.yaml").absolutePath)
    outputDir.set(layout.buildDirectory.dir("generated/openapi").get().asFile.absolutePath)
    apiPackage.set("com.tictactoe.backend.api")
    modelPackage.set("com.tictactoe.backend.api.model")
    invokerPackage.set("com.tictactoe.backend.api.invoker")
    // Suffix generated DTOs so they don't collide with domain types of the
    // same name (e.g. domain `User` vs generated `UserDTO`). Keeping the
    // suffix in the DTO name also makes transport/domain boundary crossings
    // obvious at call sites.
    modelNameSuffix.set("DTO")
    generateApiTests.set(false)
    generateModelTests.set(false)
    generateApiDocumentation.set(false)
    generateModelDocumentation.set(false)
    configOptions.set(
        mapOf(
            "interfaceOnly" to "true",
            "delegatePattern" to "false",
            "useSpringBoot3" to "true",
            "useTags" to "true",
            "useJakartaEe" to "true",
            "openApiNullable" to "false",
            "useBeanValidation" to "true",
            "performBeanValidation" to "false",
            "skipDefaultInterface" to "true",
            "hideGenerationTimestamp" to "true",
            "documentationProvider" to "none",
            "annotationLibrary" to "none",
            "dateLibrary" to "java8",
            "serializableModel" to "false",
            "unhandledException" to "false"
        )
    )
}

// -------------------------------------------------------------------
// jOOQ codegen: reverse-engineer the schema directly from the Flyway
// migration SQL files via DDLDatabase. No live DB or build-dir DB file
// is needed at build time.
// -------------------------------------------------------------------
jooq {
    version.set(jooqVersion)
    configurations {
        create("main") {
            // Leave at default (true) so the plugin auto-wires
            // generateJooq as a dependency of compileJava.
            generateSchemaSourceOnCompilation.set(true)
            jooqConfiguration.apply {
                logging = Logging.WARN
                generator.apply {
                    name = "org.jooq.codegen.JavaGenerator"
                    database.apply {
                        name = "org.jooq.meta.extensions.ddl.DDLDatabase"
                        properties.addAll(
                            listOf(
                                Property().withKey("scripts")
                                    .withValue("src/main/resources/db/migration/*.sql"),
                                Property().withKey("sort").withValue("flyway"),
                                Property().withKey("unqualifiedSchema").withValue("none"),
                                Property().withKey("defaultNameCase").withValue("as_is"),
                                Property().withKey("dialect").withValue("SQLITE")
                            )
                        )
                    }
                    target.apply {
                        packageName = "com.tictactoe.backend.jooq"
                        directory = layout.buildDirectory
                            .dir("generated-src/jooq/main")
                            .get().asFile.absolutePath
                    }
                    strategy.name = "org.jooq.codegen.DefaultGeneratorStrategy"
                }
            }
        }
    }
}

// -------------------------------------------------------------------
// Wire generated sources into compilation.
// -------------------------------------------------------------------
sourceSets {
    main {
        java {
            srcDir(layout.buildDirectory.dir("generated/openapi/src/main/java"))
            // nu.studer.jooq plugin wires its own generated dir into the
            // main source set automatically, so we don't add it here.
        }
    }
}

tasks.named<JavaCompile>("compileJava") {
    dependsOn("openApiGenerate")
    // generateJooq is already wired as a dependency of compileJava by the plugin.
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-processing", "-Xlint:-serial"))
}

tasks.named<Test>("test") {
    useJUnitPlatform()
}
