
package it.picus.operators.domain;

import it.picus.operators.api.OperatorType;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Modello di dominio dell'anagrafica operatore.
 *
 * Non contiene credenziali di autenticazione
 * ne' informazioni sulle persone assistite.
 */
public record Operator(
        UUID id,
        String firstName,
        String lastName,
        OperatorType type,
        String email,
        String phone,
        boolean active,
        UUID organizationId,
        String municipalityCode,
        Set<UUID> measureIds
) {

    public Operator {

        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(firstName, "firstName");
        Objects.requireNonNull(lastName, "lastName");
        Objects.requireNonNull(type, "type");

        firstName = firstName.strip();
        lastName = lastName.strip();

        if (firstName.isBlank()) {
            throw new IllegalArgumentException(
                    "Il nome dell'operatore e' obbligatorio"
            );
        }

        if (lastName.isBlank()) {
            throw new IllegalArgumentException(
                    "Il cognome dell'operatore e' obbligatorio"
            );
        }

        if (type == OperatorType.ESTERNO_OPT
                && organizationId == null) {

            throw new IllegalArgumentException(
                    "Un operatore ESTERNO_OPT deve appartenere a una OPT"
            );
        }

        if (type != OperatorType.ESTERNO_OPT
                && organizationId != null) {

            throw new IllegalArgumentException(
                    "Solo ESTERNO_OPT puo' avere organizationId"
            );
        }

        email = normalizeOptionalContact(email);
        phone = normalizeOptionalContact(phone);
        municipalityCode = normalizeOptionalContact(municipalityCode);
        measureIds = measureIds == null ? Set.of() : Set.copyOf(measureIds);
        for (String value : new String[]{firstName, lastName, email, phone}) {
            if (value != null && value.length() > 255) {
                throw new IllegalArgumentException("Campo anagrafico troppo lungo");
            }
        }
        if (municipalityCode != null && municipalityCode.length() > 32) {
            throw new IllegalArgumentException("Codice comune troppo lungo");
        }
    }

    /** Costruttore compatibile con la V34 e con i contratti esistenti. */
    public Operator(UUID id, String firstName, String lastName, OperatorType type,
                    String email, String phone, boolean active, UUID organizationId) {
        this(id, firstName, lastName, type, email, phone, active, organizationId, null, Set.of());
    }

    /**
     * Indica se la tipologia consente
     * un account personale.
     */
    public boolean isPersonalAccountEligible() {
        return type.isPersonalAccountEligible();
    }

    /**
     * Verifica se l'anagrafica soddisfa
     * le condizioni necessarie per il login.
     *
     * Non sostituisce la verifica delle credenziali.
     */
    public boolean canLogin() {
        return active && isPersonalAccountEligible();
    }

    /**
     * Restituisce una nuova versione dell'anagrafica
     * con lo stato di attivazione richiesto.
     */
    public Operator withActive(boolean newActive) {

        return new Operator(
                id,
                firstName,
                lastName,
                type,
                email,
                phone,
                newActive,
                organizationId, municipalityCode, measureIds
        );
    }

    /** Dati che il profilo deve avere (US-ACC-03) e che un record precedente puo non avere ancora. */
    public List<String> missingProfileData() {
        var missing = new ArrayList<String>();
        if (email == null) missing.add("email");
        if (phone == null) missing.add("telefono");
        if (municipalityCode == null) missing.add("territorio");
        if (measureIds.isEmpty()) missing.add("misure erogabili");
        return List.copyOf(missing);
    }

    private static String normalizeOptionalContact(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        return value.strip();
    }
}
