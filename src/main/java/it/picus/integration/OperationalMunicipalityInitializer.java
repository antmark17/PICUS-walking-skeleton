package it.picus.integration;

import it.picus.geocoding.application.OrganizationLocationStore;
import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;
import it.picus.organizations.official.OrganizationOriginRepository;
import it.picus.territory.application.IstatMunicipalities;
import it.picus.territory.domain.Municipality;
import it.picus.territory.domain.OptTerritory;
import it.picus.territory.domain.TerritoryRepository;
import it.picus.anncsu.application.AddressNormalizer;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Gives an organisation without an operating municipality the one of its registered city, when that city is an
 * ISTAT municipality of Campania. Only fills gaps: existing assignments, borders and ranking are never touched.
 * Runs after every startup runner, so demo and manual assignments always come first.
 */
@Component
public class OperationalMunicipalityInitializer {
    private static final Logger LOG = LoggerFactory.getLogger(OperationalMunicipalityInitializer.class);

    private final OrganizationRepository organizations;
    private final OrganizationOriginRepository origins;
    private final OrganizationLocationStore locations;
    private final TerritoryRepository territories;
    private final IstatMunicipalities istat;
    private final boolean enabled;

    public OperationalMunicipalityInitializer(OrganizationRepository organizations, OrganizationOriginRepository origins,
            OrganizationLocationStore locations, TerritoryRepository territories, IstatMunicipalities istat,
            @Value("${picus.territory.auto-operational-municipality:true}") boolean enabled) {
        this.organizations = organizations; this.origins = origins; this.locations = locations;
        this.territories = territories; this.istat = istat; this.enabled = enabled;
    }

    @org.springframework.core.annotation.Order(2)
    @EventListener(ApplicationReadyEvent.class)
    void onReady() {
        if (!enabled) return;
        int assigned = initializeAll();
        if (assigned > 0) LOG.info("Comune operativo inizializzato dall'anagrafica per {} organizzazioni", assigned);
    }

    public int initializeAll() {
        int assigned = 0;
        for (Organization o : organizations.findAll()) if (initialize(o)) assigned++;
        return assigned;
    }

    /** For a single organisation just saved in the registry. */
    public void initialize(UUID organizationId) {
        if (enabled) organizations.findById(organizationId).ifPresent(this::initialize);
    }

    private boolean initialize(Organization o) {
        try {
            if (o.city() == null || territories.findOptTerritory(o.id()).isPresent()) return false;
            String province = origins.findById(o.id()).map(x -> x.provinceCode())
                    .orElseGet(() -> locations.find(o.id()).map(x -> x.provinceCode()).orElse(null));
            var entry = istat.resolve(o.city(), province).orElse(null);
            if (entry == null) return false;
            territories.saveOptTerritory(new OptTerritory(o.id(), register(entry), null));
            return true;
        } catch (RuntimeException e) {
            LOG.warn("Comune operativo non inizializzato: {}", e.getClass().getSimpleName());
            return false;
        }
    }

    /** Reuses a municipality the Banco already registered under the same code or name. */
    private String register(IstatMunicipalities.Entry entry) {
        if (territories.findMunicipality(entry.code()).isPresent()) return entry.code();
        String wanted = AddressNormalizer.normalize(entry.name());
        return territories.listMunicipalities().stream()
                .filter(m -> AddressNormalizer.normalize(m.name()).equals(wanted))
                .map(Municipality::code).findFirst()
                .orElseGet(() -> territories.addMunicipality(new Municipality(entry.code(), entry.name())).code());
    }
}
