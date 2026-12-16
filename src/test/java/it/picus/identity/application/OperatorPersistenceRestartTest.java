
package it.picus.identity.application;

import it.picus.PicusApplication;
import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.territory.application.DemoTerritorySeed;
import it.picus.operators.domain.Operator;
import it.picus.identity.infrastructure.persistence.OptAccountService;
import it.picus.organizations.api.DemoOrganizationIds;
import java.util.Set;
import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.operators.api.DemoOperatorIds;
import it.picus.operators.api.OperatorDirectory;
import it.picus.operators.domain.OperatorRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OperatorPersistenceRestartTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void operatorsAndAccountsSurviveRestart() {

        String databasePath =
                temporaryDirectory
                        .resolve("picus-restart")
                        .toAbsolutePath()
                        .toString()
                        .replace('\\', '/');

        String databaseUrl =
                "jdbc:h2:file:" + databasePath
                        + ";DB_CLOSE_ON_EXIT=FALSE";

        String password =
                UUID.randomUUID().toString();

        String originalHash;

        // Primo avvio
        try (ConfigurableApplicationContext context =
                     startApplication(databaseUrl, password)) {

            OperatorDirectory directory =
                    context.getBean(
                            OperatorDirectory.class
                    );

            OperatorAccountService accounts =
                    context.getBean(
                            OperatorAccountService.class
                    );

            OperatorRepository operators =
                    context.getBean(
                            OperatorRepository.class
                    );

            assertEquals(
                    3,
                    directory.listActive().size()
            );

            originalHash = accounts.findByOperatorId(
                    DemoOperatorIds.INTERNAL
            ).orElseThrow().passwordHash();

            var current = operators.findVersioned(DemoOperatorIds.INTERNAL).orElseThrow();
            Operator op = current.operator();
            operators.update(new Operator(op.id(), op.firstName(), op.lastName(), op.type(),
                    op.email(), op.phone(), op.active(), op.organizationId(), DemoTerritorySeed.CENTRE,
                    Set.of(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT)), current.version()).orElseThrow();
            context.getBean(OptAccountService.class).disable(DemoOrganizationIds.OPT_A);
            accounts.disable(DemoOperatorIds.INTERNAL);

            operators.setActive(
                    DemoOperatorIds.INTERNAL,
                    false
            ).orElseThrow();
        }

        // Secondo avvio sullo stesso database
        try (ConfigurableApplicationContext context =
                     startApplication(databaseUrl, password)) {

            OperatorDirectory directory =
                    context.getBean(
                            OperatorDirectory.class
                    );

            OperatorAccountService accounts =
                    context.getBean(
                            OperatorAccountService.class
                    );

            PasswordEncoder encoder =
                    context.getBean(
                            PasswordEncoder.class
                    );

            var internal = directory.findById(
                    DemoOperatorIds.INTERNAL
            ).orElseThrow();

            assertFalse(internal.active());
            var storedProfile = context.getBean(OperatorRepository.class).findById(DemoOperatorIds.INTERNAL).orElseThrow();
            assertEquals(DemoTerritorySeed.CENTRE, storedProfile.municipalityCode());
            assertEquals(Set.of(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT), storedProfile.measureIds());
            assertFalse(context.getBean(OptAccountService.class).findByOrganizationId(DemoOrganizationIds.OPT_A).orElseThrow().enabled());

            var account = accounts.findByOperatorId(
                    DemoOperatorIds.INTERNAL
            ).orElseThrow();

            assertEquals(
                    originalHash,
                    account.passwordHash()
            );
            assertFalse(account.enabled(), "La revoca deve sopravvivere al riavvio");

            assertTrue(
                    encoder.matches(
                            password,
                            account.passwordHash()
                    )
            );

            assertTrue(
                    accounts.findByOperatorId(
                            DemoOperatorIds.EXTERNAL
                    ).isPresent()
            );

            assertTrue(
                    accounts.findByOperatorId(
                            DemoOperatorIds.EXTERNAL_OPT
                    ).isEmpty()
            );

            assertTrue(
                    directory.findById(
                            DemoOperatorIds.EXTERNAL_OPT
                    ).isPresent()
            );

            assertEquals(
                    2,
                    directory.listActive().size()
            );
        }
    }

    private ConfigurableApplicationContext startApplication(
            String databaseUrl,
            String password
    ) {

        return new SpringApplicationBuilder(
                PicusApplication.class
        )
                .web(WebApplicationType.SERVLET)
                .run(
                        "--spring.profiles.active=demo",
                        "--spring.datasource.url=" + databaseUrl,
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--spring.jpa.hibernate.ddl-auto=update",
                        "--spring.jpa.open-in-view=false",
                        "--PICUS_DEMO_PASSWORD=" + password,
                        "--server.port=0"
                );
    }
}
