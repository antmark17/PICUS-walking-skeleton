package it.picus.catalog.application;

import it.picus.catalog.api.CatalogConflictException;
import it.picus.catalog.api.CatalogUseCases;
import it.picus.catalog.api.MeasureCommand;
import it.picus.catalog.api.MeasureLookup;
import it.picus.catalog.api.MeasureUnavailableException;
import it.picus.catalog.api.MeasureView;
import it.picus.catalog.domain.Measure;
import it.picus.catalog.domain.MeasureRepository;
import it.picus.identity.api.ActorRole;
import it.picus.identity.api.CurrentActorProvider;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CatalogService implements CatalogUseCases, MeasureLookup {
    @org.springframework.beans.factory.annotation.Value("${picus.catalog.academic:false}")
    private boolean academic;

    private boolean visible(Measure measure) {
        return !academic || !DemoCatalogSeed.EXCLUDED_FROM_ACADEMIC.contains(measure.id());
    }

    private final MeasureRepository repository;
    private final CurrentActorProvider actors;

    public CatalogService(MeasureRepository repository, CurrentActorProvider actors) {
        this.repository = repository;
        this.actors = actors;
    }

    @Override public List<MeasureView> listActiveMeasures() {
        var actor = Objects.requireNonNull(actors.currentActor(), "currentActor");
        if (actor.role() != ActorRole.OPT && actor.role() != ActorRole.BANCO && actor.role() != ActorRole.OPERATORE) {
            throw new AccessDeniedException("Accesso al catalogo non consentito");
        }
        return repository.findActive().stream().filter(this::visible).map(CatalogService::view).toList();
    }

    @Override public List<MeasureView> listForBanco() {
        requireBanco();
        return repository.findAll().stream().filter(this::visible).map(CatalogService::view).toList();
    }

    @Override @Transactional
    public MeasureView createMeasure(MeasureCommand command) {
        requireBanco();
        Objects.requireNonNull(command, "command");
        return save(Measure.create(command.name(), command.description(), command.remoteAllowed()));
    }

    @Override @Transactional
    public MeasureView updateMeasure(UUID id, long expectedVersion, MeasureCommand command) {
        requireBanco();
        Objects.requireNonNull(command, "command");
        Measure measure = requireVersion(id, expectedVersion);
        return save(measure.withDetails(command.name(), command.description(), command.remoteAllowed()));
    }

    @Override @Transactional
    public MeasureView setMeasureActive(UUID id, long expectedVersion, boolean active) {
        requireBanco();
        Measure measure = requireVersion(id, expectedVersion);
        return save(measure.withActive(active));
    }

    @Override public Optional<MeasureView> findById(UUID id) {
        return repository.findById(Objects.requireNonNull(id, "id")).map(CatalogService::view);
    }

    @Override public Optional<MeasureView> findByName(String name) {
        if (name == null || name.isBlank()) return Optional.empty();
        return repository.findByNameKey(name.strip().toLowerCase(Locale.ROOT)).map(CatalogService::view);
    }

    private Measure requireVersion(UUID id, long expectedVersion) {
        Measure measure = repository.findById(Objects.requireNonNull(id, "id"))
                .orElseThrow(MeasureUnavailableException::new);
        if (expectedVersion < 0 || measure.version() == null || measure.version() != expectedVersion) {
            throw new CatalogConflictException("La misura e stata modificata: aggiorna i dati");
        }
        return measure;
    }

    private MeasureView save(Measure measure) {
        repository.findByNameKey(measure.nameKey()).filter(other -> !other.id().equals(measure.id()))
                .ifPresent(other -> { throw new CatalogConflictException("Nome misura gia utilizzato"); });
        try {
            return view(repository.save(measure));
        } catch (OptimisticLockingFailureException | DataIntegrityViolationException exception) {
            throw new CatalogConflictException("Catalogo modificato contemporaneamente: aggiorna i dati", exception);
        }
    }

    private void requireBanco() {
        if (Objects.requireNonNull(actors.currentActor(), "currentActor").role() != ActorRole.BANCO) {
            throw new AccessDeniedException("Catalogo modificabile soltanto dal Banco");
        }
    }

    private static MeasureView view(Measure measure) {
        return new MeasureView(measure.id(), measure.name(), measure.description(),
                measure.active(), measure.remoteAllowed(), measure.version());
    }
}
