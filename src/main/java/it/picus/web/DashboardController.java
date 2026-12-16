package it.picus.web;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.AuthenticatedActor;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.operators.api.OperatorDirectory;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.reporting.api.*;
import it.picus.requests.api.*;
import it.picus.requests.application.RequestNotFoundException;
import it.picus.requests.domain.RequestStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.time.Instant;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Autowired;

/** G3: aggregazione esclusivamente di DTO pubblici. Nessun accesso alla persistenza. */
@Controller
public class DashboardController {
    private final CurrentActorProvider actors;
    private final RequestUseCases requests;
    private final ProposalUseCases proposals;
    private final AppointmentUseCases appointments;
    private final QuarterlyReportUseCases reports;
    private final OperatorDirectory operators;
    private final OrganizationLookup organizations;
    @Autowired(required = false) private RequestReadUseCases requestReads;
    private static final ZoneId ROME = ZoneId.of("Europe/Rome");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ROME);

    public DashboardController(CurrentActorProvider actors, RequestUseCases requests,
            ProposalUseCases proposals, AppointmentUseCases appointments,
            QuarterlyReportUseCases reports, OperatorDirectory operators, OrganizationLookup organizations) {
        this.actors = actors; this.requests = requests; this.proposals = proposals;
        this.appointments = appointments; this.reports = reports; this.operators = operators;
        this.organizations = organizations;
    }

    @GetMapping("/banco/dashboard")
    public String banco(Model model) {
        var actor = require(ActorRole.BANCO);
        var all = requests.listForBanco();
        var scheduled = appointments.listForBanco();
        var now = LocalDate.now(ROME);
        int quarter = (now.getMonthValue() - 1) / 3 + 1;
        var inbox = reports.listReceived(new ReportFilter(now.getYear(), quarter, null, null, null));
        long pending = all.stream().filter(r -> r.status() == RequestStatus.IN_ELABORAZIONE)
                .flatMap(r -> proposals.getForRequest(r.id()).proposals().stream())
                .filter(p -> p.proposal().status() == ProposalStatus.PENDING).count();
        var metrics = List.of(metric("Da valutare", count(all, RequestStatus.DA_VALUTARE)),
                metric("In elaborazione", count(all, RequestStatus.IN_ELABORAZIONE)),
                metric("Proposte in attesa", pending),
                metric("Appuntamenti da confermare", scheduled.stream().filter(a -> a.status() == AppointmentStatus.PENDING_CONFIRMATION).count()),
                metric("Appuntamenti da pubblicare", scheduled.stream().filter(a -> a.status() == AppointmentStatus.CONFIRMED).count()),
                metric("Schede ricevute · " + quarter + "° trimestre " + now.getYear(), inbox.stream().filter(r -> r.receiptState() == ReportInboxItemDto.ReceiptState.RECEIVED).count()));
        model.addAttribute("recentAppointments", recentAppointments(scheduled, List.of(), "/banco/appointments"));
        common(model, actor, "Banco Alimentare", metrics, "Richieste recenti", rows(all, true),
                List.of(new QuickLink("Richieste", "/banco/requests"), new QuickLink("Catalogo e offerte", "/banco/catalog"),
                        new QuickLink("Appuntamenti", "/banco/appointments"), new QuickLink("Anagrafiche", "/banco/organizations"),
                        new QuickLink("Rendicontazione", "/banco/reports"), new QuickLink("Statistiche OPT", "/banco/opt-statistics")));
        return "dashboard";
    }

    @GetMapping("/opt/dashboard")
    public String opt(Model model) {
        var actor = require(ActorRole.OPT);
        var own = requests.listMine();
        var published = appointments.listPublishedMine();
        var assigned = appointments.listAssigned();
        String name = organizations.lookup(actor.organizationId().orElseThrow())
                .map(o -> o.name()).orElse(actor.username());
        var metrics = List.of(metric("In programmazione", count(own, RequestStatus.DA_VALUTARE) + count(own, RequestStatus.IN_ELABORAZIONE)),
                metric("Completate", count(own, RequestStatus.COMPLETATA)),
                metric("Proposte ricevute in attesa", proposals.countPendingIncoming()),
                metric("Appuntamenti pubblicati attivi", published.stream().filter(a -> a.status() == AppointmentStatus.PUBLISHED).count()),
                metric("Dettagli da confermare come erogatrice", assigned.stream().filter(a -> a.status() == AppointmentStatus.PENDING_CONFIRMATION).count()));
        long activeAppointments = java.util.stream.Stream.concat(
                published.stream().filter(a -> a.status() == AppointmentStatus.PUBLISHED).map(PublishedAppointmentView::id),
                assigned.stream().filter(a -> a.status() == AppointmentStatus.PUBLISHED || a.status() == AppointmentStatus.CONFIRMED || a.status() == AppointmentStatus.PENDING_CONFIRMATION).map(AppointmentView::id))
                .distinct().count();
        model.addAttribute("optOverview", List.of(metric("Le mie richieste", own.size()), metrics.get(0), metrics.get(1), metric("Appuntamenti attivi", activeAppointments)));
        model.addAttribute("recentAppointments", recentAppointments(assigned, published, "/opt/appointments"));
        common(model, actor, name, metrics, "Le mie ultime richieste", rows(own, false),
                List.of(new QuickLink("Le mie richieste", "/opt/requests"), new QuickLink("Nuova richiesta", "/opt/requests/new"), new QuickLink("Proposte ricevute", "/opt/proposals"), new QuickLink("Appuntamenti", "/opt/appointments"), new QuickLink("Sezione 1", "/opt/statistics")));
        return "dashboard";
    }

    @GetMapping("/operator/dashboard")
    public String operator(Model model) {
        var actor = require(ActorRole.OPERATORE);
        var profile = operators.findById(actor.operatorId().orElseThrow())
                .filter(o -> o.active() && o.personalAccountEligible())
                .orElseThrow(() -> new AccessDeniedException("Profilo operatore non disponibile"));
        var own = reports.listMine();
        List<ProposalView> incoming = List.of();
        List<AppointmentView> assigned = List.of();
        boolean proposalsAvailable = true, appointmentsAvailable = true;
        try { incoming = proposals.listIncoming(); }
        catch (AccessDeniedException | ProposalIntegrationException ex) { proposalsAvailable = false; }
        try { assigned = appointments.listAssigned(); }
        catch (AccessDeniedException | AppointmentIntegrationException ex) { appointmentsAvailable = false; }
        var metrics = List.of(
                proposalsAvailable ? metric("Proposte in attesa", incoming.stream().filter(p -> p.status() == ProposalStatus.PENDING).count()) : new Metric("Proposte in attesa", "Non disponibile"),
                appointmentsAvailable ? metric("Appuntamenti attivi", assigned.stream().filter(DashboardController::active).count()) : new Metric("Appuntamenti attivi", "Non disponibile"),
                appointmentsAvailable ? metric("Da confermare", assigned.stream().filter(a -> a.status() == AppointmentStatus.PENDING_CONFIRMATION).count()) : new Metric("Da confermare", "Non disponibile"),
                metric("Schede da compilare o correggere", own.stream().filter(r -> r.status() == ReportStatus.BOZZA || r.status() == ReportStatus.DA_CORREGGERE).count()));
        var recent = own.stream().sorted(Comparator.comparing(ReportSummaryDto::updatedAt).reversed()).limit(3)
                .map(r -> new Row(r.quarter() + "° trimestre " + r.year(), reportLabel(r.status()), DATE.format(r.updatedAt()), "/operator/reports/"+r.id())).toList();
        model.addAttribute("operatorProposalsAvailable", proposalsAvailable);
        model.addAttribute("operatorAppointmentsAvailable", appointmentsAvailable);
        model.addAttribute("operatorProposals", incoming.stream().sorted(Comparator.comparing(ProposalView::createdAt).reversed()).limit(4)
                .map(p -> new Row(proposalTitle(p), proposalLabel(p.status()), DATE.format(p.createdAt()), "/operator/proposals")).toList());
        Instant now = Instant.now();
        model.addAttribute("operatorAppointments", assigned.stream().filter(DashboardController::active)
                .filter(a -> LocalDateTime.of(a.details().date(), a.details().endTime() == null ? a.details().startTime() : a.details().endTime()).atZone(ZoneId.of(a.zoneId())).toInstant().compareTo(now) >= 0)
                .sorted(Comparator.comparing((AppointmentView a) -> a.details().date()).thenComparing(a -> a.details().startTime())).limit(4)
                .map(a -> new Row(a.measureName(), appointmentLabel(a.status()), a.details().date().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + " · " + a.details().startTime().format(DateTimeFormatter.ofPattern("HH:mm")), "/operator/appointments")).toList());
        model.addAttribute("recentAppointments", recentAppointments(assigned.stream()
                .filter(a -> !active(a)).toList(), List.of(), "/operator/appointments"));
        common(model, actor, profile.firstName() + " " + profile.lastName(), metrics,
                "Rendicontazione trimestrale", recent, List.of(new QuickLink("Le mie schede", "/operator/reports"), new QuickLink("Proposte ricevute", "/operator/proposals"), new QuickLink("Appuntamenti", "/operator/appointments")));
        model.addAttribute("profile", profile);
        model.addAttribute("profileType", switch (profile.type()) {
            case INTERNO_BANCO -> "Interno Banco";
            case ESTERNO_BANCO -> "Esterno Banco";
            case ESTERNO_OPT -> "Esterno OPT";
        });
        if (!proposalsAvailable || !appointmentsAvailable) model.addAttribute("integrationNotice", "Alcuni servizi personali non sono ancora disponibili. I dati delle schede restano consultabili.");
        return "operator/dashboard";
    }

    private record RecentAppointment(UUID id, Instant timestamp, Row row) {}
    private static List<Row> recentAppointments(List<AppointmentView> assigned, List<PublishedAppointmentView> published, String href) {
        var entries = new java.util.LinkedHashMap<UUID, RecentAppointment>();
        for (var a : assigned) {
            entries.put(a.id(), new RecentAppointment(a.id(), a.createdAt(), appointmentRow(a.measureName(), a.status(), a.details(), href)));
        }
        for (var a : published) {
            entries.putIfAbsent(a.id(), new RecentAppointment(a.id(), a.publishedAt(), appointmentRow(a.measureName(), a.status(), a.details(), href)));
        }
        return entries.values().stream().sorted(Comparator.comparing(RecentAppointment::timestamp).reversed().thenComparing(RecentAppointment::id))
                .limit(5).map(RecentAppointment::row).toList();
    }
    private static Row appointmentRow(String title, AppointmentStatus status, AppointmentDetails details, String href) {
        var time = DateTimeFormatter.ofPattern("HH:mm");
        return new Row(title, appointmentLabel(status), details.date().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                + " · " + details.startTime().format(time) + (details.endTime() == null ? "" : "–" + details.endTime().format(time)), href);
    }
    private String proposalTitle(ProposalView proposal) {
        if (requestReads != null) {
            try { return requestReads.getAssigned(proposal.requestId()).measureName(); }
            catch (AccessDeniedException | RequestNotFoundException ex) { /* avoid disclosing another actor's data */ }
        }
        return "Richiesta " + proposal.requestId().toString().substring(0, 8);
    }
    private static boolean active(AppointmentView a) {
        return a.status() == AppointmentStatus.PENDING_CONFIRMATION || a.status() == AppointmentStatus.CONFIRMED || a.status() == AppointmentStatus.PUBLISHED;
    }
    private static String proposalLabel(ProposalStatus status) {
        return switch (status) { case PENDING -> "In attesa"; case ACCEPTED -> "Accettata"; case DECLINED -> "Rifiutata"; case WITHDRAWN -> "Ritirata"; case CLOSED -> "Chiusa"; };
    }
    private static String appointmentLabel(AppointmentStatus status) {
        return switch (status) { case PENDING_CONFIRMATION -> "Da confermare"; case CONFIRMED -> "Da pubblicare"; case PUBLISHED -> "Pubblicato"; case PERFORMED -> "Prestazione verificata"; case CANCELLED -> "Annullato"; case SUPERSEDED -> "Sostituito da nuova data"; };
    }
    private AuthenticatedActor require(ActorRole role) {
        var actor = actors.currentActor();
        if (actor.role() != role) throw new AccessDeniedException("Area non autorizzata");
        return actor;
    }
    private static long count(List<RequestView> rows, RequestStatus status) {
        return rows.stream().filter(r -> r.status() == status).count();
    }
    private static Metric metric(String label, long value) { return new Metric(label, Long.toString(value)); }
    private static String requestLabel(RequestStatus status, boolean banco) {
        return switch (status) {
            case DA_VALUTARE -> banco ? "Da valutare" : "In programmazione";
            case IN_ELABORAZIONE -> banco ? "In elaborazione" : "In programmazione";
            case COMPLETATA -> "Completata";
            case ANNULLATA -> "Annullata";
            case RIFIUTATA -> "Rifiutata";
        };
    }
    private static String reportLabel(ReportStatus status) {
        return switch (status) {
            case BOZZA -> "Bozza"; case INVIATA -> "Inviata"; case IN_VERIFICA -> "In verifica";
            case DA_CORREGGERE -> "Da correggere"; case VERIFICATA -> "Verificata";
        };
    }
    private List<Row> rows(List<RequestView> requests, boolean banco) {
        return requests.stream().sorted(Comparator.comparing(RequestView::createdAt).reversed()).limit(5)
                .map(r -> new Row(r.misuraRichiesta(), requestLabel(r.status(), banco), shortId(r.id()) + " · " + organizationLabel(r.organizationId()) + " · " + DATE.format(r.createdAt()),
                        (banco ? "/banco/requests/" : "/opt/requests/") + r.id())).toList();
    }
    private static String shortId(UUID id) {
        String value = id.toString();
        return value.substring(0, 8) + "…" + value.substring(value.length() - 4);
    }
    private String organizationLabel(UUID id) {
        return organizations.lookup(id).map(o -> o.name()).orElseGet(() -> "OPT · " + shortId(id));
    }
    private static void common(Model model, AuthenticatedActor actor, String name, List<Metric> metrics,
                               String recentTitle, List<Row> recent, List<QuickLink> links) {
        model.addAttribute("area", actor.role().name());
        model.addAttribute("accountName", name);
        model.addAttribute("metrics", metrics);
        model.addAttribute("recentTitle", recentTitle);
        model.addAttribute("recent", recent);
        model.addAttribute("quickLinks", links);
    }
    public record Metric(String label, String value) {}
    // date is the display subtitle; request rows also include reference and organization.
    public record Row(String title, String status, String date, String href) {}
    public record QuickLink(String label, String href) {}
}
