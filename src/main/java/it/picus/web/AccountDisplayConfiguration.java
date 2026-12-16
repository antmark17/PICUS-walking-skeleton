package it.picus.web;

import it.picus.identity.api.CurrentActorProvider;
import it.picus.identity.api.ActorRole;
import it.picus.requests.api.ProposalUseCases;
import it.picus.requests.api.AppointmentUseCases;
import it.picus.requests.api.AppointmentStatus;
import it.picus.requests.api.AppointmentIntegrationException;
import it.picus.requests.api.ProposalIntegrationException;
import org.springframework.beans.factory.annotation.Autowired;
import it.picus.operators.api.OperatorDirectory;
import it.picus.organizations.api.OrganizationLookup;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Presentation only: one display name for all protected MVC pages, never a browser-supplied identity. */
@Configuration
public class AccountDisplayConfiguration implements WebMvcConfigurer {
    private final ObjectProvider<CurrentActorProvider> actors;
    private final ObjectProvider<OrganizationLookup> organizations;
    private final ObjectProvider<OperatorDirectory> operators;
    @Autowired(required = false) private ProposalUseCases proposals;
    @Autowired(required = false) private AppointmentUseCases appointments;
    @Autowired(required = false) private it.picus.operators.api.DutyRosterUseCases roster;

    public AccountDisplayConfiguration(ObjectProvider<CurrentActorProvider> actors,
            ObjectProvider<OrganizationLookup> organizations, ObjectProvider<OperatorDirectory> operators) {
        this.actors = actors; this.organizations = organizations; this.operators = operators;
    }

    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override public void postHandle(HttpServletRequest request, HttpServletResponse response,
                    Object handler, ModelAndView view) {
                if (view == null || !view.hasView() || request.getUserPrincipal() == null) return;
                String name = view.getViewName();
                // Do not add attributes to redirects, downloads or other non-template responses.
                if (name == null || name.startsWith("redirect:") || name.startsWith("forward:")) return;
                String display = resolve(actors.getIfAvailable(), organizations.getIfAvailable(),
                        operators.getIfAvailable(), request.getUserPrincipal().getName());
                view.addObject("sidebarAccountName", display);
                // La voce Reperibilita compare solo agli operatori interni.
                if (roster != null && request.isUserInRole("OPERATORE")) {
                    view.addObject("operatorHasDutyRoster", roster.currentOperatorHasRoster());
                }
                String path = request.getRequestURI().substring(request.getContextPath().length());
                boolean optPath = path.startsWith("/opt/");
                boolean operatorPath = path.startsWith("/operator/");
                if ((optPath || operatorPath) && proposals != null) {
                    var provider = actors.getIfAvailable();
                    if (provider != null) {
                        try {
                            var actor = provider.currentActor();
                            if (actor != null && ((optPath && actor.role() == ActorRole.OPT)
                                    || (operatorPath && actor.role() == ActorRole.OPERATORE))) {
                                Object existing = view.getModel().get("pendingProposalCount");
                                long pending = existing instanceof Number n ? n.longValue() : proposals.countPendingIncoming();
                                view.addObject(optPath ? "optPendingProposals" : "operatorPendingProposals", pending);
                            }
                        } catch (AccessDeniedException | ProposalIntegrationException ex) {
                            // Notification unavailable: do not interrupt the main view.
                        }
                    }
                }
                if ((optPath || operatorPath) && appointments != null) {
                    var provider = actors.getIfAvailable();
                    if (provider != null) {
                        try {
                            var actor = provider.currentActor();
                            if (actor != null && ((optPath && actor.role() == ActorRole.OPT)
                                    || (operatorPath && actor.role() == ActorRole.OPERATORE))) {
                                Object existing = view.getModel().get("pendingAppointmentConfirmations");
                                long pending = existing instanceof Number n ? n.longValue() : appointments.listAssigned().stream()
                                        .filter(a -> a.status() == AppointmentStatus.PENDING_CONFIRMATION).count();
                                view.addObject("pendingAppointmentConfirmations", pending);
                            }
                        } catch (AccessDeniedException | AppointmentIntegrationException ex) {
                            // Notification unavailable: preserve the main view.
                        }
                    }
                }
            }
        }).addPathPatterns("/banco/**", "/opt/**", "/operator/**");
    }

    static String resolve(CurrentActorProvider actors, OrganizationLookup organizations,
                          OperatorDirectory operators, String fallback) {
        if (actors == null) return fallback;
        try {
            var actor = actors.currentActor();
            if (actor == null) return fallback; // isolated MVC tests without a real actor
            return switch (actor.role()) {
                case BANCO -> "Banco Alimentare";
                case OPT -> organizations == null ? actor.username() : actor.organizationId()
                        .flatMap(organizations::lookup).map(o -> o.name()).orElse(actor.username());
                case OPERATORE -> operators == null ? actor.username() : actor.operatorId()
                        .flatMap(operators::findById).filter(o -> o.active() && o.personalAccountEligible())
                        .map(o -> o.firstName() + " " + o.lastName()).orElse(actor.username());
            };
        } catch (AccessDeniedException ex) {
            // Authentication/authorization is still handled by Spring Security and the controllers.
            return fallback;
        }
    }
}
