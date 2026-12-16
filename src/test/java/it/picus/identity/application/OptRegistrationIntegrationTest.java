package it.picus.identity.application;

import it.picus.identity.infrastructure.persistence.OptAccountService;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.organizations.api.OrganizationSummary;
import it.picus.organizations.application.OrganizationManagementService;
import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithUserDetails;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-registration"
})
class OptRegistrationIntegrationTest {

    private static final String PASSWORD =
            "password-sintetica-registration";

    @Autowired
    private OptRegistrationService registration;

    @Autowired
    private OrganizationRepository organizations;

    @Autowired
    private OrganizationLookup lookup;

    @Autowired
    private OptAccountService accounts;

    @Test
    @WithUserDetails("banco")
    void registersOrganizationAndAccountTogether() {

        String username = uniqueUsername();

        Organization organization = registration.register(
                "Nuova OPT Registrazione",
                profileData(),
                username,
                PASSWORD
        );

        assertEquals(
                organization,
                organizations.findById(organization.id())
                        .orElseThrow()
        );

        assertTrue(
                lookup.existsById(organization.id())
        );

        var account = accounts
                .findByOrganizationId(organization.id())
                .orElseThrow();

        assertEquals(
                organization.id(),
                account.organizationId()
        );

        assertEquals(username, account.username());
        assertTrue(account.enabled());

        assertEquals("Napoli", organization.city());
        assertEquals(150, organization.assistedCount());
    }

    @Test
    @WithUserDetails("banco")
    void duplicateUsernameRollsBackOrganizationCreation() {

        List<OrganizationSummary> before =
                lookup.listKnown();

        assertThrows(
                IllegalArgumentException.class,
                () -> registration.register(
                        "OPT Da Annullare",
                        profileData(),
                        "opt_a",
                        PASSWORD
                )
        );

        assertEquals(
                before,
                lookup.listKnown()
        );

        assertTrue(
                accounts.findByUsername("opt_a")
                        .isPresent()
        );
    }

    @Test
    @WithUserDetails("banco")
    void invalidPasswordRollsBackOrganizationCreation() {

        List<OrganizationSummary> before =
                lookup.listKnown();

        String username = uniqueUsername();

        assertThrows(
                IllegalArgumentException.class,
                () -> registration.register(
                        "OPT Password Non Valida",
                        profileData(),
                        username,
                        "short"
                )
        );

        assertEquals(
                before,
                lookup.listKnown()
        );

        assertTrue(
                accounts.findByUsername(username)
                        .isEmpty()
        );
    }

    @Test
    @WithUserDetails("banco")
    void invalidUsernameRollsBackOrganizationCreation() {

        List<OrganizationSummary> before =
                lookup.listKnown();

        assertThrows(
                IllegalArgumentException.class,
                () -> registration.register(
                        "OPT Username Non Valido",
                        profileData(),
                        "invalid_username",
                        PASSWORD
                )
        );

        assertEquals(
                before,
                lookup.listKnown()
        );
    }

    @Test
    @WithUserDetails("banco")
    void invalidOrganizationDoesNotCreateAccount() {

        List<OrganizationSummary> before =
                lookup.listKnown();

        String username = uniqueUsername();

        assertThrows(
                IllegalArgumentException.class,
                () -> registration.register(
                        "",
                        profileData(),
                        username,
                        PASSWORD
                )
        );

        assertEquals(
                before,
                lookup.listKnown()
        );

        assertTrue(
                accounts.findByUsername(username)
                        .isEmpty()
        );
    }

    @Test
    @WithUserDetails("opt_a")
    void optCannotRegisterOrganizationsOrAccounts() {

        List<OrganizationSummary> before =
                lookup.listKnown();

        String username = uniqueUsername();

        assertThrows(
                AccessDeniedException.class,
                () -> registration.register(
                        "OPT Non Autorizzata",
                        profileData(),
                        username,
                        PASSWORD
                )
        );

        assertEquals(
                before,
                lookup.listKnown()
        );

        assertTrue(
                accounts.findByUsername(username)
                        .isEmpty()
        );
    }

    @Test
    void unauthenticatedActorCannotRegisterOrganization() {

        List<OrganizationSummary> before =
                lookup.listKnown();

        String username = uniqueUsername();

        assertThrows(
                AccessDeniedException.class,
                () -> registration.register(
                        "OPT Non Autenticata",
                        profileData(),
                        username,
                        PASSWORD
                )
        );

        assertEquals(
                before,
                lookup.listKnown()
        );

        assertTrue(
                accounts.findByUsername(username)
                        .isEmpty()
        );
    }

    private String uniqueUsername() {

        return "opt_" + UUID.randomUUID()
                .toString()
                .replace("-", "");
    }

    private OrganizationManagementService.ProfileData profileData() {

        return new OrganizationManagementService.ProfileData(
                "Via Roma 10",
                "12345678901",
                "Napoli",
                "OPT001",
                150,
                "Assistenza alimentare"
        );
    }
}