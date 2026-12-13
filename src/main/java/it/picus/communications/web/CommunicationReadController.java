package it.picus.communications.web;

import it.picus.communications.api.CommunicationUseCases;
import it.picus.identity.api.ActorRole;
import it.picus.identity.api.CurrentActorProvider;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import java.nio.charset.StandardCharsets;
import java.util.NoSuchElementException;
import java.util.UUID;

@Controller
public class CommunicationReadController {
    private final CommunicationUseCases communications;
    private final CurrentActorProvider actors;
    public CommunicationReadController(CommunicationUseCases communications, CurrentActorProvider actors) {
        this.communications = communications; this.actors = actors;
    }
    @GetMapping({"/opt/communications", "/operator/communications"})
    public String inbox(Model model) {
        model.addAttribute("rows", communications.listMine());
        common(model);
        return "communications/inbox";
    }
    @GetMapping({"/banco/communications/{id}", "/opt/communications/{id}", "/operator/communications/{id}"})
    public String detail(@PathVariable UUID id, Model model) {
        model.addAttribute("detail", communications.detail(id));
        common(model);
        return "communications/detail";
    }
    @GetMapping({"/banco/communications/{id}/attachments/{attachmentId}",
            "/opt/communications/{id}/attachments/{attachmentId}", "/operator/communications/{id}/attachments/{attachmentId}"})
    public ResponseEntity<byte[]> download(@PathVariable UUID id, @PathVariable UUID attachmentId) {
        var file = communications.download(id, attachmentId);
        byte[] bytes = file.bytes();
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM).contentLength(bytes.length)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.filename(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff").body(bytes);
    }
    private void common(Model model) {
        var actor = actors.currentActor();
        model.addAttribute("area", actor.role().name());
        model.addAttribute("isBanco", actor.role() == ActorRole.BANCO);
        model.addAttribute("base", switch (actor.role()) {
            case BANCO -> "/banco/communications";
            case OPT -> "/opt/communications";
            case OPERATORE -> "/operator/communications";
        });
        model.addAttribute("accountName", actor.username());
    }
    @ExceptionHandler(NoSuchElementException.class) @ResponseStatus(HttpStatus.NOT_FOUND) public void missing() {}
}
