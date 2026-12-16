package it.picus.communications.web;

import it.picus.communications.api.EmailPreferencesUseCases;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class EmailSettingsController {
    private final EmailPreferencesUseCases preferences;

    public EmailSettingsController(EmailPreferencesUseCases preferences) {
        this.preferences = preferences;
    }

    @GetMapping({"/opt/notifications", "/operator/notifications"})
    public String settings(HttpServletRequest request, Model model) {
        boolean opt = isOpt(request);
        model.addAttribute("settings", preferences.mine());
        model.addAttribute("area", opt ? "OPT" : "OPERATORE");
        model.addAttribute("base", opt ? "/opt/notifications" : "/operator/notifications");
        return "notifications/settings";
    }

    @PostMapping({"/opt/notifications/address", "/operator/notifications/address"})
    public String address(@RequestParam String address, HttpServletRequest request, RedirectAttributes flash) {
        return act(request, flash, "Indirizzo registrato: conferma dal collegamento che ti abbiamo inviato.",
                () -> preferences.changeAddress(address));
    }

    @PostMapping({"/opt/notifications/resend", "/operator/notifications/resend"})
    public String resend(HttpServletRequest request, RedirectAttributes flash) {
        return act(request, flash, "Collegamento di conferma inviato di nuovo.", preferences::resendVerification);
    }

    @PostMapping({"/opt/notifications/preferences", "/operator/notifications/preferences"})
    public String choose(@RequestParam(defaultValue = "false") boolean communications,
            @RequestParam(defaultValue = "false") boolean proposals, HttpServletRequest request, RedirectAttributes flash) {
        return act(request, flash, "Preferenze salvate.", () -> preferences.changePreferences(communications, proposals));
    }

    @PostMapping({"/opt/notifications/remove", "/operator/notifications/remove"})
    public String remove(HttpServletRequest request, RedirectAttributes flash) {
        return act(request, flash, "Indirizzo rimosso: non riceverai più email.", preferences::removeAddress);
    }

    /** Il collegamento apre solo una pagina: la conferma e un'azione esplicita, protetta da CSRF. */
    @GetMapping("/notifications/verify")
    public String verifyPage(@RequestParam(defaultValue = "") String token, Model model) {
        model.addAttribute("token", token);
        return "notifications/verify";
    }

    @PostMapping("/notifications/verify")
    public String verify(@RequestParam String token, Model model) {
        model.addAttribute("outcome", preferences.confirm(token));
        return "notifications/verify";
    }

    private static String act(HttpServletRequest request, RedirectAttributes flash, String success, Runnable action) {
        try {
            action.run();
            flash.addFlashAttribute("workflowSuccess", success);
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("workflowError", ex.getMessage());
        }
        return "redirect:" + (isOpt(request) ? "/opt" : "/operator") + "/notifications";
    }

    private static boolean isOpt(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length()).startsWith("/opt/");
    }
}
