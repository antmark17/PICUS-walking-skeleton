package it.picus.identity.web;

import it.picus.operators.application.ProfileValidationException;
import it.picus.catalog.api.CatalogUseCases;
import it.picus.identity.application.OperatorAccountManagementService;
import it.picus.operators.api.OperatorType;
import it.picus.operators.application.OperatorManagementService;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.providers.api.ProfessionalOfferUseCases;
import it.picus.territory.api.TerritoryUseCases;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;

@Controller
@RequestMapping("/banco/operators/registry")
public class BancoOperatorManagementController {
    private static final String BASE = "/banco/operators/registry";
    private final OperatorManagementService operators;
    private final OperatorAccountManagementService accounts;
    private final OrganizationLookup organizations;
    private final CatalogUseCases catalog;
    private final TerritoryUseCases territories;
    private final ProfessionalOfferUseCases offers;

    public BancoOperatorManagementController(OperatorManagementService operators,
            OperatorAccountManagementService accounts, OrganizationLookup organizations,
            CatalogUseCases catalog, TerritoryUseCases territories, ProfessionalOfferUseCases offers) {
        this.operators = operators;
        this.accounts = accounts;
        this.organizations = organizations;
        this.catalog = catalog;
        this.territories = territories;
        this.offers = offers;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("operators", operators.list());
        choices(model);
        return "banco/operator-registry/index";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable UUID id, Model model) {
        var detail = operators.detail(id);
        model.addAttribute("operator", detail.operator());
        model.addAttribute("version", detail.version());
        model.addAttribute("account", accounts.findAccount(id).orElse(null));
        model.addAttribute("offers", offers.listForBanco().stream().filter(o -> o.operatorId().equals(id)).toList());
        choices(model);
        return "banco/operator-registry/detail";
    }

    @PostMapping("/create")
    public String create(@RequestParam String firstName, @RequestParam String lastName,
            @RequestParam OperatorType type, @RequestParam(required = false) String email,
            @RequestParam(required = false) String phone, @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) String municipalityCode,
            @RequestParam(required = false) Set<UUID> measureIds,
            @RequestParam(required = false) String username, @RequestParam(required = false) String password,
            RedirectAttributes flash) {
        try {
            var saved = operators.register(new OperatorManagementService.ProfileData(firstName, lastName,
                    type, email, phone, organizationId, municipalityCode, measureIds), username, password);
            flash.addFlashAttribute("workflowSuccess", "Operatore registrato.");
            return "redirect:" + BASE + "/" + saved.id();
        } catch (ProfileValidationException ex) {
            flash.addFlashAttribute("workflowError", ex.getMessage());
            return "redirect:" + BASE;
        } catch (IllegalArgumentException | DataIntegrityViolationException ex) {
            flash.addFlashAttribute("workflowError", "Registrazione non riuscita: controlla dati e credenziali.");
            return "redirect:" + BASE;
        }
    }

    @PostMapping("/{id}/update")
    public String update(@PathVariable UUID id, @RequestParam long version, @RequestParam boolean active,
            @RequestParam String firstName, @RequestParam String lastName, @RequestParam OperatorType type,
            @RequestParam(required = false) String email, @RequestParam(required = false) String phone,
            @RequestParam(required = false) UUID organizationId, @RequestParam(required = false) String municipalityCode,
            @RequestParam(required = false) Set<UUID> measureIds, @RequestParam(required = false) String username,
            @RequestParam(required = false) String password, RedirectAttributes flash) {
        return action(id, flash, () -> operators.update(id, version, active,
                new OperatorManagementService.ProfileData(firstName, lastName, type, email, phone,
                        organizationId, municipalityCode, measureIds), username, password));
    }

    @PostMapping("/{id}/account/create")
    public String createAccount(@PathVariable UUID id, @RequestParam String username,
            @RequestParam String password, RedirectAttributes flash) {
        return action(id, flash, () -> operators.createAccount(id, username, password));
    }

    @PostMapping("/{id}/account/reset-password")
    public String resetPassword(@PathVariable UUID id, @RequestParam String newPassword, RedirectAttributes flash) {
        return action(id, flash, () -> accounts.resetPassword(id, newPassword));
    }

    @PostMapping("/{id}/account/disable")
    public String disable(@PathVariable UUID id, @RequestParam(defaultValue = "false") boolean confirmed,
            RedirectAttributes flash) {
        return action(id, flash, () -> {
            if (!confirmed) throw new IllegalArgumentException("Conferma richiesta");
            accounts.disableAccount(id);
        });
    }

    @PostMapping("/{id}/account/restore")
    public String restore(@PathVariable UUID id, @RequestParam String newPassword,
            @RequestParam(defaultValue = "false") boolean confirmed, RedirectAttributes flash) {
        return action(id, flash, () -> {
            if (!confirmed) throw new IllegalArgumentException("Conferma richiesta");
            operators.restoreAccess(id, newPassword);
        });
    }

    private void choices(Model model) {
        model.addAttribute("types", OperatorType.values());
        model.addAttribute("organizations", organizations.listKnown());
        model.addAttribute("municipalities", territories.listMunicipalities());
        model.addAttribute("measures", catalog.listForBanco());
        model.addAttribute("accountName", "Banco");
    }

    private String action(UUID id, RedirectAttributes flash, Runnable operation) {
        try {
            operation.run();
            flash.addFlashAttribute("workflowSuccess", "Operazione completata.");
        } catch (OptimisticLockingFailureException ex) {
            flash.addFlashAttribute("workflowError", "Profilo modificato: ricarica e verifica i dati.");
        } catch (ProfileValidationException ex) {
            flash.addFlashAttribute("workflowError", ex.getMessage());
        } catch (IllegalArgumentException | DataIntegrityViolationException ex) {
            flash.addFlashAttribute("workflowError", "Operazione non riuscita: verifica dati e stato.");
        }
        return "redirect:" + BASE + "/" + id;
    }

    @ExceptionHandler(NoSuchElementException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public void notFound() {}
}
