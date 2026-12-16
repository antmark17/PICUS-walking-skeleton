package it.picus.territory.application;

import it.picus.territory.api.*;
import it.picus.territory.domain.*;
import it.picus.identity.api.*;
import it.picus.organizations.api.OrganizationLookup;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

@Service
@Transactional(readOnly = true)
public class TerritoryService implements TerritoryUseCases, TerritoryLookup, TerritorySchedulingLookup {
    private final TerritoryRepository repository;
    private final CurrentActorProvider actors;
    private final OrganizationLookup organizations;
    private final IstatMunicipalities istat;
    private final MunicipalityAliases aliases;
    public TerritoryService(TerritoryRepository repository, CurrentActorProvider actors, OrganizationLookup organizations,
            IstatMunicipalities istat, MunicipalityAliases aliases) {
        this.repository = repository; this.actors = actors; this.organizations = organizations;
        this.istat = istat; this.aliases = aliases;
    }

    @Override public List<MunicipalityView> listMunicipalities() {
        actor();
        return repository.listMunicipalities().stream().map(TerritoryService::view)
                .sorted(Comparator.comparing(MunicipalityView::name, String.CASE_INSENSITIVE_ORDER).thenComparing(MunicipalityView::code)).toList();
    }
    @Override @Transactional public MunicipalityView registerMunicipality(String code, String name) {
        requireBanco();
        Municipality municipality = new Municipality(code, name);
        var existing = repository.findMunicipality(municipality.code());
        if (existing.isPresent()) {
            if (!existing.get().equals(municipality)) throw new TerritoryConflictException("Codice comune gia utilizzato");
            return view(existing.get());
        }
        try { return view(repository.addMunicipality(municipality)); }
        catch (DataIntegrityViolationException ex) { throw new TerritoryConflictException("Comune inserito contemporaneamente", ex); }
    }
    @Override @Transactional public void setBorder(String firstCode, String secondCode, boolean adjoining) {
        requireBanco();
        String first = requireMunicipality(firstCode).code();
        String second = requireMunicipality(secondCode).code();
        if (first.equals(second)) throw new IllegalArgumentException("Un comune non confina con se stesso");
        if (istat.byCode(first).isPresent() || istat.byCode(second).isPresent()) {
            throw new TerritoryConflictException("I confini dei comuni ISTAT non sono modificabili");
        }
        repository.setBorder(first, second, adjoining);
    }
    @Override @Transactional public OptTerritoryView assignOptMunicipality(UUID organizationId, Long expectedVersion, String code) {
        requireBanco();
        requireKnownOrganization(organizationId);
        String canonical = requireMunicipality(code).code();
        var current = repository.findOptTerritory(organizationId);
        if (expectedVersion == null ? current.isPresent()
                : expectedVersion < 0 || current.isEmpty() || !expectedVersion.equals(current.get().version())) {
            throw new TerritoryConflictException("Territorio modificato: aggiorna i dati");
        }
        try { return view(repository.saveOptTerritory(new OptTerritory(organizationId, canonical, expectedVersion))); }
        catch (OptimisticLockingFailureException | DataIntegrityViolationException ex) {
            throw new TerritoryConflictException("Territorio modificato contemporaneamente", ex);
        }
    }
    @Override public Optional<OptTerritoryView> getMine() {
        AuthenticatedActor actor = actor();
        if (actor.role() != ActorRole.OPT) throw new AccessDeniedException("Operazione riservata alle OPT");
        UUID organizationId = actor.organizationId().orElseThrow(() -> new AccessDeniedException("OPT non identificata"));
        requireKnownOrganization(organizationId);
        return repository.findOptTerritory(organizationId).map(TerritoryService::view);
    }
    @Override public Optional<OptTerritoryView> getForBanco(UUID organizationId) {
        requireBanco(); requireKnownOrganization(organizationId);
        return repository.findOptTerritory(organizationId).map(TerritoryService::view);
    }
    @Override public Optional<MunicipalityView> findMunicipality(String code) {
        return repository.findMunicipality(Municipality.canonicalCode(code)).map(TerritoryService::view);
    }
    @Override public Optional<String> findOptMunicipalityCode(UUID organizationId) {
        return repository.findOptTerritory(Objects.requireNonNull(organizationId, "organizationId")).map(OptTerritory::municipalityCode);
    }
    @Override @Transactional(propagation = Propagation.MANDATORY) public OptTerritoryView lockOptTerritory(UUID organizationId) {
        return repository.findOptTerritoryForUpdate(Objects.requireNonNull(organizationId, "organizationId"))
                .map(TerritoryService::view).orElseThrow(() -> new IllegalArgumentException("Comune OPT non configurato"));
    }
    @Override public Set<String> adjacentCodes(String code) {
        return repository.adjacentCodes(aliases.canonical(requireMunicipality(code).code()));
    }
    @Override public boolean isLocal(String firstCode, String secondCode) {
        String first = aliases.canonical(requireMunicipality(firstCode).code());
        String second = aliases.canonical(requireMunicipality(secondCode).code());
        return first.equals(second) || repository.adjacentCodes(first).contains(second);
    }
    @Override public String canonicalCode(String code) { return aliases.canonical(code); }

    private Municipality requireMunicipality(String code) {
        return repository.findMunicipality(Municipality.canonicalCode(code))
                .orElseThrow(() -> new IllegalArgumentException("Comune non registrato"));
    }
    private void requireKnownOrganization(UUID id) {
        if (id == null || !organizations.existsById(id)) throw new IllegalArgumentException("OPT non riconosciuta");
    }
    private AuthenticatedActor actor() { return Objects.requireNonNull(actors.currentActor(), "currentActor"); }
    private void requireBanco() {
        if (actor().role() != ActorRole.BANCO) throw new AccessDeniedException("Territorio gestibile soltanto dal Banco");
    }
    private static MunicipalityView view(Municipality municipality) { return new MunicipalityView(municipality.code(), municipality.name()); }
    private static OptTerritoryView view(OptTerritory territory) {
        return new OptTerritoryView(territory.organizationId(), territory.municipalityCode(), territory.version());
    }
}
