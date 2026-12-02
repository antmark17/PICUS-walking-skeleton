package it.picus.requests.web;

import it.picus.identity.api.CurrentActorProvider;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.territory.api.TerritoryUseCases;
import org.springframework.stereotype.Component;

/** Presentation only: reads the current OPT, never a browser-supplied identity. */
@Component
public class OptPresentation {
    private final CurrentActorProvider actors;
    private final OrganizationLookup organizations;
    private final TerritoryUseCases territory;
    public OptPresentation(CurrentActorProvider actors, OrganizationLookup organizations, TerritoryUseCases territory) {
        this.actors = actors; this.organizations = organizations; this.territory = territory;
    }
    public String organization(String fallback) {
        return actors.currentActor().organizationId().flatMap(organizations::lookup)
                .map(o -> o.name()).orElse(fallback);
    }
    public String municipality() {
        return territory.getMine().map(t -> territory.listMunicipalities().stream()
                .filter(m -> m.code().equals(t.municipalityCode())).findFirst()
                .map(m -> m.name()).orElse(t.municipalityCode())).orElse("—");
    }
}
