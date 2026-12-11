package it.picus.providers.application;

import it.picus.catalog.api.*;
import it.picus.identity.api.*;
import it.picus.matching.api.ProviderKind;
import it.picus.operators.api.*;
import it.picus.providers.api.*;
import it.picus.providers.domain.*;
import it.picus.territory.api.TerritoryLookup;
import java.time.Clock;
import java.util.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(readOnly = true)
public class ProfessionalOfferService implements ProfessionalOfferUseCases, ProfessionalOfferLookup,
        ProfessionalOfferSelectionLookup {
    private final ProfessionalOfferRepository repository;
    private final CurrentActorProvider actors;
    private final OperatorDirectory operators;
    private final MeasureLookup measures;
    private final TerritoryLookup territories;
    private final Clock clock;
    public ProfessionalOfferService(ProfessionalOfferRepository repository, CurrentActorProvider actors,
            OperatorDirectory operators, MeasureLookup measures, TerritoryLookup territories,
            @Qualifier("providerOfferClock") Clock clock) {
        this.repository = repository; this.actors = actors; this.operators = operators;
        this.measures = measures; this.territories = territories; this.clock = clock;
    }

    @Override @Transactional public ProfessionalOfferView submitMine(ProfessionalOfferCommand command) {
        AuthenticatedActor actor = requireOperator();
        return submit(ProviderKind.PROGRAM_OPERATOR, actor.operatorId().orElseThrow(), command, actor);
    }
    @Override @Transactional public ProfessionalOfferView registerRemoteForBanco(UUID operatorId, ProfessionalOfferCommand command) {
        AuthenticatedActor actor = requireBanco();
        return submit(ProviderKind.PICUS_REMOTE, operatorId, command, actor);
    }
    private ProfessionalOfferView submit(ProviderKind kind, UUID operatorId, ProfessionalOfferCommand command, AuthenticatedActor actor) {
        Objects.requireNonNull(command, "command"); requireEligibleOperator(operatorId);
        var offer = ProfessionalOffer.submit(kind, operatorId, command, clock.instant()); requireReady(offer);
        if (repository.findByKindAndOperatorIdAndMeasureId(kind, operatorId, offer.measureId()).isPresent()) {
            throw new ProviderOfferConflictException("Offerta gia presente: aggiorna quella esistente");
        }
        return view(saveWithEvent(offer, actor));
    }
    @Override @Transactional public ProfessionalOfferView updateMine(UUID offerId, long expectedVersion, ProfessionalOfferCommand command) {
        AuthenticatedActor actor = requireOperator();
        UUID operatorId = actor.operatorId().orElseThrow();
        ProfessionalOffer offer = requireOffer(offerId);
        if (offer.kind() != ProviderKind.PROGRAM_OPERATOR || !offer.operatorId().equals(operatorId)) throw new ProviderOfferNotFoundException();
        return update(offer, expectedVersion, command, actor);
    }
    @Override @Transactional public ProfessionalOfferView updateForBanco(UUID offerId, long expectedVersion, ProfessionalOfferCommand command) {
        AuthenticatedActor actor = requireBanco();
        ProfessionalOffer offer = requireOffer(offerId);
        if (offer.kind() != ProviderKind.PICUS_REMOTE) throw new ProviderOfferConflictException("Solo le offerte remote sono gestite dal Banco");
        return update(offer, expectedVersion, command, actor);
    }
    private ProfessionalOfferView update(ProfessionalOffer offer, long expectedVersion, ProfessionalOfferCommand command, AuthenticatedActor actor) {
        checkVersion(offer, expectedVersion); Objects.requireNonNull(command, "command");
        ProfessionalOffer next = offer.resubmit(command, clock.instant()); requireReady(next);
        return view(next == offer ? offer : saveWithEvent(next, actor));
    }
    @Override @Transactional public ProfessionalOfferView suspendMine(UUID offerId, long expectedVersion) {
        AuthenticatedActor actor = requireOperator(); UUID id = actor.operatorId().orElseThrow();
        ProfessionalOffer offer = requireOffer(offerId);
        if (offer.kind() != ProviderKind.PROGRAM_OPERATOR || !offer.operatorId().equals(id)) throw new ProviderOfferNotFoundException();
        checkVersion(offer, expectedVersion);
        var next = offer.decide(ProviderOfferStatus.SUSPENDED, actor.username(), OfferReviewReason.OPT_WITHDRAWAL, clock.instant());
        return view(next == offer ? offer : saveWithEvent(next, actor));
    }
    @Override public List<ProfessionalOfferView> listMine() {
        UUID id = requireOperator().operatorId().orElseThrow();
        return repository.findByOperatorId(id).stream().filter(o -> o.kind() == ProviderKind.PROGRAM_OPERATOR).map(this::view).toList();
    }
    @Override public List<ProfessionalOfferView> listForBanco() { requireBanco(); return repository.findAll().stream().map(this::view).toList(); }
    @Override @Transactional public ProfessionalOfferView approve(UUID offerId, long expectedVersion) {
        AuthenticatedActor actor = requireBanco(); ProfessionalOffer offer = requireOffer(offerId); checkVersion(offer, expectedVersion); requireReady(offer);
        return view(saveWithEvent(offer.decide(ProviderOfferStatus.APPROVED, actor.username(), null, clock.instant()), actor));
    }
    @Override @Transactional public ProfessionalOfferView reject(UUID offerId, long expectedVersion, OfferReviewReason reason) {
        AuthenticatedActor actor = requireBanco();
        if (reason != OfferReviewReason.DETAILS_TO_REVIEW && reason != OfferReviewReason.CAPACITY_NOT_CONFIRMED) throw new IllegalArgumentException("Motivo non valido");
        ProfessionalOffer offer = requireOffer(offerId); checkVersion(offer, expectedVersion);
        boolean approvedVersionRetained = offer.approvedVersion() != null;
        ProfessionalOffer next = offer.decide(ProviderOfferStatus.REJECTED, actor.username(), reason, clock.instant());
        return view(saveWithEvent(next, actor, ProviderOfferStatus.REJECTED, reason, approvedVersionRetained));
    }
    @Override @Transactional public ProfessionalOfferView suspendForBanco(UUID offerId, long expectedVersion) {
        AuthenticatedActor actor = requireBanco(); ProfessionalOffer offer = requireOffer(offerId); checkVersion(offer, expectedVersion);
        var next = offer.decide(ProviderOfferStatus.SUSPENDED, actor.username(), OfferReviewReason.BANCO_SUSPENSION, clock.instant());
        return view(next == offer ? offer : saveWithEvent(next, actor));
    }
    @Override public List<OfferEventView> getHistory(UUID offerId) {
        ProfessionalOffer offer = requireOffer(offerId); AuthenticatedActor actor = actor();
        if (actor.role() != ActorRole.BANCO && (actor.role() != ActorRole.OPERATORE
                || actor.operatorId().filter(offer.operatorId()::equals).isEmpty())) throw new ProviderOfferNotFoundException();
        return repository.history(offerId).stream().map(e -> new OfferEventView(e.id(), e.offerId(), e.offerVersion(),
                e.status(), e.actorUsername(), e.actorRole(), e.occurredAt(), Optional.ofNullable(e.reason()),
                e.approvedVersionRetained())).toList();
    }

    @Override public List<ProfessionalOfferView> findEligibleForMeasure(UUID measureId, ProviderKind kind) {
        if (kind != ProviderKind.PROGRAM_OPERATOR && kind != ProviderKind.PICUS_REMOTE) return List.of();
        return repository.findApprovedByMeasureAndKind(Objects.requireNonNull(measureId), kind).stream()
                .filter(this::eligible).map(this::selectionView).toList();
    }
    @Override public Optional<ProfessionalOfferView> findEligibleById(UUID offerId) {
        return repository.findById(Objects.requireNonNull(offerId)).filter(this::eligible).map(this::selectionView);
    }
    @Override @Transactional(propagation = Propagation.MANDATORY) public Optional<ProfessionalOfferView> lockEligible(UUID offerId) {
        return repository.findByIdForUpdate(Objects.requireNonNull(offerId)).filter(this::eligible).map(this::selectionView);
    }
    @Override @Transactional(propagation = Propagation.MANDATORY) public void lockCalendar(UUID operatorId) {
        if (repository.lockCalendar(Objects.requireNonNull(operatorId)).isEmpty()) {
            throw new ProviderOfferConflictException("Calendario professionista non configurato");
        }
    }

    private void requireReady(ProfessionalOffer offer) {
        requireEligibleOperator(offer.operatorId());
        var measure = measures.findById(offer.measureId()).filter(MeasureView::active).orElseThrow(MeasureUnavailableException::new);
        if (offer.modes().contains(DeliveryMode.REMOTE) && !measure.remoteAllowed()) throw new IllegalArgumentException("Misura non erogabile da remoto");
        if (!offer.municipalityCode().isEmpty() && territories.findMunicipality(offer.municipalityCode()).isEmpty()) throw new IllegalArgumentException("Comune non registrato");
    }
    private boolean eligible(ProfessionalOffer offer) {
        ProfessionalOffer approved = offer.approvedForSelection().orElse(null);
        if (approved == null || !eligibleOperator(approved.operatorId())) return false;
        var measure = measures.findById(approved.measureId());
        return measure.filter(m -> m.active() && (!approved.modes().contains(DeliveryMode.REMOTE) || m.remoteAllowed())).isPresent()
                && (approved.municipalityCode().isEmpty() || territories.findMunicipality(approved.municipalityCode()).isPresent());
    }
    private boolean eligibleOperator(UUID id) {
        return operators.findById(id).filter(o -> o.active() && o.personalAccountEligible()
                && o.type().isPersonalAccountEligible()).isPresent();
    }
    private void requireEligibleOperator(UUID id) { if (!eligibleOperator(Objects.requireNonNull(id))) throw new IllegalArgumentException("Operatore non attivo o non idoneo"); }
    private ProfessionalOffer saveWithEvent(ProfessionalOffer offer, AuthenticatedActor actor) {
        return saveWithEvent(offer, actor, offer.status(), offer.reason(), false);
    }
    private ProfessionalOffer saveWithEvent(ProfessionalOffer offer, AuthenticatedActor actor,
            ProviderOfferStatus eventStatus, OfferReviewReason eventReason, boolean approvedVersionRetained) {
        try {
            ProfessionalOffer saved = repository.save(offer);
            repository.appendEvent(new ProfessionalOfferEvent(UUID.randomUUID(), saved.id(), saved.version(), eventStatus,
                    actor.username(), actor.role().name(), clock.instant(), eventReason, approvedVersionRetained));
            return saved;
        } catch (OptimisticLockingFailureException | DataIntegrityViolationException ex) {
            throw new ProviderOfferConflictException("Offerta modificata contemporaneamente", ex);
        }
    }
    private ProfessionalOfferView view(ProfessionalOffer offer) {
        return new ProfessionalOfferView(offer.id(), offer.kind(), offer.operatorId(), offer.measureId(),
                offer.municipalityCode().isEmpty() ? Optional.empty() : Optional.of(offer.municipalityCode()), offer.modes(),
                offer.venue().isEmpty() ? Optional.empty() : Optional.of(offer.venue()), offer.availability(), offer.unavailability(),
                offer.status(), eligible(offer), offer.version(), offer.submittedAt(), Optional.ofNullable(offer.decidedAt()),
                Optional.ofNullable(offer.decidedBy()), Optional.ofNullable(offer.reason()));
    }
    private ProfessionalOfferView selectionView(ProfessionalOffer offer) {
        return view(offer.approvedForSelection().orElseThrow());
    }
    private ProfessionalOffer requireOffer(UUID id) { return repository.findById(Objects.requireNonNull(id)).orElseThrow(ProviderOfferNotFoundException::new); }
    private void checkVersion(ProfessionalOffer offer, long version) { if (version < 0 || offer.version() == null || offer.version() != version) throw new ProviderOfferConflictException("Offerta modificata: aggiorna i dati"); }
    private AuthenticatedActor actor() { return Objects.requireNonNull(actors.currentActor()); }
    private AuthenticatedActor requireBanco() { AuthenticatedActor a = actor(); if (a.role() != ActorRole.BANCO) throw new AccessDeniedException("Operazione riservata al Banco"); return a; }
    private AuthenticatedActor requireOperator() { AuthenticatedActor a = actor(); if (a.role() != ActorRole.OPERATORE || a.operatorId().isEmpty()) throw new AccessDeniedException("Operazione riservata agli operatori"); requireEligibleOperator(a.operatorId().orElseThrow()); return a; }
}
