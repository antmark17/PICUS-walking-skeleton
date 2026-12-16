package it.picus.identity.infrastructure;

import it.picus.identity.api.ActorRole;
import it.picus.identity.domain.OperatorAccount;
import it.picus.identity.domain.OptAccount;
import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.identity.infrastructure.persistence.OptAccountService;
import it.picus.operators.api.OperatorDirectory;
import it.picus.operators.api.OperatorSummary;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.UUID;

/**
 * Servizio di autenticazione PICUS.
 *
 * BANCO: account dimostrativo in memoria.
 * OPT e OPERATORE: account persistenti nel database.
 */
@Service
public final class DemoUserDetailsService
        implements UserDetailsService {

    private final PicusUserPrincipal banco;

    private final OperatorAccountService operatorAccounts;
    private final OperatorDirectory operatorDirectory;
    private final OptAccountService optAccounts;

    public DemoUserDetailsService(
            PasswordEncoder encoder,
            @Value("${PICUS_DEMO_PASSWORD:}")
            String configuredPassword,
            OperatorAccountService operatorAccounts,
            OperatorDirectory operatorDirectory,
            OptAccountService optAccounts
    ) {

        Objects.requireNonNull(encoder, "encoder");

        this.operatorAccounts = operatorAccounts;
        this.operatorDirectory = operatorDirectory;
        this.optAccounts = optAccounts;

        String rawPassword =
                configuredPassword == null
                        || configuredPassword.isBlank()
                        ? UUID.randomUUID().toString()
                        : configuredPassword;

        this.banco = new PicusUserPrincipal(
                "banco",
                encoder.encode(rawPassword),
                ActorRole.BANCO,
                null
        );
    }

    @Override
    public UserDetails loadUserByUsername(String username)
            throws UsernameNotFoundException {

        if (username == null) {
            throw new UsernameNotFoundException(
                    "Utente non trovato"
            );
        }

        if ("banco".equals(username)) {
            return banco;
        }

        if (username.startsWith("opt_")) {
            return loadOpt(username);
        }

        if (username.startsWith("operator_")) {
            return loadOperator(username);
        }

        throw new UsernameNotFoundException(
                "Utente non trovato"
        );
    }

    private PicusUserPrincipal loadOpt(String username) {

        OptAccount account = optAccounts
                .findByUsername(username)
                .orElseThrow(() ->
                        new UsernameNotFoundException(
                                "Utente non trovato"
                        )
                );

        return new PicusUserPrincipal(
                account.username(),
                account.passwordHash(),
                ActorRole.OPT,
                account.organizationId(),
                null,
                account.enabled()
        );
    }

    private PicusUserPrincipal loadOperator(String username) {

        OperatorAccount account = operatorAccounts
                .findByUsername(username)
                .orElseThrow(() ->
                        new UsernameNotFoundException(
                                "Utente non trovato"
                        )
                );

        OperatorSummary operator = operatorDirectory
                .findById(account.operatorId())
                .orElseThrow(() ->
                        new UsernameNotFoundException(
                                "Utente non trovato"
                        )
                );

        boolean enabled =
                operator.active()
                        && operator.personalAccountEligible()
                        && account.enabled();

        return new PicusUserPrincipal(
                account.username(),
                account.passwordHash(),
                ActorRole.OPERATORE,
                null,
                account.operatorId(),
                enabled
        );
    }
}