package it.picus.operators.api;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DutyRosterUseCases {
    record RosterEntry(DutyPeriod period, String operatorName) {}

    record InternalOperator(UUID id, String name) {}

    /** Vero solo per un operatore interno al Banco autenticato. */
    boolean currentOperatorHasRoster();

    List<DutyPeriod> mine(YearMonth month);

    DutyPeriod add(LocalDate date, LocalTime start, LocalTime end);

    DutyPeriod change(UUID id, long version, LocalDate date, LocalTime start, LocalTime end);

    void remove(UUID id, long version);

    List<RosterEntry> forBanco(YearMonth month, Optional<UUID> operatorId);

    List<InternalOperator> internalOperators();
}
