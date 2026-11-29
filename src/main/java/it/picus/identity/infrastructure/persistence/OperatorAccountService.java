
package it.picus.identity.infrastructure.persistence;

import it.picus.identity.domain.OperatorAccount;
import it.picus.operators.api.OperatorDirectory;
import it.picus.operators.api.OperatorSummary;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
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

    private OperatorAccount toDomain(
            OperatorAccountEntity entity
    ) {

        return new OperatorAccount(
                entity.operatorId,
                entity.username,
                entity.passwordHash
        );
    }
}
