
package it.picus.identity.infrastructure.persistence;

import it.picus.identity.domain.OperatorAccount;
import it.picus.operators.api.OperatorDirectory;
import it.picus.operators.api.OperatorSummary;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class OperatorAccountService {

    private final SpringDataOperatorAccountRepository repository;
    private final OperatorDirectory operatorDirectory;
    private final PasswordEncoder passwordEncoder;

    public OperatorAccountService(
            SpringDataOperatorAccountRepository repository,
            OperatorDirectory operatorDirectory,
            PasswordEncoder passwordEncoder
    ) {
        this.repository = repository;
        this.operatorDirectory = operatorDirectory;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public void create(
            UUID operatorId,
            String username,
            String rawPassword
    ) {

        Objects.requireNonNull(operatorId, "operatorId");
        Objects.requireNonNull(username, "username");
        Objects.requireNonNull(rawPassword, "rawPassword");

        OperatorSummary operator = operatorDirectory
                .findById(operatorId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Operatore non esistente"
                        )
                );

        if (!operator.personalAccountEligible()) {
            throw new IllegalArgumentException(
                    "Tipologia non abilitata all'account personale"
            );
        }

        if (!username.matches("operator_[a-z0-9_]{1,55}")) {
            throw new IllegalArgumentException(
                    "Username operatore non valido"
            );
        }

        if (rawPassword.length() < 12
                || rawPassword.isBlank()
                || rawPassword.getBytes(
                        StandardCharsets.UTF_8
                ).length > 72) {

            throw new IllegalArgumentException(
                    "Password non valida"
            );
        }

        if (repository.existsById(operatorId)) {
            throw new IllegalArgumentException(
                    "Operatore gia' associato a un account"
            );
        }

        if (repository.existsByUsername(username)) {
            throw new IllegalArgumentException(
                    "Username gia' utilizzato"
            );
        }

        OperatorAccountEntity entity =
                new OperatorAccountEntity();

        entity.operatorId = operatorId;
        entity.username = username;
        entity.passwordHash =
                passwordEncoder.encode(rawPassword);

        entity.revoked = false;
        repository.saveAndFlush(entity);
    }

    public Optional<OperatorAccount> findByUsername(
            String username
    ) {

        return repository.findByUsername(username)
                .map(this::toDomain);
    }

    public Optional<OperatorAccount> findByOperatorId(
            UUID operatorId
    ) {

        return repository.findById(operatorId)
                .map(this::toDomain);
    }

    @Transactional
    public void resetPassword(UUID operatorId, String newPassword) {
        Objects.requireNonNull(operatorId, "operatorId");
        if (newPassword == null || newPassword.isBlank()
                || newPassword.length() < 12
                || newPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Password non valida");
        }
        OperatorAccountEntity entity = requireAccount(operatorId);
        if (!operatorDirectory.findById(operatorId)
                .filter(OperatorSummary::personalAccountEligible).isPresent()) {
            throw new IllegalArgumentException("Operatore non abilitato all'account personale");
        }
        if (passwordEncoder.matches(newPassword, entity.passwordHash)) {
            throw new IllegalArgumentException("La nuova password deve essere diversa dalla precedente");
        }
        entity.passwordHash = passwordEncoder.encode(newPassword);
        repository.saveAndFlush(entity);
    }

    @Transactional
    public void disable(UUID operatorId) {
        OperatorAccountEntity entity = requireAccount(operatorId);
        entity.revoked = true;
        repository.saveAndFlush(entity);
    }

    @Transactional
    public void restoreAccess(UUID operatorId, String newPassword) {
        OperatorAccountEntity entity = requireAccount(operatorId);
        if (!Boolean.TRUE.equals(entity.revoked)) {
            throw new IllegalArgumentException("Account non revocato");
        }
        if (operatorDirectory.findById(operatorId)
                .filter(o -> o.active() && o.personalAccountEligible()).isEmpty()) {
            throw new IllegalArgumentException("Operatore non attivo o non idoneo");
        }
        // resetPassword ruota l'hash, impedendo il riutilizzo delle vecchie sessioni.
        resetPassword(operatorId, newPassword);
        entity.revoked = false;
        repository.saveAndFlush(entity);
    }

    private OperatorAccountEntity requireAccount(UUID operatorId) {
        Objects.requireNonNull(operatorId, "operatorId");
        return repository.findById(operatorId).orElseThrow(() ->
                new NoSuchElementException("Account operatore non trovato"));
    }

    private OperatorAccount toDomain(
            OperatorAccountEntity entity
    ) {

        return new OperatorAccount(
                entity.operatorId,
                entity.username,
                entity.passwordHash,
                !Boolean.TRUE.equals(entity.revoked)
        );
    }
}
