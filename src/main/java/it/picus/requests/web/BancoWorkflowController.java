package it.picus.requests.web;

import it.picus.requests.api.*;
import it.picus.requests.domain.RequestStatus;
import it.picus.matching.api.*;
import it.picus.providers.api.DeliveryMode;
import it.picus.territory.api.TerritoryUseCases;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.operators.api.OperatorDirectory;
import java.time.*;
import java.security.Principal;
import java.util.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** G3: form MVC e delega alle API pubbliche G2. Nessuna decisione di dominio nel controller. */
@Controller
@RequestMapping("/banco")
public class BancoWorkflowController {
    private final RequestReadUseCases reads;
    private final RequestUseCases requests;
    private final RequestLifecycleUseCases lifecycle;
    private final MatchingUseCases matching;
    private final ProposalUseCases proposals;
    private final AppointmentUseCases appointments;
    private final TerritoryUseCases territories;
    private final OrganizationLookup organizations;
    private final OperatorDirectory operators;

    public BancoWorkflowController(RequestReadUseCases reads, RequestLifecycleUseCases lifecycle,
            MatchingUseCases matching, ProposalUseCases proposals, AppointmentUseCases appointments,
            TerritoryUseCases territories, OrganizationLookup organizations, OperatorDirectory operators, RequestUseCases requests) {
        this.reads=reads; this.requests=requests; this.lifecycle=lifecycle; this.matching=matching; this.proposals=proposals;
        this.appointments=appointments; this.territories=territories; this.organizations=organizations; this.operators=operators;
    }

    @GetMapping("/requests/{id}/workflow")
    public String workflow(@PathVariable UUID id, Model model, Principal principal) {
        var detail=reads.getForBanco(id);
        var state=lifecycle.getForBanco(id);
        var expectation=state.expectation();
        boolean processing=detail.request().status()==RequestStatus.IN_ELABORAZIONE;
        model.addAttribute("detail", detail);
        model.addAttribute("expectation", expectation);
        model.addAttribute("activeProposal", expectation.proposal().isPresent());
        model.addAttribute("activeAppointment", expectation.appointment().isPresent());
        model.addAttribute("accepted", detail.proposals().stream().map(ProposalDecisionView::proposal)
                .filter(p -> p.status()==ProposalStatus.ACCEPTED && expectation.proposal().map(v -> v.id().equals(p.id())).orElse(false)).findFirst().orElse(null));
        model.addAttribute("processing", processing);
        model.addAttribute("terminal", detail.request().status().terminal());
        model.addAttribute("openChanges", state.openChanges());
        var municipalities = territories.listMunicipalities();
        model.addAttribute("municipalities", municipalities);
        Map<String,String> municipalityNames = new HashMap<>();
        municipalities.forEach(m -> municipalityNames.put(m.code(), m.name()));
        model.addAttribute("municipalityNames", municipalityNames);
        // Header shared by every entry point to the workflow; values come from the server.
        var request = detail.request();
        var organizationId = request.organizationId();
        String organization = organizations.lookup(organizationId).map(o -> o.name())
                .orElse("OPT · " + organizationId.toString().substring(0, 8) + "…" + organizationId.toString().substring(32));
        String municipality = organizations.existsById(organizationId)
                ? territories.getForBanco(organizationId).map(t -> municipalityNames.getOrDefault(t.municipalityCode(), t.municipalityCode())).orElse("—")
                : "—";
        String requestId = request.id().toString();
        String date = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy, HH:mm", Locale.ITALIAN)
                .withZone(ZoneId.of("Europe/Rome")).format(request.createdAt());
        model.addAttribute("workflowTitle", "Richiesta " + requestId.substring(0, 8) + "…" + requestId.substring(32));
        model.addAttribute("workflowSubtitle", organization + " · " + request.misuraRichiesta() + " · " + municipality + " · " + date);
        model.addAttribute("modes", DeliveryMode.values());
        model.addAttribute("remoteModes", List.of(DeliveryMode.REMOTE));
        model.addAttribute("changeTypes", AppointmentChangeType.values());
        model.addAttribute("changeReasons", AppointmentChangeReason.values());
        model.addAttribute("accountName", principal==null?"Banco":principal.getName());
        Map<ProviderKey,String> names=new HashMap<>();
        detail.proposals().forEach(p -> names.put(p.proposal().provider(), name(p.proposal().provider())));
        detail.appointments().forEach(a -> names.put(a.provider(), name(a.provider())));
        if(processing && expectation.proposal().isEmpty() && expectation.appointment().isEmpty()) {
            try {
                var result=matching.findCandidates(id);
                var candidates=new ArrayList<>(result.candidates()); candidates.addAll(result.remoteFallback());
                candidates.forEach(c -> names.put(c.provider(), name(c.provider())));
                model.addAttribute("matching",result);
                model.addAttribute("candidates",candidates);
                model.addAttribute("candidateGroups", List.of(
                    new CandidateGroup("Candidati territoriali", result.candidates()),
                    new CandidateGroup("Alternativa da remoto", result.remoteFallback())));
                model.addAttribute("canReject",result.complete() && candidates.isEmpty() && state.openChanges().isEmpty());
            } catch (MatchingPreconditionException ex) { model.addAttribute("matchingUnavailable",true); }
        }
        model.addAttribute("providerNames",names);
        return "banco/workflow";
    }
    public record CandidateGroup(String label, List<ProviderCandidateDto> rows) {}
    private String name(ProviderKey key) {
        return switch(key.kind()) {
            case OPT -> organizations.lookup(key.id()).map(o->o.name()).orElse(key.id().toString());
            case PROGRAM_OPERATOR -> operators.findById(key.id()).map(o->o.firstName()+" "+o.lastName()).orElse(key.id().toString());
            case PICUS_REMOTE -> "Centro PICUS (remoto) · " + operators.findById(key.id()).map(o->o.firstName()+" "+o.lastName()).orElse(key.id().toString());
        };
    }
    @GetMapping("/appointments")
    public String appointments(Model model, Principal principal) {
        model.addAttribute("appointments",appointments.listForBanco().stream()
                .sorted(Comparator.comparing((AppointmentView a)->a.details().date()).thenComparing(a->a.details().startTime())).toList());
        // A request is awaiting scheduling only with an active accepted assignment and no active appointment.
        List<RequestView> ready = new ArrayList<>();
        for (var request : requests.listForBanco()) {
            if (request.status() != RequestStatus.IN_ELABORAZIONE) continue;
            var expectation = lifecycle.getForBanco(request.id()).expectation();
            if (expectation.status() != RequestStatus.IN_ELABORAZIONE || expectation.appointment().isPresent() || expectation.proposal().isEmpty()) continue;
            var proposal = proposals.getProposal(expectation.proposal().get().id());
            if (proposal.status() == ProposalStatus.ACCEPTED && proposal.requestId().equals(request.id())) ready.add(request);
        }
        model.addAttribute("readyToSchedule", ready);
        model.addAttribute("accountName",principal==null?"Banco":principal.getName());
        return "banco/appointments";
    }
    @PostMapping("/requests/{id}/workflow/propose")
    public String propose(@PathVariable UUID id,@RequestParam UUID offerId,@RequestParam long offerVersion,
            @RequestParam long cycle,@RequestParam ProposalSelectionReason selectionReason,
            @RequestParam(defaultValue="false") boolean acknowledged,RedirectAttributes flash) {
        return action(id,flash,()->proposals.propose(id,new ProposeCommand(offerId,offerVersion,cycle,selectionReason,acknowledged)));
    }
    @PostMapping("/requests/{id}/workflow/restart")
    public String restart(@PathVariable UUID id,@RequestParam long cycle,@RequestParam ProposalReason reason,RedirectAttributes flash) {
        return action(id,flash,()->proposals.restartSearch(id,cycle,reason));
    }
    @PostMapping("/requests/{id}/workflow/withdraw")
    public String withdraw(@PathVariable UUID id,@RequestParam UUID proposalId,@RequestParam long version,@RequestParam ProposalReason reason,RedirectAttributes flash) {
        return action(id,flash,()->{checkProposal(id,proposalId); proposals.withdraw(proposalId,version,reason);});
    }
    @PostMapping("/requests/{id}/workflow/appointment")
    public String schedule(@PathVariable UUID id,@RequestParam UUID assignmentId,
            @ModelAttribute AppointmentForm form, RedirectAttributes flash) {
        return action(id,flash,()->warnings(appointments.create(id,new CreateAppointmentCommand(assignmentId,form.details())),flash));
    }
    @PostMapping("/requests/{id}/workflow/edit-appointment")
    public String edit(@PathVariable UUID id,@RequestParam UUID appointmentId,@RequestParam long version,
            @ModelAttribute AppointmentForm form,RedirectAttributes flash) {
        return action(id,flash,()->{checkAppointment(id,appointmentId); warnings(appointments.updateDetails(appointmentId,version,form.details()),flash);});
    }
    @PostMapping("/requests/{id}/workflow/publish")
    public String publish(@PathVariable UUID id,@RequestParam UUID appointmentId,@RequestParam long version,RedirectAttributes flash) {
        return action(id,flash,()->{checkAppointment(id,appointmentId);warnings(appointments.publish(appointmentId,version),flash);});
    }
    @PostMapping("/requests/{id}/workflow/signal")
    public String signal(@PathVariable UUID id,@RequestParam UUID appointmentId,@RequestParam long version,
            @RequestParam AppointmentChangeType type,@RequestParam AppointmentChangeReason reason,RedirectAttributes flash) {
        return action(id,flash,()->{checkAppointment(id,appointmentId);appointments.signalChange(appointmentId,version,type,reason);});
    }
    @PostMapping("/requests/{id}/workflow/revise-change")
    public String revise(@PathVariable UUID id,@RequestParam UUID changeId,@RequestParam long changeVersion,
            @RequestParam UUID appointmentId,@RequestParam long appointmentVersion,@ModelAttribute AppointmentForm form,RedirectAttributes flash) {
        return action(id,flash,()->{checkChange(id,changeId,appointmentId);warnings(appointments.reviseForChange(changeId,changeVersion,appointmentVersion,form.details()),flash);});
    }
    @PostMapping("/requests/{id}/workflow/dismiss")
    public String dismiss(@PathVariable UUID id,@RequestParam UUID changeId,@RequestParam UUID appointmentId,@RequestParam long version,
            @RequestParam ChangeDecisionReason reason,RedirectAttributes flash) {
        return action(id,flash,()->{checkChange(id,changeId,appointmentId);appointments.dismissChange(changeId,version,reason);});
    }
    @PostMapping("/requests/{id}/workflow/complete")
    public String complete(@PathVariable UUID id,@RequestParam UUID appointmentId,@RequestParam long version,
            @RequestParam(defaultValue="false") boolean verified,RedirectAttributes flash) {
        return action(id,flash,()->{checkAppointment(id,appointmentId);lifecycle.confirmPerformed(appointmentId,version,verified);});
    }
    @PostMapping("/requests/{id}/workflow/cancel-appointment")
    public String cancelAppointment(@PathVariable UUID id,@RequestParam UUID appointmentId,@RequestParam long version,
            @RequestParam LifecycleReason reason,@RequestParam(defaultValue="false") boolean confirmed,RedirectAttributes flash) {
        return action(id,flash,()->{requireConfirmation(confirmed);checkAppointment(id,appointmentId);lifecycle.cancelAppointment(appointmentId,version,reason);});
    }
    @PostMapping("/requests/{id}/workflow/decision")
    public String decision(@PathVariable UUID id,@RequestParam String operation,@RequestParam RequestStatus status,
            @RequestParam(required=false) UUID proposalId,@RequestParam(required=false) Long proposalVersion,
            @RequestParam(required=false) UUID appointmentId,@RequestParam(required=false) Long appointmentVersion,
            @RequestParam LifecycleReason reason,@RequestParam(defaultValue="false") boolean confirmed,RedirectAttributes flash) {
        return action(id,flash,()->{
            requireConfirmation(confirmed);
            var expected=new LifecycleExpectation(id,status,version(proposalId,proposalVersion),version(appointmentId,appointmentVersion));
            switch(operation) {
                case "replace" -> lifecycle.replaceProvider(id,expected,reason);
                case "cancel" -> lifecycle.cancelRequest(id,expected,reason);
                case "reject" -> lifecycle.rejectRequest(id,expected,reason,confirmed);
                default -> throw new IllegalArgumentException("Azione non valida");
            }
        });
    }
    private static Optional<LifecycleEntityVersion> version(UUID id,Long version) {
        if(id==null && version==null) return Optional.empty();
        if(id==null || version==null) throw new IllegalArgumentException("Versione incompleta");
        return Optional.of(new LifecycleEntityVersion(id,version));
    }
    private void checkProposal(UUID id,UUID proposalId) {
        if(!proposals.getProposal(proposalId).requestId().equals(id)) throw new ProposalNotFoundException();
    }
    private void checkAppointment(UUID id,UUID appointmentId) {
        if(!appointments.getForBanco(appointmentId).appointment().requestId().equals(id)) throw new AppointmentNotFoundException();
    }
    private void checkChange(UUID id,UUID changeId,UUID appointmentId) {
        checkAppointment(id,appointmentId);
        if(appointments.listChangesForBanco(appointmentId).stream().noneMatch(c->c.id().equals(changeId))) throw new AppointmentNotFoundException();
    }
    private static void requireConfirmation(boolean confirmed) { if(!confirmed) throw new IllegalArgumentException("Conferma esplicita obbligatoria"); }
    private static void warnings(AppointmentResult result,RedirectAttributes flash) {
        if(!result.warnings().isEmpty()) flash.addFlashAttribute("appointmentWarnings",result.warnings().stream().map(w->w.code().name()).toList());
    }
    private String action(UUID id,RedirectAttributes flash,Runnable work) {
        try { work.run(); flash.addFlashAttribute("workflowSuccess","Operazione completata."); }
        catch(ProposalIntegrationException|AppointmentIntegrationException|LifecycleIntegrationException ex) {
            flash.addFlashAttribute("workflowError","Servizio non ancora integrato: operazione non eseguita.");
        } catch(IllegalArgumentException|DateTimeException ex) {
            flash.addFlashAttribute("workflowError", "Dati non validi: controlla i campi e riprova.");
        } catch(IllegalStateException ex) {
            flash.addFlashAttribute("workflowError", "Operazione non consentita nello stato attuale. Controlla i dati aggiornati.");
        }
        return "redirect:/banco/requests/"+id+"/workflow";
    }
    @ExceptionHandler({AppointmentNotFoundException.class, ProposalNotFoundException.class})
    @ResponseStatus(org.springframework.http.HttpStatus.NOT_FOUND)
    public void missing() {}
    public record AppointmentForm(String date,String startTime,String endTime,DeliveryMode mode,String municipalityCode,
            String venue,String contactName,String contactPhone,String videoUrl) {
        AppointmentDetails details() {
            if(date==null || startTime==null) throw new IllegalArgumentException("Data e ora obbligatorie");
            return new AppointmentDetails(LocalDate.parse(date),LocalTime.parse(startTime),
                    endTime==null || endTime.isBlank()?null:LocalTime.parse(endTime),mode,municipalityCode,venue,contactName,contactPhone,videoUrl);
        }
    }
}
