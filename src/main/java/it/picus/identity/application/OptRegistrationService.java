package it.picus.identity.application;

import it.picus.organizations.application.OrganizationManagementService;
import it.picus.organizations.domain.Organization;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registrazione atomica di una organizzazione OPT
 * e del relativo account organizzativo.
 */
@Service
public class OptRegistrationService {

    private final OrganizationManagementService organizations;
    private final OptAccountManagementService accounts;

    public OptRegistrationService(
            OrganizationManagementService organizations,
            OptAccountManagementService accounts
    ) {

        this.organizations = organizations;
        this.accounts = accounts;
    }

    @Transactional
    public Organization register(
            String name,
            OrganizationManagementService.ProfileData profile,
            String username,
            String password
    ) {

        Organization organization =
                organizations.create(name, profile);

        accounts.createAccount(
                organization.id(),
                username,
                password
        );

        return organization;
    }
}