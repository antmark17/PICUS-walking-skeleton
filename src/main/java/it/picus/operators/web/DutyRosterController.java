package it.picus.operators.web;

import it.picus.operators.api.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class DutyRosterController {
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:mm");
    private final DutyRosterUseCases roster;

    public DutyRosterController(DutyRosterUseCases roster) {
        this.roster = roster;
    }

    @GetMapping("/operator/availability")
    public String mine(@RequestParam(required = false) String month, Model model) {
        var selected = parse(month);
        var periods = roster.mine(selected);
        model.addAttribute("calendar", DutyCalendar.of(selected, periods.stream().collect(Collectors.groupingBy(DutyPeriod::date,
                Collectors.mapping(p -> new DutyCalendar.Slot(range(p), ""), Collectors.toList())))));
        model.addAttribute("periods", periods);
        model.addAttribute("today", LocalDate.now(ZoneId.of("Europe/Rome")));
        model.addAttribute("accountName", "Operatore");
        return "operator/availability";
    }

    @GetMapping("/banco/operators/registry/availability")
    public String forBanco(@RequestParam(required = false) String month, @RequestParam(required = false) UUID operatorId,
            Model model) {
        var selected = parse(month);
        var entries = roster.forBanco(selected, Optional.ofNullable(operatorId));
        model.addAttribute("calendar", DutyCalendar.of(selected, entries.stream().collect(Collectors.groupingBy(e -> e.period().date(),
                Collectors.mapping(e -> new DutyCalendar.Slot(range(e.period()), e.operatorName()), Collectors.toList())))));
        model.addAttribute("operators", roster.internalOperators());
        model.addAttribute("operatorId", operatorId);
        model.addAttribute("accountName", "Banco");
        return "banco/operator-registry/availability";
    }

    @PostMapping("/operator/availability")
    public String add(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam @DateTimeFormat(pattern = "HH:mm") LocalTime start,
            @RequestParam @DateTimeFormat(pattern = "HH:mm") LocalTime end, RedirectAttributes flash) {
        return act(YearMonth.from(date), flash, "Reperibilità aggiunta.", () -> roster.add(date, start, end));
    }

    @PostMapping("/operator/availability/{id}")
    public String change(@PathVariable UUID id, @RequestParam long version,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam @DateTimeFormat(pattern = "HH:mm") LocalTime start,
            @RequestParam @DateTimeFormat(pattern = "HH:mm") LocalTime end, RedirectAttributes flash) {
        return act(YearMonth.from(date), flash, "Reperibilità aggiornata.", () -> roster.change(id, version, date, start, end));
    }

    @PostMapping("/operator/availability/{id}/remove")
    public String remove(@PathVariable UUID id, @RequestParam long version, @RequestParam String month, RedirectAttributes flash) {
        return act(parse(month), flash, "Reperibilità eliminata.", () -> roster.remove(id, version));
    }

    private static String act(YearMonth month, RedirectAttributes flash, String success, Runnable action) {
        try {
            action.run();
            flash.addFlashAttribute("workflowSuccess", success);
        } catch (DutyRosterException ex) {
            flash.addFlashAttribute("workflowError", ex.getMessage());
        } catch (OptimisticLockingFailureException ex) {
            flash.addFlashAttribute("workflowError", "Intervallo modificato: ricarica la pagina.");
        }
        return "redirect:/operator/availability?month=" + month;
    }

    private static YearMonth parse(String month) {
        try {
            if (month != null && !month.isBlank()) return YearMonth.parse(month);
        } catch (DateTimeParseException ignored) {
            // Parametro non valido: si mostra il mese corrente.
        }
        return YearMonth.now(ZoneId.of("Europe/Rome"));
    }

    private static String range(DutyPeriod period) {
        return HOUR.format(period.start()) + "–" + HOUR.format(period.end());
    }
}
