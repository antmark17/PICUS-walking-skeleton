package it.picus.requests.web;

import it.picus.requests.api.RequestUseCases;
import it.picus.requests.api.RequestReadUseCases;
import it.picus.requests.api.BancoRequestDetailView;
import it.picus.requests.api.ProposalStatus;
import it.picus.requests.api.AppointmentStatus;
import it.picus.requests.api.AppointmentChangeStatus;
import it.picus.matching.api.ProposalRecipient;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.territory.api.TerritoryUseCases;
import java.util.Map;
import java.util.HashMap;
import org.springframework.beans.factory.annotation.Autowired;
import it.picus.requests.api.RequestView;
import it.picus.requests.domain.RequestStatus;
import java.security.Principal;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Area Banco: nessun accesso diretto a JPA e nessuna autorizzazione affidata alla UI. */
@Controller
@RequestMapping("/banco/requests")
public class BancoRequestController {
    private static final DateTimeFormatter IT_DATE = DateTimeFormatter
            .ofPattern("dd/MM/yyyy, HH:mm", Locale.ITALIAN)
            .withZone(ZoneId.of("Europe/Rome"));

    private final ObjectProvider<RequestUseCases> requestUseCases;
    @Autowired(required = false) private OrganizationLookup organizations;
    @Autowired(required = false) private TerritoryUseCases territory;
    @Autowired(required = false) private RequestReadUseCases requestReads;

    public BancoRequestController(ObjectProvider<RequestUseCases> requestUseCases) {
        this.requestUseCases = requestUseCases;
    }

    @GetMapping
    public String list(Model model, Principal principal) {
        List<BancoRequestRow> rows = service().listForBanco().stream()
                .sorted(Comparator.comparing(RequestView::createdAt).reversed())
                .map(this::toRow)
                .toList();
        model.addAttribute("requests", rows);
        Map<UUID, String> nextActionActors = new HashMap<>();
        Map<UUID, String> nextActionLabels = new HashMap<>();
        for (BancoRequestRow row : rows) {
            NextAction action = switch (row.stato()) {
                case "DA_VALUTARE" -> new NextAction("BANCO", "Avvia elaborazione");
                case "IN_ELABORAZIONE" -> requestReads == null
                        ? new NextAction("UNKNOWN", "Non disponibile")
                        : nextAction(requestReads.getForBanco(row.id()));
                default -> new NextAction("NONE", "Nessuna azione");
            };
            nextActionActors.put(row.id(), action.actor());
            nextActionLabels.put(row.id(), action.labelFor(row.stato(), row.statoLabel()));
        }
        model.addAttribute("nextActionActors", nextActionActors);
        model.addAttribute("nextActionLabels", nextActionLabels);
        model.addAttribute("municipalityLabels", municipalityLabels(rows));
        model.addAttribute("accountName", accountName(principal));
        return "banco/requests";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable UUID id, Model model, Principal principal) {
        RequestView request = service().getForBanco(id);
        model.addAttribute("request", new BancoRequestDetails(
                request.id(), request.organizationId(), organizationLabel(request.organizationId()),
                request.misuraRichiesta(), IT_DATE.format(request.createdAt()),
                request.status().name(), statusLabel(request.status()),
                request.status() == RequestStatus.DA_VALUTARE));
        model.addAttribute("accountName", accountName(principal));
        return "banco/request-detail";
    }

    @PostMapping("/{id}/start")
    public String start(@PathVariable UUID id, RedirectAttributes redirect) {
        RequestUseCases useCases = service();
        // Controllo anche lato server: un bottone disabilitato nel browser non basta.
        RequestView request = useCases.getForBanco(id);
        if (request.status() != RequestStatus.DA_VALUTARE) {
            redirect.addFlashAttribute("alreadyProcessing", true);
            return "redirect:/banco/requests/" + id;
        }
        // La transizione vera, atomica e autorizzata e' responsabilita' del G2.
        useCases.startProcessing(id);
        redirect.addFlashAttribute("startSuccess", true);
        return "redirect:/banco/requests/" + id;
    }

    /** The currently registered OPT municipality, not a historical snapshot of the request. */
    private Map<UUID, String> municipalityLabels(List<BancoRequestRow> rows) {
        Map<UUID, String> result = new HashMap<>();
        if (territory == null || organizations == null || rows.isEmpty()) return result;
        Map<String, String> names = new HashMap<>();
        territory.listMunicipalities().forEach(m -> names.put(m.code(), m.name()));
        rows.stream().map(BancoRequestRow::organizationId).distinct()
            .filter(organizations::existsById)
            .forEach(id -> territory.getForBanco(id).ifPresent(t ->
                result.put(id, names.getOrDefault(t.municipalityCode(), t.municipalityCode()))));
        return result;
    }

    private RequestUseCases service() {
        RequestUseCases bean = requestUseCases.getIfAvailable();
        if (bean == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Servizio richieste non disponibile");
        }
        return bean;
    }

    private static String accountName(Principal principal) {
        return principal != null ? principal.getName() : "Banco Alimentare";
    }

    private String organizationLabel(UUID organizationId) {
        if (organizations != null) {
            var known = organizations.lookup(organizationId);
            if (known.isPresent()) return known.get().name();
        }
        String id = organizationId.toString();
        return "OPT · " + id.substring(0, 8)
            + "…" + id.substring(id.length() - 4);
    }

    static String statusLabel(RequestStatus status) {
        return switch(status) {
            case DA_VALUTARE -> "Da valutare";
            case IN_ELABORAZIONE -> "In elaborazione";
            case COMPLETATA -> "Completata";
            case ANNULLATA -> "Annullata";
            case RIFIUTATA -> "Rifiutata";
        };
    }

    private BancoRequestRow toRow(RequestView r) {
        String id = r.id().toString();
        return new BancoRequestRow(r.id(), id.substring(0, 8) + "…" + id.substring(id.length() - 4),
                r.organizationId(), organizationLabel(r.organizationId()),
                r.misuraRichiesta(), IT_DATE.format(r.createdAt()), r.status().name(),
                statusLabel(r.status()), r.status() == RequestStatus.DA_VALUTARE,
                id + " " + r.organizationId() + " " + organizationLabel(r.organizationId()) + " " + r.misuraRichiesta());
    }

    /** Indicazione MVC derivata dalle API pubbliche; non modifica gli stati di dominio. */
    public record NextAction(String actor, String label) {
        // Called only by Java, never through SpringEL.
        public String labelFor(String status, String officialLabel) {
            if (!"IN_ELABORAZIONE".equals(status) || "UNKNOWN".equals(actor)) {
                return officialLabel;
            }
            if ("OPT".equals(actor) || "OPERATOR".equals(actor)) {
                String who = "OPT".equals(actor) ? "OPT" : "operatore";
                return "Attesa " + who + ("Conferma appuntamento".equals(label) ? ": conferma" : ": proposta");
            }
            return label;
        }
    }

    static NextAction nextAction(BancoRequestDetailView detail) {
        if (detail == null) return new NextAction("UNKNOWN", "Non disponibile");
        if (detail.request().status() == RequestStatus.DA_VALUTARE)
            return new NextAction("BANCO", "Avvia elaborazione");
        if (detail.request().status() != RequestStatus.IN_ELABORAZIONE)
            return new NextAction("NONE", "Nessuna azione");
        if (detail.changes().stream().anyMatch(c -> c.status() == AppointmentChangeStatus.OPEN))
            return new NextAction("BANCO", "Gestisci segnalazione");
        var activeAppointment = detail.appointments().stream().filter(a ->
                a.status() == AppointmentStatus.PENDING_CONFIRMATION || a.status() == AppointmentStatus.CONFIRMED
                        || a.status() == AppointmentStatus.PUBLISHED).findFirst();
        if (activeAppointment.isPresent()) {
            var a = activeAppointment.get();
            return switch (a.status()) {
                case PENDING_CONFIRMATION -> waiting(a.recipient(), "Conferma appuntamento");
                case CONFIRMED -> new NextAction("BANCO", "Pubblica appuntamento");
                case PUBLISHED -> new NextAction("BANCO", "Verifica prestazione");
                default -> new NextAction("UNKNOWN", "Non disponibile");
            };
        }
        var activeProposal = detail.proposals().stream().map(p -> p.proposal()).filter(p ->
                p.status() == ProposalStatus.PENDING || p.status() == ProposalStatus.ACCEPTED).findFirst();
        if (activeProposal.isPresent()) {
            var proposal = activeProposal.get();
            return proposal.status() == ProposalStatus.PENDING
                    ? waiting(proposal.recipient(), "Risposta alla proposta")
                    : new NextAction("BANCO", "Programma appuntamento");
        }
        return new NextAction("BANCO", "Scegli erogatore");
    }

    private static NextAction waiting(ProposalRecipient recipient, String label) {
        return new NextAction(recipient.type() == ProposalRecipient.Type.OPT_ORGANIZATION
                ? "OPT" : "OPERATOR", label);
    }

    /** Record di sola presentazione, senza modificare il dominio del Gruppo 2. */
    public record BancoRequestRow(UUID id, String idBreve, UUID organizationId,
                                  String organizationLabel, String misuraRichiesta,
                                  String dataInvio, String stato, String statoLabel,
                                  boolean avviabile, String searchText) {}

    public record BancoRequestDetails(UUID id, UUID organizationId, String organizationLabel,
                                      String misuraRichiesta, String dataInvio,
                                      String stato, String statoLabel, boolean avviabile) {}
}
