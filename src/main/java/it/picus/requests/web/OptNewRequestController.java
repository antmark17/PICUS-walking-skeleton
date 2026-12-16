package it.picus.requests.web;

import it.picus.requests.api.RequestUseCases;
import it.picus.catalog.api.CatalogUseCases;
import it.picus.catalog.api.MeasureUnavailableException;
import it.picus.catalog.api.MeasureView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.security.Principal;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;

/**
 * Interfaccia OPT per l'invio di una richiesta.
 * L'organizzazione NON arriva dal form: e' ricavata dal principal nel servizio G2.
 * Le opzioni arrivano dal catalogo; la validazione di attivazione rimane nel servizio G2.
 */
@Controller
public class OptNewRequestController {

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private OptPresentation presentation;

    private final ObjectProvider<RequestUseCases> requestUseCases;
    private final CatalogUseCases catalog;

    public OptNewRequestController(ObjectProvider<RequestUseCases> requestUseCases, CatalogUseCases catalog) {
        this.requestUseCases = requestUseCases;
        this.catalog = catalog;
    }

    @GetMapping("/opt/requests/new")
    public String newRequest(Model model, Principal principal) {
        var form = new NewRequestForm();
        form.setSubmissionId(UUID.randomUUID());
        model.addAttribute("requestForm", form);
        prepareModel(model, principal);
        return "opt/new-request";
    }

    @PostMapping("/opt/requests")
    public String submitRequest(@Valid @ModelAttribute("requestForm") NewRequestForm requestForm,
                                BindingResult errors,
                                Model model,
                                Principal principal) {
        if (errors.hasErrors()) {
            prepareModel(model, principal);
            return "opt/new-request";
        }

        // Nessun organizationId, stato o identificativo assistito nel payload.
        UUID submissionId = requestForm.getSubmissionId();
        try {
            UUID id = submissionId == null
                    ? requireUseCases().submitRequest(requestForm.getMisuraRichiesta())
                    : requireUseCases().submitRequest(requestForm.getMisuraRichiesta(), submissionId);
            return "redirect:/opt/requests/" + id;
        } catch (DataIntegrityViolationException simultaneous) {
            // The twin submission won the race: show the request it recorded (ownership is checked there).
            if (submissionId == null) throw simultaneous;
            return "redirect:/opt/requests/" + submissionId;
        } catch (MeasureUnavailableException exception) {
            errors.rejectValue("misuraRichiesta", "measure.unavailable", "Seleziona una misura valida e attiva");
            prepareModel(model, principal);
            return "opt/new-request";
        }
    }

    private void prepareModel(Model model, Principal principal) {
        var active = catalog.listActiveMeasures();
        model.addAttribute("measures", active.stream().map(MeasureView::name).toList());
        model.addAttribute("measureDescriptions", active.stream().collect(java.util.stream.Collectors.toMap(MeasureView::name, m -> java.util.Objects.toString(m.description(), ""), (a,b) -> a)));
        String fallback = principal != null ? principal.getName() : "Organizzazione partner";
        model.addAttribute("accountName", presentation == null ? fallback : presentation.organization(fallback));
        model.addAttribute("municipalityLabel", presentation == null ? "—" : presentation.municipality());
    }

    private RequestUseCases requireUseCases() {
        RequestUseCases service = requestUseCases.getIfAvailable();
        if (service == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Servizio richieste non disponibile");
        }
        return service;
    }

    public static class NewRequestForm {
        @NotBlank(message = "Seleziona una misura")
        private String misuraRichiesta;

        private UUID submissionId;

        public UUID getSubmissionId() {
            return submissionId;
        }

        public void setSubmissionId(UUID submissionId) {
            this.submissionId = submissionId;
        }

        public String getMisuraRichiesta() {
            return misuraRichiesta;
        }

        public void setMisuraRichiesta(String misuraRichiesta) {
            this.misuraRichiesta = misuraRichiesta;
        }
    }
}
