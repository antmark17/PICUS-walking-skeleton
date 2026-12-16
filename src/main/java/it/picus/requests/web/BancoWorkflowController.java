package it.picus.requests.web;

import it.picus.operators.api.OperatorType;
import it.picus.matching.domain.ProviderRankingPolicy;
import it.picus.integration.OrganizationGeography;
import it.picus.territory.api.TerritoryLookup;
import it.picus.requests.api.*;
import it.picus.requests.domain.RequestStatus;
import it.picus.matching.api.*;
import it.picus.providers.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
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
    @Autowired private ProviderOfferUseCases optOffers;
    @Autowired private ProfessionalOfferUseCases professionalOffers;
    @Autowired private it.picus.identity.api.ProviderAccountLookup providerAccounts;
    @Autowired private it.picus.operators.application.OperatorManagementService operatorRegistry;

    private final OrganizationGeography geography;
    private final TerritoryLookup places;
    private final java.time.Clock clock;
    public BancoWorkflowController(OrganizationGeography geography, TerritoryLookup places,
            RequestReadUseCases reads, RequestLifecycleUseCases lifecycle,
            MatchingUseCases matching, ProposalUseCases proposals, AppointmentUseCases appointments,
            TerritoryUseCases territories, OrganizationLookup organizations, OperatorDirectory operators, RequestUseCases requests,
            @org.springframework.beans.factory.annotation.Qualifier("appointmentClock") java.time.Clock clock) {
        this.clock = clock;
        this.geography = geography; this.places = places;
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
        var phase = BancoRequestController.nextAction(detail);
        var officialStatus = detail.request().status();
        model.addAttribute("nextActionActor", phase.actor());
        model.addAttribute("nextActionLabel", phase.labelFor(officialStatus.name(), BancoRequestController.statusLabel(officialStatus)));
        model.addAttribute("expectation", expectation);
        model.addAttribute("activeProposal", expectation.proposal().isPresent());
        model.addAttribute("activeAppointment", expectation.appointment().isPresent());
        model.addAttribute("accepted", detail.proposals().stream().map(ProposalDecisionView::proposal)
                .filter(p -> p.status()==ProposalStatus.ACCEPTED && expectation.proposal().map(v -> v.id().equals(p.id())).orElse(false)).findFirst().orElse(null));
        model.addAttribute("processing", processing);
        model.addAttribute("terminal", detail.request().status().terminal());
        model.addAttribute("openChanges", state.openChanges());
        // La prestazione si conferma solo dopo la fine dell'appuntamento: stessa regola del dominio.
        var localNow = LocalDateTime.ofInstant(clock.instant(), ZoneId.of("Europe/Rome"));
        model.addAttribute("upcomingAppointments", detail.appointments().stream().filter(a -> !localNow.isAfter(LocalDateTime.of(a.details().date(),
                a.details().endTime() != null ? a.details().endTime() : a.details().startTime()))).map(a -> a.id()).toList());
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
        model.addAttribute("workflowSubtitle", organization + " · " + request.misuraRichiesta() + " · " + new it.picus.web.PicusUi().municipality(municipality) + " · " + date);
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
                model.addAttribute("excludedForAccount", result.excludedForAccount().stream().map(this::name).toList());
                model.addAttribute("matching",result);
                var profiles=geography.profiles();
                var seats=new HashMap<UUID,OrganizationGeography.Profile>();
                candidates.stream().filter(c -> c.provider().kind()==ProviderKind.OPT).forEach(c -> {
                    var profile=profiles.get(c.provider().id());
                    var town=c.municipalityCode().flatMap(places::findMunicipality).map(x -> x.name()).orElse("");
                    if (OrganizationGeography.seatMatches(profile,town,c.venue().orElse(null))) seats.put(c.offerId(),profile);
                });
                model.addAttribute("seats",seats);
                // US-OPS-02: il personale censito dell'OPT e un'informazione sul candidato, non un candidato in piu.
                var census=operatorRegistry.list().stream().filter(o -> o.active() && o.type()==OperatorType.ESTERNO_OPT
                        && o.measureIds().contains(result.measureId())).toList();
                var optStaff=new HashMap<UUID,String>();
                candidates.stream().filter(c -> c.provider().kind()==ProviderKind.OPT).forEach(c -> {
                    var staff=census.stream().filter(o -> o.organizationId().equals(c.provider().id()))
                            .map(o -> o.firstName()+" "+o.lastName()).sorted().collect(java.util.stream.Collectors.joining(", "));
                    if (!staff.isEmpty()) optStaff.put(c.offerId(), staff);
                });
                model.addAttribute("optStaff",optStaff);
                var requester=requests.getForBanco(id).organizationId();
                model.addAttribute("requesterSeat",profiles.getOrDefault(requester,OrganizationGeography.Profile.EMPTY));
                model.addAttribute("requesterCode",places.findOptMunicipalityCode(requester).map(places::canonicalCode).orElse(""));
                model.addAttribute("candidates",candidates);
                model.addAttribute("rankWhy",rankReasons(candidates,result.complete()));
                model.addAttribute("candidateGroups", List.of(
                    new CandidateGroup("Candidati territoriali", result.candidates()),
                    new CandidateGroup("Alternativa da remoto", result.remoteFallback())));
                model.addAttribute("canReject",result.complete() && candidates.isEmpty() && state.openChanges().isEmpty());
            } catch (MatchingPreconditionException ex) { model.addAttribute("matchingUnavailable",true); }
        }
        model.addAttribute("providerNames",names);
        // Proposte e incarichi ancora aperti verso chi nel frattempo ha perso l'account: decide il Banco.
        model.addAttribute("unreachableProposals", detail.proposals().stream().map(ProposalDecisionView::proposal)
                .filter(p -> (p.status()==ProposalStatus.PENDING || p.status()==ProposalStatus.ACCEPTED) && !reachable(p.recipient()))
                .map(ProposalView::id).toList());
        var accepted = (ProposalView) model.asMap().get("accepted");
        if (accepted != null) {
            var slots = new ArrayList<String>();
            var exceptions = new ArrayList<String>();
            var modesAvailable = new ArrayList<DeliveryMode>();
            declaredOffer(accepted).ifPresent(o -> availabilityRows(o.availability().weekly(),
                    o.availability().exceptions(), o.modes(), slots, exceptions, modesAvailable));
            model.addAttribute("declaredSlots", slots);
            model.addAttribute("declaredExceptions", exceptions);
            model.addAttribute("declaredModes", modesAvailable.stream().map(m -> m == DeliveryMode.IN_PERSON ? "In presenza" : "Da remoto").toList());
            providerSeat(accepted).ifPresent(seat -> model.addAttribute("providerSeat", seat));
        }
        return "banco/workflow";
    }
    private boolean reachable(ProposalRecipient recipient) {
        return recipient.type() == ProposalRecipient.Type.OPT_ORGANIZATION
                ? providerAccounts.organizationHasActiveAccount(recipient.id())
                : providerAccounts.operatorHasActiveAccount(recipient.id());
    }
    /** Sede dichiarata da chi eroga: la posizione c'e solo se e la sede gia posizionata della OPT. */
    public record ProviderSeat(String venue, String townCode, Double latitude, Double longitude, Boolean approximate) {}

    private Optional<ProviderSeat> providerSeat(ProposalView accepted) {
        Optional<String> venue;
        Optional<String> town;
        if (accepted.provider().kind() == ProviderKind.OPT) {
            var offer = optOffers.listForBanco().stream().filter(o -> o.id().equals(accepted.offerId())).findFirst();
            venue = offer.flatMap(o -> o.venue());
            town = offer.flatMap(o -> o.municipalityCode());
        } else {
            var offer = professionalOffers.listForBanco().stream().filter(o -> o.id().equals(accepted.offerId())).findFirst();
            venue = offer.flatMap(o -> o.venue());
            town = offer.flatMap(o -> o.municipalityCode());
        }
        if (venue.isEmpty() || venue.get().isBlank()) return Optional.empty();
        var code = town.map(places::canonicalCode);
        var profile = accepted.provider().kind() == ProviderKind.OPT
                ? geography.profiles().get(accepted.provider().id()) : null;
        boolean placed = profile != null && code.flatMap(places::findMunicipality)
                .map(m -> OrganizationGeography.seatMatches(profile, m.name(), venue.get())).orElse(false);
        return Optional.of(new ProviderSeat(it.picus.integration.PlaceSearchService.readable(venue.get()), code.orElse(null),
                placed ? profile.latitude() : null, placed ? profile.longitude() : null,
                placed ? !"precise".equals(profile.precision()) : null));
    }

    private record DeclaredOffer(DeclaredAvailability availability, Set<DeliveryMode> modes) {}

    private Optional<DeclaredOffer> declaredOffer(ProposalView accepted) {
        if (accepted.provider().kind() == ProviderKind.OPT) {
            return optOffers.listForBanco().stream()
                    .filter(o -> o.id().equals(accepted.offerId()) && o.organizationId().equals(accepted.provider().id()) && o.eligible())
                    .findFirst().map(o -> new DeclaredOffer(new DeclaredAvailability(o.availability(), o.unavailability()), o.modes()));
        }
        return professionalOffers.listForBanco().stream()
                .filter(o -> o.id().equals(accepted.offerId()) && o.operatorId().equals(accepted.provider().id())
                        && o.kind() == accepted.provider().kind() && o.eligible())
                .findFirst().map(o -> new DeclaredOffer(new DeclaredAvailability(o.availability(), o.unavailability()), o.modes()));
    }

    // Only read the current accepted assignment, never lock the calendar or execute a second command.
    private Optional<DeclaredOffer> currentDeclaredOffer(UUID requestId) {
        return lifecycle.getForBanco(requestId).expectation().proposal()
                .map(p -> proposals.getProposal(p.id()))
                .filter(p -> p.requestId().equals(requestId) && p.status() == ProposalStatus.ACCEPTED)
                .flatMap(this::declaredOffer);
    }

    private static void availabilityRows(List<WeeklyAvailability> weekly, List<UnavailabilityPeriod> unavailable,
            Set<DeliveryMode> modes, List<String> slots, List<String> exceptions, List<DeliveryMode> modeRows) {
        var time = DateTimeFormatter.ofPattern("HH:mm");
        var date = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
        weekly.forEach(w -> slots.add(w.day().getDisplayName(TextStyle.FULL, Locale.ITALIAN) + " · " + w.start().format(time) + "–" + w.end().format(time)));
        unavailable.forEach(u -> exceptions.add(u.from().format(date) + " – " + u.to().format(date)));
        modeRows.addAll(modes);
    }
    /** One sentence per candidate, from the same criteria the policy applies: the first against the second, the others against the first. */
    static Map<UUID,String> rankReasons(List<ProviderCandidateDto> candidates, boolean loadsComplete) {
        var reasons = new HashMap<UUID,String>();
        for (int i = 0; i < candidates.size(); i++) {
            var c = candidates.get(i);
            if (c.area() == GeographicArea.REMOTE) {
                // La policy propone il Centro PICUS solo quando il territorio non offre alternative.
                reasons.put(c.offerId(), "Nel comune della OPT e in quelli confinanti non c’è un erogatore disponibile: resta il servizio da remoto.");
                continue;
            }
            if (candidates.size() == 1) { reasons.put(c.offerId(), "È l’unico erogatore disponibile nel comune della OPT o nei comuni confinanti."); continue; }
            var higher = i == 0 ? c : candidates.getFirst();
            var lower = i == 0 ? candidates.get(1) : c;
            var criterion = ProviderRankingPolicy.decidedBy(higher, lower, loadsComplete);
            String why = switch (criterion) {
                case TERRITORY -> i == 0 ? "È il più vicino: " + area(c) + "." : "È più lontano: " + area(c) + ".";
                case PROVIDER_TYPE -> i == 0 ? "A parità di territorio, l’operatore del programma precede le OPT."
                        : "Stesso territorio, ma gli operatori del programma precedono le OPT.";
                case WORKLOAD -> "A parità di territorio e tipo, " + (i == 0 ? "ha meno" : "ha più") + " appuntamenti attivi ("
                        + c.activeAppointmentLoad().orElseThrow() + " contro "
                        + (i == 0 ? lower : higher).activeAppointmentLoad().orElseThrow() + ").";
                case STABLE_ORDER -> "Pari per territorio, tipo e carico: vale un ordine fisso.";
            };
            reasons.put(c.offerId(), why);
        }
        return reasons;
    }
    private static String area(ProviderCandidateDto c) {
        return switch (c.area()) {
            case SAME_MUNICIPALITY -> "stesso comune della OPT richiedente";
            case ADJACENT_MUNICIPALITY -> "comune confinante";
            case OTHER_MUNICIPALITY -> "comune non confinante";
            case REMOTE -> "servizio da remoto";
        };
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
        return appointmentAction(id,flash,"create-"+assignmentId,form,()->warnings(appointments.create(id,new CreateAppointmentCommand(assignmentId,form.details())),flash));
    }
    @PostMapping("/requests/{id}/workflow/edit-appointment")
    public String edit(@PathVariable UUID id,@RequestParam UUID appointmentId,@RequestParam long version,
            @ModelAttribute AppointmentForm form,RedirectAttributes flash) {
        return appointmentAction(id,flash,"edit-"+appointmentId+"-"+version,form,()->{checkAppointment(id,appointmentId); warnings(appointments.updateDetails(appointmentId,version,form.details()),flash);});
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
        return appointmentAction(id,flash,"revise-"+changeId+"-"+changeVersion+"-"+appointmentVersion,form,()->{checkChange(id,changeId,appointmentId);warnings(appointments.reviseForChange(changeId,changeVersion,appointmentVersion,form.details()),flash);});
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
        if(!result.warnings().isEmpty()) flash.addFlashAttribute("appointmentWarnings",result.warnings().stream().map(w -> switch (w.code()) {
            case END_TIME_UNSPECIFIED -> "Orario di fine non indicato.";
            case PROVIDER_OVERLAP -> "L’erogatore ha già un appuntamento in questo orario.";
            case POSSIBLE_OVERLAP_END_UNKNOWN -> "Verifica gli orari. Due appuntamenti potrebbero sovrapporsi.";
        }).toList());
    }
    private String appointmentAction(UUID id, RedirectAttributes flash, String target, AppointmentForm form, Runnable work) {
        return action(id, flash, () -> {
            try { work.run(); }
            catch (IllegalArgumentException | DateTimeException ex) {
                flash.addFlashAttribute("appointmentFormTarget", target);
                flash.addFlashAttribute("appointmentFormValues", form);
                var offer = currentDeclaredOffer(id);
                var errors = form.errors(ex, offer.map(DeclaredOffer::availability).orElse(null),
                        offer.map(DeclaredOffer::modes).orElse(Set.of()));
                flash.addFlashAttribute("appointmentFieldErrors", errors);
                throw ex;
            }
        });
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
    public record AppointmentForm(String date,String startTime,String endTime,String mode,String municipalityCode,
            String venue,String contactName,String contactPhone,String videoUrl,
            String latitude,String longitude,String positionApproximate) {
        AppointmentForm(String date,String startTime,String endTime,String mode,String municipalityCode,
                String venue,String contactName,String contactPhone,String videoUrl) {
            this(date,startTime,endTime,mode,municipalityCode,venue,contactName,contactPhone,videoUrl,null,null,null);
        }
        AppointmentDetails details() {
            return new AppointmentDetails(LocalDate.parse(date == null ? "" : date), LocalTime.parse(startTime == null ? "" : startTime),
                    endTime==null || endTime.isBlank()?null:LocalTime.parse(endTime), DeliveryMode.valueOf(mode == null ? "" : mode), municipalityCode,venue,contactName,contactPhone,videoUrl,
                    AppointmentPosition.parse(latitude, longitude, positionApproximate));
        }
        Map<String,String> errors(RuntimeException failure, DeclaredAvailability availability, Set<DeliveryMode> offeredModes) {
            Map<String,String> result = new LinkedHashMap<>();
            LocalDate day = null;
            try { day = LocalDate.parse(date == null ? "" : date); } catch (DateTimeException ex) { result.put("date", "Inserisci una data valida."); }
            LocalTime start = null, end = null;
            try { start = LocalTime.parse(startTime == null ? "" : startTime); } catch (DateTimeException ex) { result.put("startTime", "Inserisci un orario iniziale valido."); }
            if (endTime != null && !endTime.isBlank()) {
                try { end = LocalTime.parse(endTime); } catch (DateTimeException ex) { result.put("endTime", "Inserisci un orario finale valido."); }
                if (start != null && end != null && !end.isAfter(start)) result.put("endTime", "L’ora finale deve essere successiva all’inizio.");
            }
            if (!"IN_PERSON".equals(mode) && !"REMOTE".equals(mode)) result.put("mode", "Seleziona una modalità valida.");
            if ("IN_PERSON".equals(mode)) {
                required(result,"municipalityCode",municipalityCode,32,"Comune");
                required(result,"venue",venue,255,"Luogo");
                required(result,"contactName",contactName,120,"Referente professionale");
                required(result,"contactPhone",contactPhone,32,"Telefono professionale");
                if (contactPhone != null && !contactPhone.isBlank()) {
                    String phone = contactPhone.strip(); long digits = phone.chars().filter(Character::isDigit).count();
                    if (!phone.matches("\\+?[0-9][0-9 ()-]*") || digits < 7 || digits > 15) result.put("contactPhone", "Inserisci un telefono valido (7–15 cifre).");
                }
            } else if ("REMOTE".equals(mode)) {
                required(result,"videoUrl",videoUrl,2048,"Link HTTPS");
                if (!result.containsKey("videoUrl")) {
                    try { var uri = java.net.URI.create(videoUrl.strip()); if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost()==null || uri.getUserInfo()!=null || uri.getPort()==0 || uri.getPort()>65535) throw new IllegalArgumentException(); }
                    catch (IllegalArgumentException ex) { result.put("videoUrl", "Inserisci un link HTTPS valido."); }
                }
            }
            // Check independent fields even if AppointmentDetails rejected an earlier field (e.g. phone).
            if (availability != null) {
                if (!result.containsKey("mode") && !offeredModes.contains(DeliveryMode.valueOf(mode))) {
                    result.put("mode", "Modalità non dichiarata dall’erogatore.");
                }
                var daySlots = day == null ? List.<WeeklyAvailability>of() : slotsOn(availability, day.getDayOfWeek());
                if (day != null && daySlots.isEmpty()) result.put("date", "L’erogatore non è disponibile in questo giorno.");
                // If the day is invalid, still check times against the declared weekly intervals.
                var slots = daySlots.isEmpty() ? availability.weekly() : daySlots;
                boolean startCovered = start != null && coversTime(slots, start, false);
                if (start != null && (!startCovered || (day != null && !daySlots.isEmpty()
                        && !availability.coversStart(day.atTime(start))))) {
                    result.putIfAbsent("startTime", "Scegli un orario iniziale nella disponibilità dell’erogatore.");
                    startCovered = false;
                }
                if (end != null && !result.containsKey("endTime")) {
                    boolean endCovered = coversTime(slots, end, true);
                    if (startCovered && start != null && end.isAfter(start)) {
                        if (day != null && !daySlots.isEmpty()) {
                            endCovered = availability.covers(day.atTime(start), day.atTime(end));
                        } else {
                            endCovered = coversInterval(slots, start, end);
                        }
                    }
                    if (!endCovered) result.put("endTime", "L’intero intervallo deve rientrare nella disponibilità.");
                }
            }
            String message = Objects.toString(failure.getMessage(), "");
            if (message.equals("Appuntamento fuori dalla disponibilita dichiarata") && availability == null) {
                result.putIfAbsent("date", "Controlla il giorno e le eventuali indisponibilità.");
                result.putIfAbsent("startTime", "Scegli una fascia dichiarata dall’erogatore.");
                if (end != null) result.putIfAbsent("endTime", "L’intero intervallo deve rientrare nella disponibilità.");
            } else if (message.equals("Comune appuntamento non registrato")) result.putIfAbsent("municipalityCode", "Seleziona un comune registrato.");
            else if (message.equals("Modalita non dichiarata dall'erogatore")) result.putIfAbsent("mode", "Modalità non dichiarata dall’erogatore.");
            if (result.isEmpty()) result.put("form", "Controlla i dettagli dell’appuntamento; nessuna modifica è stata salvata.");
            return result;
        }
        private static List<WeeklyAvailability> slotsOn(DeclaredAvailability availability, DayOfWeek day) {
            return availability.weekly().stream().filter(slot -> slot.day() == day).toList();
        }
        private static boolean coversTime(List<WeeklyAvailability> slots, LocalTime time, boolean end) {
            return slots.stream().anyMatch(slot -> end
                    ? time.isAfter(slot.start()) && !time.isAfter(slot.end())
                    : !time.isBefore(slot.start()) && time.isBefore(slot.end()));
        }
        private static boolean coversInterval(List<WeeklyAvailability> slots, LocalTime start, LocalTime end) {
            return slots.stream().anyMatch(slot -> !start.isBefore(slot.start()) && !end.isAfter(slot.end()));
        }
        private static void required(Map<String,String> errors,String key,String value,int max,String label) {
            if (value == null || value.isBlank()) errors.put(key,label+": campo obbligatorio.");
            else if (value.strip().length()>max) errors.put(key,label+": massimo "+max+" caratteri.");
        }
    }
}
