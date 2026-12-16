package it.picus.operators.api;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/** Intervallo in cui un operatore interno si dichiara reperibile. Non e un incarico ne la sua accettazione. */
public record DutyPeriod(UUID id, UUID operatorId, LocalDate date, LocalTime start, LocalTime end, long version) {}
