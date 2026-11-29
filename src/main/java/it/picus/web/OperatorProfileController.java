package it.picus.web;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.operators.api.OperatorDirectory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class OperatorProfileController {
    private final CurrentActorProvider actors;
    private final OperatorDirectory operators;

    public OperatorProfileController(CurrentActorProvider actors, OperatorDirectory operators) {
        this.actors = actors;
        this.operators = operators;
    }

    @GetMapping("/operator/profile")
    public String profile(Model model) {
        var actor = actors.currentActor();
        if (actor.role() != ActorRole.OPERATORE) throw new AccessDeniedException("Area non autorizzata");
        var profile = actor.operatorId().flatMap(operators::findById)
                .filter(o -> o.active() && o.personalAccountEligible())
                .orElseThrow(() -> new AccessDeniedException("Profilo operatore non disponibile"));
        model.addAttribute("profile", profile);
        model.addAttribute("accountName", profile.firstName() + " " + profile.lastName());
        model.addAttribute("profileType", switch (profile.type()) {
            case INTERNO_BANCO -> "Interno Banco";
            case ESTERNO_BANCO -> "Esterno Banco";
            case ESTERNO_OPT -> "Esterno OPT";
        });
        return "operator/profile";
    }
}
