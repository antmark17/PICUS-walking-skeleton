package it.picus.identity.web;

import it.picus.integration.OrganizationGeography;
import it.picus.integration.OperationalMunicipalityInitializer;
import it.picus.identity.application.OptAccountManagementService;
import it.picus.identity.application.OptRegistrationService;
import it.picus.organizations.application.OrganizationManagementService;
import it.picus.geocoding.application.AddressParts;
import it.picus.geocoding.application.OrganizationLocationService;
import it.picus.organizations.domain.Organization;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.NoSuchElementException;
import java.util.UUID;

@Controller
@RequestMapping("/banco/organizations/registry")
public class BancoOptManagementController {

    private static final String BASE =
            "/banco/organizations/registry";

    private final OrganizationManagementService organizations;
    private final OptAccountManagementService accounts;
    private final OptRegistrationService registration;
    private final OrganizationLocationService locations;

    private final OperationalMunicipalityInitializer operationalMunicipalities;

    private final OrganizationGeography geography;

    public BancoOptManagementController(
            OperationalMunicipalityInitializer operationalMunicipalities,
            OrganizationGeography geography,
            OrganizationManagementService organizations,
            OptAccountManagementService accounts,
            OptRegistrationService registration,
            OrganizationLocationService locations
    ) {

        this.operationalMunicipalities = operationalMunicipalities;
        this.geography = geography;
        this.organizations = organizations;
        this.accounts = accounts;
        this.registration = registration;
        this.locations = locations;
    }

    @GetMapping
    public String list(Model model) {

        model.addAttribute(
                "organizations",
                organizations.listOrganizations()
        );

        model.addAttribute("geo", geography.profiles());
        model.addAttribute("accountName", "Banco");

        return "banco/opt-registry/index";
    }

    @GetMapping("/{id}")
    public String detail(
            @PathVariable UUID id,
            Model model
    ) {

        var snapshot = organizations.findVersionedById(id);
        model.addAttribute("organization", snapshot.organization());
        model.addAttribute("organizationVersion", snapshot.version());
        model.addAttribute("geoProfile", geography.profiles().getOrDefault(id, OrganizationGeography.Profile.EMPTY));

        // Stato dell'indirizzo gia' verificato dal server; assente se l'indirizzo e' cambiato dopo l'ultima verifica.
        locations.current(id, snapshot.organization().city(), snapshot.organization().address())
                .filter(l -> !l.needsRetry()) // provider unavailable at the time: nothing meaningful to say yet
                .map(it.picus.geocoding.application.AddressVerification::fromStored)
                .ifPresent(v -> model.addAttribute("addressStatus", v));

        model.addAttribute(
                "account",
                accounts.findAccount(id).orElse(null)
        );

        model.addAttribute("accountName", "Banco");

        return "banco/opt-registry/detail";
    }

    @PostMapping("/create")
    public String create(
            @RequestParam String name,
            @RequestParam(required = false) String address,
            @RequestParam(required = false) String street,
            @RequestParam(required = false) String civic,
            @RequestParam(required = false) String cityProvince,
            @RequestParam(required = false) String taxCode,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String facilityCode,
            @RequestParam(required = false) Integer assistedCount,
            @RequestParam(required = false) String activityType,
            @RequestParam String username,
            @RequestParam String password,
            RedirectAttributes flash
    ) {

        try {

            Organization organization =
                    registration.register(
                            name,
                            profile(
                                    resolveAddress(address, street, civic),
                                    taxCode,
                                    city,
                                    facilityCode,
                                    assistedCount,
                                    activityType
                            ),
                            username,
                            password
                    );

            // Dopo il commit e fuori da ogni transazione: la geocodifica non blocca ne' invalida la registrazione.
            locations.refresh(organization.id(), organization.city(), organization.address(), cityProvince);
            operationalMunicipalities.initialize(organization.id());

            flash.addFlashAttribute(
                    "workflowSuccess",
                    "Organizzazione e account registrati."
            );

            return "redirect:" + BASE + "/"
                    + organization.id();

        } catch (IllegalArgumentException | DataIntegrityViolationException ex) {

            flash.addFlashAttribute(
                    "workflowError",
                    "Registrazione non riuscita: verifica i dati e le credenziali."
            );

            return "redirect:" + BASE;
        }
    }

    @PostMapping("/{id}/update")
    public String update(
            @PathVariable UUID id,
            @RequestParam long version,
            @RequestParam String name,
            @RequestParam(required = false) String address,
            @RequestParam(required = false) String street,
            @RequestParam(required = false) String civic,
            @RequestParam(required = false) String cityProvince,
            @RequestParam(required = false) String taxCode,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String facilityCode,
            @RequestParam(required = false) Integer assistedCount,
            @RequestParam(required = false) String activityType,
            RedirectAttributes flash
    ) {

        return action(id, flash, () -> {
            Organization updated = organizations.update(
                    id,
                    version,
                    name,
                    profile(
                            resolveAddress(address, street, civic),
                            taxCode,
                            city,
                            facilityCode,
                            assistedCount,
                            activityType
                    )
            );
            // Invariata -> posizione conservata; modificata -> ricalcolata. Mai bloccante.
            locations.refresh(updated.id(), updated.city(), updated.address(), cityProvince);
            operationalMunicipalities.initialize(updated.id());
        });
    }

    @PostMapping("/{id}/account/create")
    public String createAccount(
            @PathVariable UUID id,
            @RequestParam String username,
            @RequestParam String password,
            RedirectAttributes flash
    ) {

        return action(id, flash, () ->
                accounts.createAccount(
                        id,
                        username,
                        password
                )
        );
    }

    @PostMapping("/{id}/account/reset-password")
    public String resetPassword(
            @PathVariable UUID id,
            @RequestParam String newPassword,
            RedirectAttributes flash
    ) {

        return action(id, flash, () ->
                accounts.resetPassword(
                        id,
                        newPassword
                )
        );
    }

    @PostMapping("/{id}/account/disable")
    public String disableAccount(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "false")
            boolean confirmed,
            RedirectAttributes flash
    ) {

        return action(id, flash, () -> {

            if (!confirmed) {

                throw new IllegalArgumentException(
                        "Conferma obbligatoria"
                );
            }

            accounts.disableAccount(id);
        });
    }

    private String action(
            UUID id,
            RedirectAttributes flash,
            Runnable operation
    ) {

        try {

            operation.run();

            flash.addFlashAttribute(
                    "workflowSuccess",
                    "Operazione completata."
            );

        } catch (OptimisticLockingFailureException ex) {

            flash.addFlashAttribute("workflowError",
                    "Dati aggiornati da un altro utente. Ricarica e verifica prima di salvare.");

        } catch (IllegalArgumentException | DataIntegrityViolationException ex) {

            flash.addFlashAttribute(
                    "workflowError",
                    "Operazione non riuscita: verifica i dati inseriti."
            );
        }

        return "redirect:" + BASE + "/" + id;
    }

    /** Il modulo invia strada e civico separati; i client senza JavaScript possono ancora inviare "address". */
    private static String resolveAddress(String address, String street, String civic) {
        if (street != null || civic != null) return AddressParts.compose(street, civic);
        return address;
    }

    private OrganizationManagementService.ProfileData profile(
            String address,
            String taxCode,
            String city,
            String facilityCode,
            Integer assistedCount,
            String activityType
    ) {

        return new OrganizationManagementService.ProfileData(
                address,
                taxCode,
                city,
                facilityCode,
                assistedCount,
                activityType
        );
    }

    @ExceptionHandler(NoSuchElementException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public void notFound() {
    }
}