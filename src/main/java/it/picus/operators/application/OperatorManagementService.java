package it.picus.operators.application;

import it.picus.catalog.api.MeasureLookup;
import it.picus.identity.api.ActorRole;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.identity.application.OperatorAccountManagementService;
import it.picus.operators.api.OperatorType;
import it.picus.operators.domain.Operator;
import it.picus.operators.domain.OperatorRepository;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.territory.api.TerritoryLookup;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;

/** Anagrafica amministrativa; le misure dichiarate non equivalgono a offerte approvate G2. */
@Service
@Transactional(readOnly = true)
public class OperatorManagementService {
    private final OperatorRepository operators;
    private final OperatorAccountManagementService accounts;
    private final CurrentActorProvider actors;
    private final OrganizationLookup organizations;
    private final MeasureLookup measures;
    private final TerritoryLookup territories;

    public OperatorManagementService(OperatorRepository operators, OperatorAccountManagementService accounts,
            CurrentActorProvider actors, OrganizationLookup organizations, MeasureLookup measures,
            TerritoryLookup territories) {
        this.operators = operators;
        this.accounts = accounts;
        this.actors = actors;
        this.organizations = organizations;
        this.measures = measures;
        this.territories = territories;
    }

    public record ProfileData(String firstName, String lastName, OperatorType type, String email,
            String phone, UUID organizationId, String municipalityCode, Set<UUID> measureIds) {}

    public List<Operator> list() {
        requireBanco();
        return operators.findAll();
    }

    public OperatorRepository.Versioned detail(UUID id) {
        requireBanco();
        return operators.findVersioned(id).orElseThrow(() -> new NoSuchElementException("Operatore non trovato"));
    }

    @Transactional
    public Operator register(ProfileData data, String username, String password) {
        requireBanco();
        Operator candidate = validated(UUID.randomUUID(), true, data);
        requireCompleteProfile(candidate, Set.of());
        requireCredentials(candidate.isPersonalAccountEligible(), username, password);
        Operator saved = operators.create(candidate);
        if (saved.isPersonalAccountEligible()) {
            accounts.createAccount(saved.id(), username, password);
        }
        return saved;
    }

    @Transactional
    public Operator update(UUID id, long version, boolean active, ProfileData data,
            String username, String password) {
        requireBanco();
        OperatorRepository.Versioned current = requireLocked(id);
        if (current.version() != version) {
            throw new OptimisticLockingFailureException("Profilo modificato: ricaricare la pagina");
        }
        Operator candidate = validated(id, active, data);
        // Un profilo storico incompleto si puo sempre disattivare: non si inventano recapiti.
        if (active) requireCompleteProfile(candidate, current.operator().measureIds());
        var account = accounts.findAccount(id);
        boolean needsNewAccount = candidate.canLogin() && account.isEmpty();
        requireCredentials(needsNewAccount, username, password);
        Operator saved = operators.update(candidate, version)
                .orElseThrow(() -> new NoSuchElementException("Operatore non trovato"));
        if (!saved.canLogin() && account.filter(OperatorAccountManagementService.AccountStatus::enabled).isPresent()) {
            accounts.disableAccount(id);
        }
        if (needsNewAccount) {
            accounts.createAccount(id, username, password);
        }
        // Un account gia revocato non torna attivo cambiando tipologia/stato.
        return saved;
    }

    @Transactional
    public void createAccount(UUID id, String username, String password) {
        requireBanco();
        if (!requireLocked(id).operator().canLogin()) {
            throw new IllegalArgumentException("Operatore non attivo o non idoneo");
        }
        accounts.createAccount(id, username, password);
    }

    @Transactional
    public void restoreAccess(UUID id, String newPassword) {
        requireBanco();
        if (!requireLocked(id).operator().canLogin()) {
            throw new IllegalArgumentException("Operatore non attivo o non idoneo");
        }
        accounts.restoreAccess(id, newPassword);
    }

    private OperatorRepository.Versioned requireLocked(UUID id) {
        return operators.lockVersioned(id).orElseThrow(() -> new NoSuchElementException("Operatore non trovato"));
    }

    private Operator validated(UUID id, boolean active, ProfileData data) {
        if (data == null || data.firstName() == null || data.lastName() == null || data.type() == null) {
            throw new IllegalArgumentException("Anagrafica incompleta");
        }
        Operator result = new Operator(id, data.firstName(), data.lastName(), data.type(), data.email(),
                data.phone(), active, data.organizationId(), data.municipalityCode(), data.measureIds());
        if (result.organizationId() != null && !organizations.existsById(result.organizationId())) {
            throw new IllegalArgumentException("OPT non registrata");
        }
        if (result.municipalityCode() != null && territories.findMunicipality(result.municipalityCode()).isEmpty()) {
            throw new IllegalArgumentException("Comune non registrato");
        }
        for (UUID measureId : result.measureIds()) {
            if (measures.findById(measureId).isEmpty()) {
                throw new IllegalArgumentException("Misura non registrata");
            }
        }
        return result;
    }

    private void requireCompleteProfile(Operator candidate, Set<UUID> alreadyAssigned) {
        var missing = candidate.missingProfileData();
        if (!missing.isEmpty()) {
            throw new ProfileValidationException("Completa i dati obbligatori del profilo: " + String.join(", ", missing) + ".");
        }
        if (!candidate.email().matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new ProfileValidationException("Indirizzo email non valido.");
        }
        for (UUID measureId : candidate.measureIds()) {
            if (!alreadyAssigned.contains(measureId) && !measures.findById(measureId).orElseThrow().active()) {
                throw new ProfileValidationException("Una misura disattivata non puo essere aggiunta al profilo.");
            }
        }
    }
    private void requireCredentials(boolean needed, String username, String password) {
        boolean hasUsername = username != null && !username.isBlank();
        boolean hasPassword = password != null && !password.isBlank();
        if (needed ? !hasUsername || !hasPassword : hasUsername || hasPassword) {
            throw new IllegalArgumentException(needed ? "Credenziali obbligatorie" : "Credenziali non previste");
        }
    }

    private void requireBanco() {
        if (actors.currentActor().role() != ActorRole.BANCO) {
            throw new AccessDeniedException("Gestione operatori riservata al Banco");
        }
    }
}
