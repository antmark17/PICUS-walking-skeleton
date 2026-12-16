package it.picus.operators.application;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.operators.api.*;
import it.picus.operators.infrastructure.persistence.DutyPeriodEntity;
import it.picus.operators.infrastructure.persistence.SpringDataDutyPeriodRepository;
import java.time.*;
import java.util.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** US-DISP-01: l'identita dell'operatore viene sempre dal contesto di sicurezza. */
@Service
@Transactional(readOnly = true)
public class DutyRosterService implements DutyRosterUseCases {
    private static final ZoneId ROME = ZoneId.of("Europe/Rome");

    private final SpringDataDutyPeriodRepository periods;
    private final OperatorDirectory operators;
    private final CurrentActorProvider actors;

    public DutyRosterService(SpringDataDutyPeriodRepository periods, OperatorDirectory operators, CurrentActorProvider actors) {
        this.periods = periods;
        this.operators = operators;
        this.actors = actors;
    }

    @Override public boolean currentOperatorHasRoster() {
        var actor = actors.currentActor();
        return actor.role() == ActorRole.OPERATORE && actor.operatorId().flatMap(operators::findById)
                .filter(o -> o.active() && o.type() == OperatorType.INTERNO_BANCO).isPresent();
    }

    @Override public List<DutyPeriod> mine(YearMonth month) {
        return periods.findByOperatorIdAndDateBetweenOrderByDateAscStartAsc(requireInternal(), month.atDay(1), month.atEndOfMonth())
                .stream().map(DutyPeriodEntity::toPeriod).toList();
    }

    @Override @Transactional public DutyPeriod add(LocalDate date, LocalTime start, LocalTime end) {
        return save(new DutyPeriodEntity(requireInternal()), date, start, end);
    }

    @Override @Transactional public DutyPeriod change(UUID id, long version, LocalDate date, LocalTime start, LocalTime end) {
        return save(owned(id, version), date, start, end);
    }

    @Override @Transactional public void remove(UUID id, long version) {
        periods.delete(owned(id, version));
    }

    @Override public List<RosterEntry> forBanco(YearMonth month, Optional<UUID> operatorId) {
        requireBanco();
        var names = new HashMap<UUID, String>();
        internalOperators().forEach(o -> names.put(o.id(), o.name()));
        return periods.findByDateBetweenOrderByDateAscStartAsc(month.atDay(1), month.atEndOfMonth()).stream()
                .filter(p -> names.containsKey(p.operatorId()) && operatorId.map(p.operatorId()::equals).orElse(true))
                .map(p -> new RosterEntry(p.toPeriod(), names.get(p.operatorId()))).toList();
    }

    @Override public List<InternalOperator> internalOperators() {
        requireBanco();
        return operators.listActive().stream().filter(o -> o.type() == OperatorType.INTERNO_BANCO)
                .map(o -> new InternalOperator(o.id(), o.firstName() + " " + o.lastName()))
                .sorted(Comparator.comparing(InternalOperator::name)).toList();
    }

    private DutyPeriod save(DutyPeriodEntity entity, LocalDate date, LocalTime start, LocalTime end) {
        if (date == null || start == null || end == null || !end.isAfter(start)) {
            throw new DutyRosterException("Indica un giorno e un orario finale successivo a quello iniziale.");
        }
        if (date.isBefore(LocalDate.now(ROME))) {
            throw new DutyRosterException("La reperibilità si dichiara da oggi in poi.");
        }
        boolean overlaps = periods.findByOperatorIdAndDateBetweenOrderByDateAscStartAsc(entity.operatorId(), date, date).stream()
                .map(DutyPeriodEntity::toPeriod)
                .anyMatch(other -> !other.id().equals(entity.id()) && start.isBefore(other.end()) && other.start().isBefore(end));
        if (overlaps) throw new DutyRosterException("L’intervallo si sovrappone a uno già dichiarato nello stesso giorno.");
        entity.reschedule(date, start, end);
        return periods.saveAndFlush(entity).toPeriod();
    }

    private DutyPeriodEntity owned(UUID id, long version) {
        UUID operator = requireInternal();
        var entity = periods.findById(id).filter(p -> p.operatorId().equals(operator))
                .orElseThrow(() -> new DutyRosterException("Intervallo non trovato: ricarica la pagina."));
        if (entity.version() != version) throw new DutyRosterException("Intervallo modificato: ricarica la pagina.");
        return entity;
    }

    private UUID requireInternal() {
        if (!currentOperatorHasRoster()) throw new AccessDeniedException("Calendario riservato agli operatori interni al Banco");
        return actors.currentActor().operatorId().orElseThrow();
    }

    private void requireBanco() {
        if (actors.currentActor().role() != ActorRole.BANCO) throw new AccessDeniedException("Consultazione riservata al Banco");
    }
}
