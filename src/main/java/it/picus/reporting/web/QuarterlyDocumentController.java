package it.picus.reporting.web;

import it.picus.reporting.api.QuarterlyDocumentUseCases;
import it.picus.reporting.domain.DuplicateQuarterlyDocumentException;
import it.picus.reporting.domain.QuarterlyDocumentPolicy;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import jakarta.servlet.http.HttpServletResponse;

@Controller
public class QuarterlyDocumentController {
    private static final String OP = "/operator/reports/documents";
    private static final String BANCO = "/banco/reports/documents";
    private final QuarterlyDocumentUseCases documents;
    public QuarterlyDocumentController(QuarterlyDocumentUseCases documents) { this.documents = documents; }
    @GetMapping(OP) public String mine(Model model, java.security.Principal principal, HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        model.addAttribute("rows", documents.listMine());
        model.addAttribute("currentYear", ReportWebSupport.year());
        model.addAttribute("currentQuarter", ReportWebSupport.quarter());
        ReportWebSupport.account(model, principal);
        return "operator/reports/documents";
    }
    @PostMapping(OP) public String submit(@RequestParam int year, @RequestParam int quarter,
            @RequestParam MultipartFile document, @RequestParam(defaultValue = "false") boolean confirmed,
            RedirectAttributes flash) {
        try {
            if (document.isEmpty() || document.getSize() > QuarterlyDocumentPolicy.MAX_BYTES) throw new IllegalArgumentException("Documento non valido");
            var receipt = documents.submit(year, quarter, document.getOriginalFilename(), document.getBytes(), confirmed);
            flash.addFlashAttribute("reportSuccess", "Documento ricevuto dal sistema. Ricevuta: " + receipt.id());
            return "redirect:" + OP + "/" + receipt.id();
        } catch (DuplicateQuarterlyDocumentException ex) {
            flash.addFlashAttribute("reportError", "Documento gia ricevuto per questo trimestre. Contatta il Banco per eventuali correzioni.");
        } catch (IllegalArgumentException | IOException ex) {
            flash.addFlashAttribute("reportError", "Controlla periodo, formato, dimensione e conferma. Nessun invio registrato.");
        }
        return "redirect:" + OP;
    }
    @GetMapping(BANCO) public String received(@RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer quarter, @RequestParam(required = false) UUID operatorId,
            Model model, java.security.Principal principal, HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        model.addAttribute("rows", documents.listReceived(year, quarter, operatorId));
        model.addAttribute("year", year); model.addAttribute("quarter", quarter); model.addAttribute("operatorId", operatorId);
        var operators = new java.util.LinkedHashMap<UUID, String>();
        documents.listReceived(null, null, null).forEach(r -> operators.putIfAbsent(r.operatorId(), r.operatorName()));
        model.addAttribute("operators", operators);
        ReportWebSupport.account(model, principal);
        return "banco/reports/documents";
    }
    @GetMapping({OP + "/{id}", BANCO + "/{id}"}) public String detail(@PathVariable UUID id, Model model,
            java.security.Principal principal, jakarta.servlet.http.HttpServletRequest request, HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        boolean banco = request.getServletPath().startsWith(BANCO) || request.getRequestURI().startsWith(request.getContextPath() + BANCO);
        model.addAttribute("receipt", documents.detail(id));
        model.addAttribute("base", banco ? BANCO : OP); model.addAttribute("area", banco ? "BANCO" : "OPERATORE");
        ReportWebSupport.account(model, principal);
        return "reporting/document-receipt";
    }
    @GetMapping({OP + "/{id}/download", BANCO + "/{id}/download"}) public ResponseEntity<byte[]> download(@PathVariable UUID id) {
        var file = documents.download(id); byte[] bytes = file.bytes();
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM).contentLength(bytes.length)
                .cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.filename(), StandardCharsets.UTF_8).build().toString())
                .body(bytes);
    }
    @ExceptionHandler(NoSuchElementException.class) @ResponseStatus(HttpStatus.NOT_FOUND) public void notFound() {}
    @ExceptionHandler(IllegalArgumentException.class) @ResponseStatus(HttpStatus.BAD_REQUEST) public void invalid() {}
}
