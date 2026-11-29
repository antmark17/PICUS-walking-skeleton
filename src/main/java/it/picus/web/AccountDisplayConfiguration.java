package it.picus.web;

import it.picus.identity.api.CurrentActorProvider;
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
