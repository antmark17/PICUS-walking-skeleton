package it.picus.requests.web;

import it.picus.requests.api.*;
import it.picus.identity.api.*;
import org.springframework.security.access.AccessDeniedException;
import java.security.Principal;
import java.util.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/operator")
public class OperatorWorkflowController {
    private final ProposalUseCases proposals;
    private final AppointmentUseCases appointments;
    private final RequestReadUseCases reads;
    private final CurrentActorProvider actors;
    public OperatorWorkflowController(ProposalUseCases proposals, AppointmentUseCases appointments, RequestReadUseCases reads, CurrentActorProvider actors) {
        this.proposals=proposals; this.appointments=appointments; this.reads=reads; this.actors=actors;
    }
    @GetMapping("/proposals")
    public String proposals(Model model, Principal principal) {
        requireOperator();
        List<ProposalView> incoming;
        try {incoming=proposals.listIncoming();}
        catch(AccessDeniedException | ProposalIntegrationException ex){model.addAttribute("unavailable",true);model.addAttribute("proposals",List.of());account(model,principal);return "operator/proposals";}
        var names=new HashMap<UUID,String>();
        incoming.stream().map(ProposalView::requestId).distinct().forEach(id -> names.put(id,reads.getAssigned(id).measureName()));
        model.addAttribute("proposals",incoming); model.addAttribute("measureNames",names);
        model.addAttribute("pendingProposalCount", incoming.stream().filter(p -> p.status() == ProposalStatus.PENDING).count()); account(model,principal);
        OptWorkflowController.addProposalProgress(model,incoming,appointments);
        return "operator/proposals";
    }
    @GetMapping("/appointments")
    public String appointments(Model model, Principal principal, @RequestParam(name="appointmentId", required=false) UUID appointmentId) {
        requireOperator();
        List<AppointmentView> assigned;
        try {assigned=appointments.listAssigned();}
        catch(AccessDeniedException | AppointmentIntegrationException ex){model.addAttribute("unavailable",true);model.addAttribute("assigned",List.of());account(model,principal);return "operator/appointments";}
        assigned=OptWorkflowController.focusAssigned(assigned,appointmentId,model);
        var changes=new HashMap<UUID,List<AppointmentChangeView>>();
        assigned.forEach(a -> changes.put(a.id(),appointments.listMyChanges(a.id())));
        model.addAttribute("assigned",assigned); model.addAttribute("changes",changes);
        account(model,principal); return "operator/appointments";
    }
    @PostMapping("/proposals/{id}/accept")
    public String accept(@PathVariable UUID id,@RequestParam long version,RedirectAttributes flash) {
        return action("proposals",flash,()->proposals.accept(id,version));
    }
    @PostMapping("/proposals/{id}/decline")
    public String decline(@PathVariable UUID id,@RequestParam long version,@RequestParam ProposalReason reason,RedirectAttributes flash) {
        return action("proposals",flash,()->proposals.decline(id,version,reason));
    }
    @PostMapping("/appointments/{id}/confirm")
    public String confirm(@PathVariable UUID id,@RequestParam long version,RedirectAttributes flash) {
        return action("appointments",flash,()->appointments.confirm(id,version));
    }
    @PostMapping("/appointments/{id}/change-requests")
    public String signal(@PathVariable UUID id,@RequestParam long version,@RequestParam AppointmentChangeType type,@RequestParam AppointmentChangeReason reason,RedirectAttributes flash) {
        return action("appointments",flash,()->appointments.signalChange(id,version,type,reason));
    }
    private void requireOperator(){if(actors.currentActor().role()!=ActorRole.OPERATORE)throw new AccessDeniedException("Area riservata agli operatori");}
    private String action(String page,RedirectAttributes flash,Runnable work) {
        requireOperator();
        try {work.run();flash.addFlashAttribute("workflowSuccess","Operazione registrata.");}
        catch(ProposalIntegrationException|AppointmentIntegrationException ex){flash.addFlashAttribute("workflowError","Servizio non disponibile: collegamento tra moduli da verificare.");}
        catch(IllegalArgumentException ex){flash.addFlashAttribute("workflowError","Dati non validi: controlla i campi.");}
        catch(IllegalStateException ex){flash.addFlashAttribute("workflowError","Operazione non consentita o dati cambiati. Verifica lo stato aggiornato.");}
        return "redirect:/operator/"+page;
    }
    @ExceptionHandler({ProposalNotFoundException.class,AppointmentNotFoundException.class})
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public void missing() {}
    private static void account(Model model,Principal principal){model.addAttribute("accountName",principal==null?"Operatore":principal.getName());}
}
