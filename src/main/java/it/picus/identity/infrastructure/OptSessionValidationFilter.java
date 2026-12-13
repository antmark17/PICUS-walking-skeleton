package it.picus.identity.infrastructure;

import it.picus.identity.api.ActorRole;
import it.picus.identity.infrastructure.persistence.OptAccountService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public final class OptSessionValidationFilter
        extends OncePerRequestFilter {

    private final OptAccountService accounts;

    public OptSessionValidationFilter(
            OptAccountService accounts
    ) {

        this.accounts = accounts;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        Authentication authentication =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        if (authentication != null
                && authentication.isAuthenticated()
                && authentication.getPrincipal()
                        instanceof PicusUserPrincipal principal
                && principal.role() == ActorRole.OPT) {

            boolean validAccount = principal.isEnabled()
                    && accounts
                            .findByOrganizationId(
                                    principal.organizationId()
                            )
                            .filter(account ->
                                    account.enabled()
                                            && account.username()
                                                    .equals(
                                                            principal.username()
                                                    )
                                            && account.passwordHash()
                                                    .equals(
                                                            principal.getPassword()
                                                    )
                            )
                            .isPresent();

            if (!validAccount) {

                new SecurityContextLogoutHandler()
                        .logout(
                                request,
                                response,
                                authentication
                        );

                response.sendRedirect(
                        request.getContextPath()
                                + "/login?error"
                );

                return;
            }
        }

        filterChain.doFilter(request, response);
    }
}