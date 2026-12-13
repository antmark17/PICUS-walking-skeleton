package it.picus.organizations.infrastructure.persistence;

import it.picus.organizations.api.DemoOrganizationIds;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.stereotype.Component;
import org.springframework.core.annotation.Order;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

import java.util.UUID;

/**
 * Inizializzazione delle organizzazioni dimostrative.
 * Preserva gli identificativi della baseline V34.
 */
@Component
@Order(0)
@ConditionalOnProperty(
        name = "picus.organizations.demo-enabled",
        havingValue = "true"
)


public class DemoOrganizationSeed implements ApplicationRunner {

    private final SpringDataOrganizationRepository repository;

    public DemoOrganizationSeed(
            SpringDataOrganizationRepository repository
    ) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {

        createIfMissing(
                DemoOrganizationIds.OPT_A,
                "OPT A"
        );

        createIfMissing(
                DemoOrganizationIds.OPT_B,
                "OPT B"
        );
    }

    private void createIfMissing(UUID id, String name) {

        if (repository.existsById(id)) {
            return;
        }

        OrganizationEntity entity = new OrganizationEntity();

        entity.id = id;
        entity.name = name;

        repository.saveAndFlush(entity);
    }
}