
package it.picus.identity.infrastructure;

import it.picus.identity.api.ActorRole;
import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.operators.api.OperatorDirectory;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public final class OperatorSessionValidationFilter
        extends OncePerRequestFilter {

    private final OperatorDirectory operatorDirectory;
    private final OperatorAccountService accounts;

    public OperatorSessionValidationFilter(
            OperatorDirectory operatorDirectory,
            OperatorAccountService accounts
    ) {
        this.operatorDirectory = operatorDirectory;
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
                && principal.role() == ActorRole.OPERATORE) {

            boolean validOperator = principal.isEnabled()
                    && operatorDirectory
                            .findById(principal.operatorId())
                            .filter(operator ->
                                    operator.active()
                                            && operator.personalAccountEligible()
                            )
                            .isPresent();

            boolean validAccount = accounts
                    .findByOperatorId(principal.operatorId())
                    .filter(account -> account.enabled()
                            && account.username().equals(principal.username())
                            && account.passwordHash().equals(principal.getPassword()))
                    .isPresent();

            if (!validOperator || !validAccount) {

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
