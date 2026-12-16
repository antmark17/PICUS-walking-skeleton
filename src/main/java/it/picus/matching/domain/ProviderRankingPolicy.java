package it.picus.matching.domain;

import it.picus.matching.api.*;
import it.picus.providers.api.DeliveryMode;
import it.picus.providers.api.DeclaredAvailability;
import java.util.*;

/** Policy pura: nessun DB, clock, assegnazione automatica o distanza inventata. */
public final class ProviderRankingPolicy {
    public RankingOutcome rank(UUID measureId, boolean remoteAllowed, String requesterMunicipality,
            Set<String> directNeighbors, List<RankableProvider> providers, Set<ProviderKey> excluded) {
        Objects.requireNonNull(measureId, "measureId");
        if (requesterMunicipality == null || requesterMunicipality.isBlank()) throw new IllegalArgumentException("Comune richiedente obbligatorio");
        Objects.requireNonNull(directNeighbors, "directNeighbors"); Objects.requireNonNull(excluded, "excluded");
        // Ammissibili: offerta valida e, per chi opera sul territorio, stesso comune o comune direttamente confinante.
        var eligible = providers.stream().filter(candidate -> eligible(measureId, remoteAllowed, candidate.supply(), excluded)
                && withinReach(candidate.supply(), requesterMunicipality, directNeighbors)).toList();
        // Il Centro PICUS da remoto e un ripiego: entra solo quando nessun erogatore del territorio e disponibile.
        if (eligible.stream().anyMatch(candidate -> candidate.supply().provider().kind() != ProviderKind.PICUS_REMOTE)) {
            eligible = eligible.stream().filter(candidate -> candidate.supply().provider().kind() != ProviderKind.PICUS_REMOTE).toList();
        }
        boolean allLoadsKnown = eligible.stream().allMatch(candidate -> candidate.activeAppointmentLoad().isPresent());
        boolean loadsKnown = allLoadsKnown;
        var ranked = eligible.stream().map(candidate -> toDto(candidate, requesterMunicipality, loadsKnown)).toList();
        Comparator<ProviderCandidateDto> order = territoryThenType();
        // Con un dato mancante il carico non viene confrontato a coppie: si evita un ordine non transitivo.
        if (allLoadsKnown) order = order.thenComparingLong(value -> value.activeAppointmentLoad().orElseThrow());
        order = order.thenComparing(value -> value.provider().id().toString()).thenComparing(value -> value.offerId().toString());
        List<ProviderCandidateDto> sorted = ranked.stream().sorted(order).toList();
        return new RankingOutcome(sorted.stream().filter(value -> value.tier() != RankingTier.PICUS_REMOTE).toList(),
                sorted.stream().filter(value -> value.tier() == RankingTier.PICUS_REMOTE).toList(), allLoadsKnown);
    }

    private static boolean withinReach(ProviderSupply supply, String requesterMunicipality, Set<String> neighbors) {
        if (supply.provider().kind() == ProviderKind.PICUS_REMOTE) return true;
        String code = supply.municipalityCode().orElseThrow();
        return code.equals(requesterMunicipality) || neighbors.contains(code);
    }

    /**
     * Ordine di priorita dei candidati, nell'ordine in cui decide:
     * 1. territorio: stesso comune, poi comune direttamente confinante (gli altri comuni non sono ammessi);
     * 2. a parita di territorio: operatore del programma (interno), poi OPT;
     * 3. a parita di territorio e tipo: meno appuntamenti attivi (solo se il carico e noto per tutti);
     * 4. identificativo stabile, per avere sempre lo stesso ordine.
     * Il tipo o il carico non fanno mai scavalcare un candidato territorialmente piu vicino.
     * Senza alcun erogatore territoriale disponibile resta, se la misura lo consente, il Centro PICUS da remoto.
     */
    public enum Criterion { TERRITORY, PROVIDER_TYPE, WORKLOAD, STABLE_ORDER }

    private static Comparator<ProviderCandidateDto> territoryThenType() {
        return Comparator.comparingInt((ProviderCandidateDto value) -> value.area().ordinal())
                .thenComparingInt(value -> providerTypePriority(value.provider().kind()));
    }

    /** Il criterio che mette {@code higher} davanti a {@code lower}: usato per spiegare l'ordine, non per calcolarlo. */
    public static Criterion decidedBy(ProviderCandidateDto higher, ProviderCandidateDto lower, boolean loadsComplete) {
        if (higher.area() != lower.area()) return Criterion.TERRITORY;
        if (higher.provider().kind() != lower.provider().kind()) return Criterion.PROVIDER_TYPE;
        if (loadsComplete && !higher.activeAppointmentLoad().equals(lower.activeAppointmentLoad())) return Criterion.WORKLOAD;
        return Criterion.STABLE_ORDER;
    }

    private static int providerTypePriority(ProviderKind kind) {
        return switch (kind) {
            case PROGRAM_OPERATOR -> 0;
            case OPT -> 1;
            case PICUS_REMOTE -> 2;
        };
    }

    private boolean eligible(UUID measureId, boolean remoteAllowed, ProviderSupply supply, Set<ProviderKey> excluded) {
        if (!supply.measureId().equals(measureId) || !supply.active() || !supply.approved()
                || excluded.contains(supply.provider()) || supply.modes().isEmpty() || supply.availability().isEmpty()) return false;
        if (supply.modes().contains(DeliveryMode.REMOTE) && !remoteAllowed) return false;
        if (supply.provider().kind() == ProviderKind.PICUS_REMOTE) {
            if (!remoteAllowed || !supply.modes().contains(DeliveryMode.REMOTE)) return false;
        } else if (supply.municipalityCode().isEmpty() || supply.municipalityCode().get().isBlank()) return false;
        if (supply.modes().contains(DeliveryMode.IN_PERSON) && supply.venue().filter(value -> !value.isBlank()).isEmpty()) return false;
        if (supply.provider().kind() == ProviderKind.OPT
                && (supply.recipient().type() != ProposalRecipient.Type.OPT_ORGANIZATION || !supply.recipient().id().equals(supply.provider().id()))) return false;
        if (supply.provider().kind() == ProviderKind.PROGRAM_OPERATOR
                && (supply.recipient().type() != ProposalRecipient.Type.PROGRAM_OPERATOR || !supply.recipient().id().equals(supply.provider().id()))) return false;
        if (supply.provider().kind() == ProviderKind.PICUS_REMOTE
                && (supply.recipient().type() != ProposalRecipient.Type.PROGRAM_OPERATOR || !supply.recipient().id().equals(supply.provider().id()))) return false;
        new DeclaredAvailability(supply.availability(), supply.unavailability());
        return true;
    }

    private ProviderCandidateDto toDto(RankableProvider candidate, String requesterMunicipality, boolean loadsComplete) {
        ProviderSupply supply = candidate.supply();
        GeographicArea area = supply.provider().kind() == ProviderKind.PICUS_REMOTE ? GeographicArea.REMOTE
                : supply.municipalityCode().get().equals(requesterMunicipality) ? GeographicArea.SAME_MUNICIPALITY
                : GeographicArea.ADJACENT_MUNICIPALITY;
        RankingTier tier = switch (supply.provider().kind()) {
            case OPT -> RankingTier.LOCAL_OPT;
            case PROGRAM_OPERATOR -> RankingTier.LOCAL_PROGRAM_OPERATOR;
            case PICUS_REMOTE -> RankingTier.PICUS_REMOTE;
        };
        var reasons = new ArrayList<>(List.of("Misura compatibile", "Offerta attiva e approvata", "Disponibilita dichiarata, da verificare per l'appuntamento"));
        reasons.add(switch (area) {
            case SAME_MUNICIPALITY -> "Stesso comune della OPT richiedente";
            case ADJACENT_MUNICIPALITY -> "Comune direttamente confinante";
            case OTHER_MUNICIPALITY -> throw new IllegalStateException("Comune non ammesso per l'abbinamento");
            case REMOTE -> "Fallback Centro PICUS da remoto";
        });
        if (!loadsComplete) reasons.add("Ordine provvisorio a parita di fascia e area: carico non completamente disponibile");
        var declared = new DeclaredAvailability(supply.availability(), supply.unavailability());
        return new ProviderCandidateDto(supply.offerId(), supply.offerVersion(), supply.provider(), supply.recipient(), tier, area,
                supply.municipalityCode(), candidate.activeAppointmentLoad(), supply.modes(), supply.venue(),
                declared.weekly(), declared.exceptions(), reasons);
    }
}
