
package it.picus.identity.infrastructure;

import it.picus.identity.api.ActorRole;
import it.picus.identity.domain.OperatorAccount;
import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.operators.api.OperatorDirectory;
import it.picus.operators.api.OperatorSummary;
import it.picus.organizations.api.DemoOrganizationIds;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Servizio di autenticazione PICUS.
 *
 * BANCO e OPT: account dimostrativi in memoria.
 * OPERATORE: account persistenti nel database.
 */
@Service
public final class DemoUserDetailsService
        implements UserDetailsService {

    private final Map<String, PicusUserPrincipal> users;

    private final OperatorAccountService operatorAccounts;
    private final OperatorDirectory operatorDirectory;

    public DemoUserDetailsService(
            PasswordEncoder encoder,
            @Value("${PICUS_DEMO_PASSWORD:}") String configuredPassword,
            OperatorAccountService operatorAccounts,
            OperatorDirectory operatorDirectory
    ) {

        Objects.requireNonNull(encoder, "encoder");

        this.operatorAccounts = operatorAccounts;
        this.operatorDirectory = operatorDirectory;

        String rawPassword =
                configuredPassword == null
                        || configuredPassword.isBlank()
                        ? UUID.randomUUID().toString()
                        : configuredPassword;

        this.users = Map.of(
                "banco",
                new PicusUserPrincipal(
                        "banco",
                        encoder.encode(rawPassword),
                        ActorRole.BANCO,
                        null
                ),

                "opt_a",
                new PicusUserPrincipal(
                        "opt_a",
                        encoder.encode(rawPassword),
                        ActorRole.OPT,
                        DemoOrganizationIds.OPT_A
                ),

                "opt_b",
                new PicusUserPrincipal(
                        "opt_b",
                        encoder.encode(rawPassword),
                        ActorRole.OPT,
                        DemoOrganizationIds.OPT_B
                )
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

        PicusUserPrincipal user = users.get(username);

        if (user != null) {
            return user;
        }

        if (!username.startsWith("operator_")) {
            throw new UsernameNotFoundException(
                    "Utente non trovato"
            );
        }

        return loadOperator(username);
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
                        && operator.personalAccountEligible();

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
