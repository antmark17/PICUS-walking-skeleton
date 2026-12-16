package it.picus.reporting.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Voci della «Scheda operatore» Excel che non sono conteggi di beneficiari. Riguardano l'operatore che compila,
 * mai le persone assistite. Tutte facoltative: la firma resta sul documento originale.
 */
public record OperatorSheet(String birthPlace, LocalDate birthDate, String fiscalCode, Profession profession,
        Contract contract, Level level, BigDecimal hourlyCost, BigDecimal hoursWorked,
        Integer publicServiceHouseholds, Integer privateServiceHouseholds) {

    public enum Profession {
        ASSISTENTE_SOCIALE("Assistente sociale"), PSICOLOGO("Psicologo"),
        MEDIATORE_SOCIO_CULTURALE("Mediatore socio culturale");

        private final String label;

        Profession(String label) { this.label = label; }

        public String label() { return label; }
    }

    public enum Contract {
        FULL_TIME_INDETERMINATO("Dipendente full time - indeterminato"),
        PART_TIME_INDETERMINATO("Dipendente part-time - indeterminato"),
        FULL_TIME_DETERMINATO("Dipendente full time - determinato"),
        PART_TIME_DETERMINATO("Dipendente part-time - determinato"),
        COCOCO("Contratto Co.Co.Co."), PRESTAZIONE_OPERA("Contratto di prestazione d'opera"),
        OCCASIONALE("Prestazione occasionale");

        private final String label;

        Contract(String label) { this.label = label; }

        public String label() { return label; }
    }

    public enum Level { C3, D1, D2, D3, E1, E2 }

    public OperatorSheet {
        birthPlace = blankToNull(birthPlace);
        fiscalCode = blankToNull(fiscalCode);
        if (birthPlace != null && birthPlace.length() > 120) {
            throw new IllegalArgumentException("Luogo di nascita troppo lungo");
        }
        if (fiscalCode != null) {
            fiscalCode = fiscalCode.toUpperCase(Locale.ROOT);
            if (!fiscalCode.matches("[A-Z0-9]{16}")) {
                throw new IllegalArgumentException("Il codice fiscale dell'operatore ha 16 caratteri");
            }
        }
        if (birthDate != null && (birthDate.isAfter(LocalDate.now()) || birthDate.getYear() < 1900)) {
            throw new IllegalArgumentException("Data di nascita non valida");
        }
        requireRange(hourlyCost, 1_000, "Costo orario lordo");
        requireRange(hoursWorked, 1_000, "Ore prestate nel trimestre");
        if (publicServiceHouseholds != null && publicServiceHouseholds < 0
                || privateServiceHouseholds != null && privateServiceHouseholds < 0) {
            throw new IllegalArgumentException("I nuclei accompagnati non possono essere negativi");
        }
    }

    /** Null quando nessuna voce e compilata. */
    public static OperatorSheet of(String birthPlace, LocalDate birthDate, String fiscalCode, Profession profession,
            Contract contract, Level level, BigDecimal hourlyCost, BigDecimal hoursWorked,
            Integer publicServiceHouseholds, Integer privateServiceHouseholds) {
        var sheet = new OperatorSheet(birthPlace, birthDate, fiscalCode, profession, contract, level, hourlyCost,
                hoursWorked, publicServiceHouseholds, privateServiceHouseholds);
        return Stream.of(sheet.birthPlace, sheet.birthDate, sheet.fiscalCode, sheet.profession, sheet.contract,
                sheet.level, sheet.hourlyCost, sheet.hoursWorked, sheet.publicServiceHouseholds,
                sheet.privateServiceHouseholds).allMatch(java.util.Objects::isNull) ? null : sheet;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static void requireRange(BigDecimal value, int max, String field) {
        if (value != null && (value.signum() < 0 || value.compareTo(BigDecimal.valueOf(max)) > 0 || value.scale() > 2)) {
            throw new IllegalArgumentException(field + ": valore non valido");
        }
    }
}
