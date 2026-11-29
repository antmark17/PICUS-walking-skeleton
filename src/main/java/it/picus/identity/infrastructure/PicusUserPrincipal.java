
package it.picus.identity.infrastructure;

import it.picus.identity.api.ActorRole;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.Serial;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Principal Spring Security per il sistema PICUS.
 * Conserva l'identita autenticata e lo stato dell'account.
 */
public record PicusUserPrincipal(
        String username,
        String password,
        ActorRole role,
        UUID organizationId,
        UUID operatorId,
        boolean enabled
) implements UserDetails {

    @Serial
    private static final long serialVersionUID = 1L;

    public PicusUserPrincipal {

        Objects.requireNonNull(username, "username");
        Objects.requireNonNull(password, "password");
        Objects.requireNonNull(role, "role");

        if (username.isBlank() || password.isBlank()) {
            throw new IllegalArgumentException(
                    "Username e password codificata sono obbligatori"
            );
        }

        switch (role) {

            case BANCO -> {
                if (organizationId != null || operatorId != null) {
                    throw new IllegalArgumentException(
                            "BANCO non deve avere organizationId o operatorId"
                    );
                }
            }

            case OPT -> {
                if (organizationId == null || operatorId != null) {
                    throw new IllegalArgumentException(
                            "OPT richiede solo organizationId"
                    );
                }
            }

            case OPERATORE -> {
                if (operatorId == null || organizationId != null) {
                    throw new IllegalArgumentException(
                            "OPERATORE richiede solo operatorId"
                    );
                }
            }
        }
    }

    /**
     * Costruttore mantenuto per compatibilita
     * con gli account e i test della baseline.
     */
    public PicusUserPrincipal(
            String username,
            String password,
            ActorRole role,
            UUID organizationId
    ) {
        this(
                username,
                password,
                role,
                organizationId,
                null,
                true
        );
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(
                new SimpleGrantedAuthority("ROLE_" + role.name())
        );
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public String toString() {
        return "PicusUserPrincipal[username=" + username
                + ", role=" + role
                + ", organizationId=" + organizationId
                + ", operatorId=" + operatorId
                + ", enabled=" + enabled + "]";
    }
}
