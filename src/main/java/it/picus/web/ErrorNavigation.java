package it.picus.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

@Component
public class ErrorNavigation {
    private final HttpServletRequest request;

    public ErrorNavigation(HttpServletRequest request) { this.request = request; }

    public String home() {
        if (request.isUserInRole("BANCO")) return "/banco/dashboard";
        if (request.isUserInRole("OPT")) return "/opt/dashboard";
        if (request.isUserInRole("OPERATORE")) return "/operator/dashboard";
        return "/login";
    }
}
