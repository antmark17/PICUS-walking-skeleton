package it.picus.requests.application;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import it.picus.catalog.api.MeasureLookup;
import it.picus.catalog.api.MeasureUnavailableException;
import it.picus.catalog.api.MeasureView;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.AuthenticatedActor;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.requests.api.RequestUseCases;
import it.picus.requests.api.RequestView;
import it.picus.requests.domain.ServiceRequest;
import it.picus.requests.domain.ServiceRequestRepository;
import it.picus.requests.domain.RequestEvent;
import it.picus.requests.domain.RequestEventRepository;
import it.picus.requests.api.RequestEventType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RequestService implements RequestUseCases {
    private final ServiceRequestRepository repository;
    private final CurrentActorProvider currentActorProvider;
    private final OrganizationLookup organizationLookup;
    private final MeasureLookup measureLookup;
    private final RequestEventRepository events;

    public RequestService(
            ServiceRequestRepository repository,
            CurrentActorProvider currentActorProvider,
            OrganizationLookup organizationLookup,
            MeasureLookup measureLookup,
            RequestEventRepository events) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.currentActorProvider = Objects.requireNonNull(currentActorProvider, "currentActorProvider");
        this.organizationLookup = Objects.requireNonNull(organizationLookup, "organizationLookup");
        this.measureLookup = Objects.requireNonNull(measureLookup, "measureLookup");
        this.events = Objects.requireNonNull(events, "events");
    }

    @Override
    @Transactional
    public UUID submitRequest(String misuraRichiesta) {
        UUID organizationId = requireKnownOpt();
        MeasureView measure = measureLookup.findByName(misuraRichiesta)
                .filter(MeasureView::active).orElseThrow(MeasureUnavailableException::new);
        return saveNewRequest(organizationId, measure);
    }

    @Override
    @Transactional
    public UUID submitRequest(String misuraRichiesta, UUID submissionId) {
        if (submissionId == null) return submitRequest(misuraRichiesta);
        UUID organizationId = requireKnownOpt();
        var recorded = repository.findById(submissionId);
        if (recorded.isPresent() && recorded.get().getOrganizationId().equals(organizationId)
                && recorded.get().getMisuraRichiesta().equals(misuraRichiesta)) {
            return submissionId;
        }
        MeasureView measure = measureLookup.findByName(misuraRichiesta)
                .filter(MeasureView::active).orElseThrow(MeasureUnavailableException::new);
        // An identifier already in use is never overwritten.
        return saveNewRequest(recorded.isPresent() ? UUID.randomUUID() : submissionId, organizationId, measure);
    }

    @Override
    @Transactional
    public UUID submitRequestForMeasure(UUID measureId) {
        UUID organizationId = requireKnownOpt();
        if (measureId == null) throw new MeasureUnavailableException();
        MeasureView measure = measureLookup.findById(measureId)
                .filter(MeasureView::active).orElseThrow(MeasureUnavailableException::new);
        return saveNewRequest(organizationId, measure);
    }

    private UUID requireKnownOpt() {
        UUID organizationId = currentOptOrganizationId();
        if (!organizationLookup.existsById(organizationId)) {
            throw new AccessDeniedException("Organizzazione OPT non riconosciuta");
        }

        return organizationId;
    }

    private UUID saveNewRequest(UUID organizationId, MeasureView measure) {
        return saveNewRequest(UUID.randomUUID(), organizationId, measure);
    }

    private UUID saveNewRequest(UUID requestId, UUID organizationId, MeasureView measure) {
        ServiceRequest request = ServiceRequest.createForMeasure(requestId, organizationId, measure.id(), measure.name());
        UUID id = repository.save(request).getId();
        AuthenticatedActor actor = currentActor();
        events.append(RequestEvent.create(id, RequestEventType.REQUEST_SUBMITTED, id, actor.username(), actor.role().name(), request.getCreatedAt(), null));
        return id;
    }

    @Override
    public List<RequestView> listMine() {
        UUID organizationId = currentOptOrganizationId();
        return repository.findByOrganizationId(organizationId).stream()
                .map(RequestService::toView)
                .toList();
    }

    @Override
    public RequestView getMine(UUID id) {
        Objects.requireNonNull(id, "id");
        UUID organizationId = currentOptOrganizationId();
        return repository.findByIdAndOrganizationId(id, organizationId)
                .map(RequestService::toView)
                .orElseThrow(() -> new RequestNotFoundException(id));
    }

    @Override
    public List<RequestView> listForBanco() {
        requireBanco();
        return repository.findAll().stream()
                .map(RequestService::toView)
                .toList();
    }

    @Override
    public RequestView getForBanco(UUID id) {
        Objects.requireNonNull(id, "id");
        requireBanco();
        return repository.findById(id)
                .map(RequestService::toView)
                .orElseThrow(() -> new RequestNotFoundException(id));
    }

    @Override
    @Transactional
    public void startProcessing(UUID id) {
        Objects.requireNonNull(id, "id");
        AuthenticatedActor actor = requireBanco();
        ServiceRequest request = repository.findByIdForUpdate(id)
                .orElseThrow(() -> new RequestNotFoundException(id));
        request.startProcessing();
        repository.save(request);
        events.append(RequestEvent.create(id, RequestEventType.PROCESSING_STARTED, id, actor.username(), actor.role().name(), request.getUpdatedAt(), null));
    }

    private UUID currentOptOrganizationId() {
        AuthenticatedActor actor = currentActor();
        if (actor.role() != ActorRole.OPT) {
            throw new AccessDeniedException("Operazione consentita soltanto alle OPT");
        }
        return actor.organizationId()
                .orElseThrow(() -> new AccessDeniedException("Identita OPT senza organizzazione"));
    }

    private AuthenticatedActor requireBanco() {
        AuthenticatedActor actor = currentActor();
        if (actor.role() != ActorRole.BANCO) {
            throw new AccessDeniedException("Operazione consentita soltanto al Banco");
        }
        return actor;
    }

    private AuthenticatedActor currentActor() {
        return Objects.requireNonNull(currentActorProvider.currentActor(), "currentActor");
    }

    static RequestView toView(ServiceRequest request) {
        return new RequestView(
                request.getId(),
                request.getOrganizationId(),
                request.getMisuraRichiesta(),
                request.getStatus(),
                request.getCreatedAt(),
                request.getMeasureId());
    }
}
