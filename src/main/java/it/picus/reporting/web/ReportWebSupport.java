package it.picus.reporting.web;

import it.picus.reporting.api.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import org.springframework.http.*;
import org.springframework.ui.Model;
import java.security.Principal;

final class ReportWebSupport {
    static final ZoneId ROME=ZoneId.of("Europe/Rome");
    static boolean editable(ReportDetailDto r){return r.summary().status()==ReportStatus.BOZZA||r.summary().status()==ReportStatus.DA_CORREGGERE;}
    static int year(){return LocalDate.now(ROME).getYear();}
    static int quarter(){return (LocalDate.now(ROME).getMonthValue()-1)/3+1;}
    static void account(Model model,Principal principal){model.addAttribute("accountName",principal==null?"Utente":principal.getName());}
    static ResponseEntity<byte[]> download(ExportedReport file){return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.contentType())).header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(file.filename(),StandardCharsets.UTF_8).build().toString()).body(file.content());}
}
