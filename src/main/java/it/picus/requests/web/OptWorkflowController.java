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
        addProposalProgress(model,incoming,appointments);
        return "opt/proposals";
    }
    @GetMapping("/appointments")
    public String appointments(Model model, Principal principal, @RequestParam(name="appointmentId", required=false) UUID appointmentId) {
        var assigned=focusAssigned(appointments.listAssigned(),appointmentId,model);
        var published=appointmentId == null ? appointments.listPublishedMine() : List.<PublishedAppointmentView>of();
        var changes=new HashMap<UUID,List<AppointmentChangeView>>();
        assigned.forEach(a -> changes.put(a.id(),appointments.listMyChanges(a.id())));
        published.forEach(a -> changes.computeIfAbsent(a.id(),appointments::listMyChanges));
        model.addAttribute("assigned",assigned); model.addAttribute("published",published); model.addAttribute("changes",changes);
        account(model,principal); return "opt/appointments";
    }
    /** Presentation projection, based only on appointments visible to the current recipient. */
    public record ProposalProgress(String label, String badge, UUID appointmentId, String schedule, String note) {}

    static Map<UUID, ProposalProgress> proposalProgress(List<ProposalView> incoming, List<AppointmentView> assigned) {
        var result = new HashMap<UUID, ProposalProgress>();
        for (var p : incoming) {
            if (p.status() != ProposalStatus.ACCEPTED) continue;
            if (assigned == null) {
                result.put(p.id(), new ProposalProgress("Stato non disponibile", "CLOSED", null, "", "Aggiorna la pagina per verificare la programmazione."));
                continue;
            }
            // Prefer a live appointment over its cancelled/superseded predecessors.
            var current = assigned.stream()
                    .filter(a -> p.id().equals(a.acceptedProposalId()) && p.requestId().equals(a.requestId())
                            && p.recipient().equals(a.recipient()) && p.provider().equals(a.provider()))
                    .max(Comparator.comparingInt((AppointmentView a) -> switch (a.status()) {
                        case PENDING_CONFIRMATION, CONFIRMED, PUBLISHED -> 2;
                        case PERFORMED -> 1;
                        case CANCELLED, SUPERSEDED -> 0;
                    }).thenComparing(AppointmentView::createdAt).thenComparing(AppointmentView::id));
            if (current.isEmpty()) {
                result.put(p.id(), new ProposalProgress("In attesa di programmazione", "PENDING_CONFIRMATION", null, "", "Il Banco deve ancora programmare l’appuntamento."));
                continue;
            }
            var a = current.get();
            var d = a.details();
            var time = java.time.format.DateTimeFormatter.ofPattern("HH:mm");
            String schedule = d.date().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                    + " · " + d.startTime().format(time) + (d.endTime() == null ? "" : "–" + d.endTime().format(time));
            var progress = switch (a.status()) {
                case PENDING_CONFIRMATION -> new ProposalProgress("Da confermare", "PENDING_CONFIRMATION", a.id(), schedule, "Verifica i dettagli e conferma l’appuntamento.");
                case CONFIRMED -> new ProposalProgress("In attesa di pubblicazione", "PENDING_CONFIRMATION", a.id(), schedule, "Il Banco deve pubblicare i dettagli alla OPT richiedente.");
                case PUBLISHED -> new ProposalProgress("Pubblicato", "PUBLISHED", a.id(), schedule, "");
                case PERFORMED -> new ProposalProgress("Prestazione verificata", "PERFORMED", a.id(), schedule, "");
                case CANCELLED -> new ProposalProgress("Appuntamento annullato", "CANCELLED", a.id(), schedule, "");
                case SUPERSEDED -> new ProposalProgress("Appuntamento riprogrammato", "SUPERSEDED", a.id(), schedule, "");
            };
            result.put(p.id(), progress);
        }
        return result;
    }

    static long pendingConfirmations(List<AppointmentView> assigned) {
        return assigned.stream().filter(a -> a.status() == AppointmentStatus.PENDING_CONFIRMATION).count();
    }

    static void addProposalProgress(Model model, List<ProposalView> incoming, AppointmentUseCases appointments) {
        List<AppointmentView> assigned;
        try { assigned = appointments.listAssigned(); }
        catch (org.springframework.security.access.AccessDeniedException | AppointmentIntegrationException ex) { assigned = null; }
        model.addAttribute("proposalProgress", proposalProgress(incoming, assigned));
        if (assigned != null) model.addAttribute("pendingAppointmentConfirmations", pendingConfirmations(assigned));
    }

    static List<AppointmentView> focusAssigned(List<AppointmentView> assigned, UUID appointmentId, Model model) {
        model.addAttribute("pendingAppointmentConfirmations", pendingConfirmations(assigned));
        if (appointmentId == null) return assigned;
        var selected = assigned.stream().filter(a -> appointmentId.equals(a.id())).findFirst()
                .orElseThrow(AppointmentNotFoundException::new);
        model.addAttribute("appointmentFocus", true);
        return List.of(selected);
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
