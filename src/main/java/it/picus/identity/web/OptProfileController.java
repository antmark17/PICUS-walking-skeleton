package it.picus.identity.web;

import it.picus.geocoding.application.OrganizationLocationService;
import it.picus.organizations.application.OrganizationManagementService;
import it.picus.organizations.domain.Organization;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.NoSuchElementException;

@Controller
@RequestMapping("/opt/profile")
public class OptProfileController {

    private final OrganizationManagementService organizations;

    private final OrganizationLocationService locations;

    public OptProfileController(
            OrganizationManagementService organizations,
            OrganizationLocationService locations
    ) {

        this.organizations = organizations;
        this.locations = locations;
    }

    @GetMapping
    public String profile(Model model) {

        Organization organization =
                organizations.findOwnOrganization();

        model.addAttribute(
                "organization",
                organization
        );

        model.addAttribute(
                "accountName",
                organization.name()
        );

        return "opt/profile";
    }

    @PostMapping("/complete")
    public String complete(
            @RequestParam(required = false) String address,
            @RequestParam(required = false) String taxCode,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String facilityCode,
            @RequestParam(required = false) Integer assistedCount,
            @RequestParam(required = false) String activityType,
            RedirectAttributes flash
    ) {

        try {

            Organization completed = organizations.completeOwnProfile(
                    new OrganizationManagementService.ProfileData(
                            address,
                            taxCode,
                            city,
                            facilityCode,
                            assistedCount,
                            activityType
                    )
            );

            // L'OPT completa solo campi vuoti: se l'indirizzo e' cambiato la posizione viene ricalcolata.
            locations.refresh(completed.id(), completed.city(), completed.address(), null);

            flash.addFlashAttribute(
                    "workflowSuccess",
                    "Anagrafica aggiornata correttamente."
            );

        } catch (OptimisticLockingFailureException ex) {

            flash.addFlashAttribute("workflowError",
                    "Anagrafica aggiornata da un altro utente. Verifica i dati e riprova.");

        } catch (IllegalArgumentException ex) {

            flash.addFlashAttribute(
                    "workflowError",
                    "Dati non validi: verifica i campi inseriti."
            );
        }

        return "redirect:/opt/profile";
    }

    @ExceptionHandler(NoSuchElementException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public void notFound() {
    }
}