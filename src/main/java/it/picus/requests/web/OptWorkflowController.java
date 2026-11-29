package it.picus.requests.web;

import it.picus.requests.api.*;
import java.security.Principal;
import java.util.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/opt")
public class OptWorkflowController {
    private final ProposalUseCases proposals;
    private final AppointmentUseCases appointments;
    private final RequestReadUseCases reads;
    public OptWorkflowController(ProposalUseCases proposals, AppointmentUseCases appointments, RequestReadUseCases reads) {
        this.proposals=proposals; this.appointments=appointments; this.reads=reads;
    }
    @GetMapping("/proposals")
    public String proposals(Model model, Principal principal) {
        var incoming=proposals.listIncoming();
        var names=new HashMap<UUID,String>();
        incoming.stream().map(ProposalView::requestId).distinct().forEach(id -> names.put(id,reads.getAssigned(id).measureName()));
        model.addAttribute("pendingProposalCount", incoming.stream().filter(p -> p.status().name().equals("PENDING")).count());
        model.addAttribute("proposals",incoming); model.addAttribute("measureNames",names); account(model,principal);
        return "opt/proposals";
    }
    @GetMapping("/appointments")
    public String appointments(Model model, Principal principal) {
        var assigned=appointments.listAssigned(); var published=appointments.listPublishedMine();
        var changes=new HashMap<UUID,List<AppointmentChangeView>>();
        assigned.forEach(a -> changes.put(a.id(),appointments.listMyChanges(a.id())));
        published.forEach(a -> changes.computeIfAbsent(a.id(),appointments::listMyChanges));
        model.addAttribute("assigned",assigned); model.addAttribute("published",published); model.addAttribute("changes",changes);
        account(model,principal); return "opt/appointments";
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
    private static String action(String page,RedirectAttributes flash,Runnable work) {
        try {work.run();flash.addFlashAttribute("workflowSuccess","Operazione registrata.");}
        catch(ProposalIntegrationException|AppointmentIntegrationException ex){flash.addFlashAttribute("workflowError","Servizio non disponibile: collegamento tra moduli da verificare.");}
        catch(IllegalArgumentException ex){flash.addFlashAttribute("workflowError","Dati non validi: controlla i campi.");}
        catch(IllegalStateException ex){flash.addFlashAttribute("workflowError","Operazione non consentita o dati cambiati. Verifica lo stato aggiornato.");}
        return "redirect:/opt/"+page;
    }
    @ExceptionHandler({ProposalNotFoundException.class,AppointmentNotFoundException.class})
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public void missing() {}
    private static void account(Model model,Principal principal){model.addAttribute("accountName",principal==null?"OPT":principal.getName());}
}
