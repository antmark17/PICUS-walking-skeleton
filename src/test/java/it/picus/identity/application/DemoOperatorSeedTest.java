
package it.picus.identity.application;

import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.operators.api.DemoOperatorIds;
import it.picus.operators.api.OperatorDirectory;
import it.picus.operators.api.OperatorType;
import it.picus.operators.application.DemoOperatorSeed;
import it.picus.operators.domain.OperatorRepository;
import it.picus.organizations.api.DemoOrganizationIds;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:operator-seed-tests;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@ActiveProfiles("demo")
class DemoOperatorSeedTest {

    private static final String DEMO_PASSWORD =
            UUID.randomUUID().toString();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {

        registry.add(
                "PICUS_DEMO_PASSWORD",
                () -> DEMO_PASSWORD
        );
    }

    @Autowired
    private OperatorDirectory directory;

    @Autowired
    private OperatorRepository operators;

    @Autowired
    private OperatorAccountService accounts;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private DemoOperatorSeed operatorSeed;

    @Autowired
    private DemoOperatorAccountSeed accountSeed;

    @Test
    void createsThreeOperatorsAndTwoAccounts() {

        var internal = directory.findById(
                DemoOperatorIds.INTERNAL
        ).orElseThrow();

        var external = directory.findById(
                DemoOperatorIds.EXTERNAL
        ).orElseThrow();

        var externalOpt = directory.findById(
                DemoOperatorIds.EXTERNAL_OPT
        ).orElseThrow();

        assertEquals(
                OperatorType.INTERNO_BANCO,
                internal.type()
        );

        assertEquals(
                OperatorType.ESTERNO_BANCO,
                external.type()
        );

        assertEquals(
                OperatorType.ESTERNO_OPT,
                externalOpt.type()
        );

        assertEquals(
                DemoOrganizationIds.OPT_A,
                externalOpt.organizationId().orElseThrow()
        );

        var internalAccount = accounts.findByUsername(
                "operator_internal"
        ).orElseThrow();

        var externalAccount = accounts.findByUsername(
                "operator_external"
        ).orElseThrow();

        assertEquals(
                DemoOperatorIds.INTERNAL,
                internalAccount.operatorId()
        );

        assertEquals(
                DemoOperatorIds.EXTERNAL,
                externalAccount.operatorId()
        );

        assertTrue(
                encoder.matches(
                        DEMO_PASSWORD,
                        internalAccount.passwordHash()
                )
        );

        assertTrue(
                encoder.matches(
                        DEMO_PASSWORD,
                        externalAccount.passwordHash()
                )
        );

        assertTrue(
                accounts.findByOperatorId(
                        DemoOperatorIds.EXTERNAL_OPT
                ).isEmpty()
        );
    }

    @Test
    void repeatedSeedPreservesAccountsAndInactiveState() {

        String originalHash = accounts.findByOperatorId(
                DemoOperatorIds.INTERNAL
        ).orElseThrow().passwordHash();

        operators.setActive(
                DemoOperatorIds.INTERNAL,
                false
        ).orElseThrow();

        try {

            var args = new DefaultApplicationArguments(
                    new String[0]
            );

            operatorSeed.run(args);
            accountSeed.run(args);

            assertFalse(
                    directory.findById(
                            DemoOperatorIds.INTERNAL
                    ).orElseThrow().active()
            );

            assertEquals(
                    originalHash,
                    accounts.findByOperatorId(
                            DemoOperatorIds.INTERNAL
                    ).orElseThrow().passwordHash()
            );

            assertEquals(2, directory.listActive().size());

        } finally {

            operators.setActive(
                    DemoOperatorIds.INTERNAL,
                    true
            ).orElseThrow();
        }
    }
}
