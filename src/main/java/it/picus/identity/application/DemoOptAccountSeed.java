package it.picus.identity.application;

import it.picus.identity.infrastructure.persistence.OptAccountService;
import it.picus.organizations.api.DemoOrganizationIds;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Inizializzazione degli account organizzativi demo.
 * Non sovrascrive credenziali gia' persistenti.
 */

@Component
@Order(5)
@ConditionalOnProperty(name = "picus.organizations.demo-enabled", havingValue = "true")

public class DemoOptAccountSeed implements ApplicationRunner {

    private final OptAccountService accounts;
    private final String demoPassword;

    public DemoOptAccountSeed(
            OptAccountService accounts,
            @Value("${PICUS_DEMO_PASSWORD:}") String demoPassword) {

        this.accounts = accounts;
        this.demoPassword = demoPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {

        if (demoPassword == null || demoPassword.isBlank()) {
            return;
        }

        createIfMissing(
                DemoOrganizationIds.OPT_A,
                "opt_a");

        createIfMissing(
                DemoOrganizationIds.OPT_B,
                "opt_b");
    }

    private void createIfMissing(
            UUID organizationId,
            String username) {

        if (accounts.findByOrganizationId(
                organizationId).isPresent()) {
            return;
        }

        accounts.create(
                organizationId,
                username,
                demoPassword);
    }
}