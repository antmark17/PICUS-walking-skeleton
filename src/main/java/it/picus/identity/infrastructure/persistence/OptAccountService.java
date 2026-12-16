package it.picus.identity.infrastructure.persistence;

import it.picus.identity.domain.OptAccount;
import it.picus.organizations.api.OrganizationLookup;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.NoSuchElementException;

@Service
@Transactional(readOnly = true)
public class OptAccountService {

    private final SpringDataOptAccountRepository repository;
    private final OrganizationLookup organizationLookup;
    private final PasswordEncoder passwordEncoder;

    public OptAccountService(
            SpringDataOptAccountRepository repository,
            OrganizationLookup organizationLookup,
            PasswordEncoder passwordEncoder) {

        this.repository = repository;
        this.organizationLookup = organizationLookup;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public void create(
            UUID organizationId,
            String username,
            String rawPassword) {

        Objects.requireNonNull(
                organizationId,
                "organizationId");

        if (!organizationLookup.existsById(organizationId)) {

            throw new IllegalArgumentException(
                    "Organizzazione OPT non esistente");
        }

        validateUsername(username);
        validatePassword(rawPassword);

        if (repository.existsById(organizationId)) {

            throw new IllegalArgumentException(
                    "OPT gia' associata a un account");
        }

        if (repository.existsByUsername(username)) {

            throw new IllegalArgumentException(
                    "Username gia' utilizzato");
        }

        OptAccountEntity entity = new OptAccountEntity();

        entity.organizationId = organizationId;
        entity.username = username;
        entity.passwordHash = passwordEncoder.encode(rawPassword);

        entity.enabled = true;

        repository.saveAndFlush(entity);
    }

    public Optional<OptAccount> findByUsername(
            String username) {

        if (username == null) {
            return Optional.empty();
        }

        return repository.findByUsername(username)
                .map(this::toDomain);
    }

    public Optional<OptAccount> findByOrganizationId(
            UUID organizationId) {

        if (organizationId == null) {
            return Optional.empty();
        }

        return repository.findById(organizationId)
                .map(this::toDomain);
    }

    @Transactional
    public void resetPassword(
            UUID organizationId,
            String newPassword) {

        Objects.requireNonNull(
                organizationId,
                "organizationId");

        validatePassword(newPassword);

        OptAccountEntity entity = requireAccount(organizationId);

        if (passwordEncoder.matches(
                newPassword,
                entity.passwordHash)) {

            throw new IllegalArgumentException(
                    "La nuova password deve essere diversa dalla precedente");
        }

        entity.passwordHash = passwordEncoder.encode(newPassword);

        repository.saveAndFlush(entity);
    }

    @Transactional
    public void disable(UUID organizationId) {

        Objects.requireNonNull(
                organizationId,
                "organizationId");

        OptAccountEntity entity = requireAccount(organizationId);

        entity.enabled = false;

        repository.saveAndFlush(entity);
    }

    private OptAccountEntity requireAccount(
            UUID organizationId) {

        return repository.findById(organizationId)
                .orElseThrow(() -> new NoSuchElementException(
                        "Account OPT non trovato"));
    }

    private void validateUsername(String username) {

        if (username == null
                || !username.matches("opt_[a-z0-9_]{1,60}")) {

            throw new IllegalArgumentException(
                    "Username OPT non valido");
        }
    }

    private void validatePassword(String rawPassword) {

        if (rawPassword == null
                || rawPassword.isBlank()
                || rawPassword.length() < 12
                || rawPassword.getBytes(
                        StandardCharsets.UTF_8).length > 72) {

            throw new IllegalArgumentException(
                    "Password non valida");
        }
    }

    private OptAccount toDomain(OptAccountEntity entity) {

        return new OptAccount(
                entity.organizationId,
                entity.username,
                entity.passwordHash,
                entity.enabled);
    }
}