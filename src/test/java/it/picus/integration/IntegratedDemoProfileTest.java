package it.picus.integration;

import it.picus.identity.infrastructure.persistence.OperatorAccountService;

import it.picus.operators.api.DemoOperatorIds;
import it.picus.operators.api.OperatorDirectory;
import it.picus.operators.api.OperatorType;

import it.picus.organizations.api.DemoOrganizationIds;
import it.picus.organizations.api.OrganizationLookup;

import it.picus.reporting.api.CompletedActivityLookup;
import it.picus.reporting.api.MeasureLookup;
import it.picus.reporting.api.OptMeasureEligibilityLookup;
import it.picus.reporting.application.MunicipalityLookup;

import it.picus.reporting.infrastructure.stub.DemoCompletedActivityLookup;
import it.picus.reporting.infrastructure.stub.DemoOptMeasureEligibilityLookup;
import it.picus.reporting.infrastructure.stub.DemoReportingReferenceData;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import org.springframework.security.crypto.password.PasswordEncoder;

import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-integrated-demo",
        "spring.datasource.url=jdbc:h2:mem:integrated-demo-test;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@ActiveProfiles("integrated-demo")
class IntegratedDemoProfileTest {

    @Autowired
    ApplicationContext context;

    @Autowired
    OperatorDirectory operators;

    @Autowired
    OperatorAccountService accounts;

    @Autowired
    OrganizationLookup organizations;

    @Autowired
    PasswordEncoder encoder;

    // =============================================
    // TEST 1 - CONFIGURAZIONE REALE
    // =============================================

    @Test
    void realIntegrationConfigurationIsActive() {

        assertEquals(
                1,
                context.getBeansOfType(
                        ReportingIntegrationConfiguration.class
                ).size()
        );

        assertEquals(
                1,
                context.getBeansOfType(
                        CompletedActivityLookup.class
                ).size()
        );

        assertEquals(
                1,
                context.getBeansOfType(
                        MeasureLookup.class
                ).size()
        );

        assertEquals(
                1,
                context.getBeansOfType(
                        MunicipalityLookup.class
                ).size()
        );

        assertEquals(
                1,
                context.getBeansOfType(
                        OptMeasureEligibilityLookup.class
                ).size()
        );
    }

    // =============================================
    // TEST 2 - ASSENZA DEI SERVIZI SIMULATI
    // =============================================

    @Test
    void simulatedReportingServicesAreNotLoaded() {

        assertTrue(
                context.getBeansOfType(
                        DemoCompletedActivityLookup.class
                ).isEmpty()
        );

        assertTrue(
                context.getBeansOfType(
                        DemoOptMeasureEligibilityLookup.class
                ).isEmpty()
        );

        assertTrue(
                context.getBeansOfType(
                        DemoReportingReferenceData.class
                ).isEmpty()
        );
    }

    // =============================================
    // TEST 3 - ORGANIZZAZIONI REALI
    // =============================================

    @Test
    void demoOrganizationsExist() {

        assertTrue(
                organizations.existsById(
                        DemoOrganizationIds.OPT_A
                )
        );

        assertTrue(
                organizations.existsById(
                        DemoOrganizationIds.OPT_B
                )
        );
    }

    // =============================================
    // TEST 4 - ANAGRAFICHE OPERATORI
    // =============================================

    @Test
    void createsThreePersistentOperators() {

        var internal = operators.findById(
                DemoOperatorIds.INTERNAL
        ).orElseThrow();

        var external = operators.findById(
                DemoOperatorIds.EXTERNAL
        ).orElseThrow();

        var externalOpt = operators.findById(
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

        assertTrue(internal.active());

        assertTrue(external.active());

        assertTrue(externalOpt.active());

        assertEquals(
                DemoOrganizationIds.OPT_A,
                externalOpt.organizationId().orElseThrow()
        );
    }

    // =============================================
    // TEST 5 - ACCOUNT PERSONALI PERSISTENTI
    // =============================================

    @Test
    void createsOnlyEligiblePersonalAccounts() {

        var internal = accounts.findByUsername(
                "operator_internal"
        ).orElseThrow();

        var external = accounts.findByUsername(
                "operator_external"
        ).orElseThrow();

        assertEquals(
                DemoOperatorIds.INTERNAL,
                internal.operatorId()
        );

        assertEquals(
                DemoOperatorIds.EXTERNAL,
                external.operatorId()
        );

        assertTrue(
                encoder.matches(
                        "password-sintetica-integrated-demo",
                        internal.passwordHash()
                )
        );

        assertTrue(
                encoder.matches(
                        "password-sintetica-integrated-demo",
                        external.passwordHash()
                )
        );

        assertTrue(
                accounts.findByOperatorId(
                        DemoOperatorIds.EXTERNAL_OPT
                ).isEmpty()
        );
    }
}