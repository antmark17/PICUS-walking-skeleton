package it.picus.territory.application;

import it.picus.territory.domain.*;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.organizations.domain.DemoOrganizationIds;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Geografia interamente sintetica: i codici DEMO non sono codici ISTAT. */
@Component
@ConditionalOnProperty(name = "picus.territory.demo-enabled", havingValue = "true")
public class DemoTerritorySeed implements ApplicationRunner {
    public static final String CENTRE = "DEMO-CENTRE";
    public static final String NEIGHBOR = "DEMO-NEIGHBOR";
    public static final String OUTSIDE = "DEMO-OUTSIDE";
    private final TerritoryRepository repository;
    private final OrganizationLookup organizations;
    public DemoTerritorySeed(TerritoryRepository repository, OrganizationLookup organizations) {
        this.repository = repository; this.organizations = organizations;
    }
    @Override @Transactional public void run(ApplicationArguments arguments) {
        boolean firstInstallation = repository.findMunicipality(CENTRE).isEmpty()
                && repository.findMunicipality(NEIGHBOR).isEmpty() && repository.findMunicipality(OUTSIDE).isEmpty();
        for (Municipality municipality : List.of(new Municipality(CENTRE, "Comune demo centrale"),
                new Municipality(NEIGHBOR, "Comune demo confinante"), new Municipality(OUTSIDE, "Comune demo esterno"))) {
            if (repository.findMunicipality(municipality.code()).isEmpty()) repository.addMunicipality(municipality);
        }
        if (firstInstallation) {
            repository.setBorder(CENTRE, NEIGHBOR, true);
            repository.setBorder(NEIGHBOR, OUTSIDE, true);
        }
        assignIfMissing(DemoOrganizationIds.OPT_A, CENTRE);
        assignIfMissing(DemoOrganizationIds.OPT_B, NEIGHBOR);
    }
    private void assignIfMissing(UUID id, String code) {
        if (organizations.existsById(id) && repository.findOptTerritory(id).isEmpty()) {
            repository.saveOptTerritory(new OptTerritory(id, code, null));
        }
    }
}
