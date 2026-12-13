package it.picus.communications.web;

import it.picus.communications.api.CommunicationUseCases;
import it.picus.communications.domain.AttachmentPolicy;
import it.picus.identity.api.ActorRole;
import it.picus.identity.api.CommunicationRecipientDirectory.Recipient;
import jakarta.servlet.http.HttpSession;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import static it.picus.communications.api.CommunicationModels.*;

@Controller
@RequestMapping("/banco/communications")
public class BancoCommunicationController {
    private static final String BASE = "/banco/communications";
    private static final String TICKET = BancoCommunicationController.class.getName() + ".preview";
    private final CommunicationUseCases communications;
    public BancoCommunicationController(CommunicationUseCases communications) { this.communications = communications; }

    @GetMapping public String index(Model model) {
        model.addAttribute("rows", communications.listSent());
        model.addAttribute("groups", communications.groups());
        model.addAttribute("accountName", "Banco");
        return "communications/banco-index";
    }
    @GetMapping("/groups") public String groups(Model model) {
        model.addAttribute("groups", communications.groups());
        model.addAttribute("accountName", "Banco");
        return "communications/groups";
    }
    @GetMapping("/groups/new") public String newGroup(@RequestParam ActorRole role, Model model) {
        return groupForm(model, role, null);
    }
    @GetMapping("/groups/{id}") public String editGroup(@PathVariable UUID id, Model model) {
        var group = communications.group(id);
        return groupForm(model, group.role(), group);
    }
    @PostMapping("/groups/create") public String createGroup(@RequestParam String name, @RequestParam ActorRole role,
            @RequestParam(required = false) Set<UUID> members, RedirectAttributes flash) {
        try {
            var group = communications.createGroup(name, role, members == null ? Set.of() : members);
            flash.addFlashAttribute("workflowSuccess", "Gruppo creato.");
            return "redirect:" + BASE + "/groups/" + group.id();
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("workflowError", "Gruppo non valido: controlla nome e membri.");
            flash.addAttribute("role", role);
            return "redirect:" + BASE + "/groups/new";
        }
    }
    @PostMapping("/groups/{id}/update") public String updateGroup(@PathVariable UUID id, @RequestParam long version,
            @RequestParam String name, @RequestParam(required = false) Set<UUID> members, RedirectAttributes flash) {
        try {
            communications.updateGroup(id, version, name, members == null ? Set.of() : members);
            flash.addFlashAttribute("workflowSuccess", "Gruppo aggiornato.");
        } catch (OptimisticLockingFailureException ex) {
            flash.addFlashAttribute("workflowError", "Gruppo modificato: controlla la versione aggiornata.");
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("workflowError", "Gruppo non valido: controlla nome e membri.");
        }
        return "redirect:" + BASE + "/groups/" + id;
    }
    private String groupForm(Model model, ActorRole role, Group group) {
        var candidates = communications.candidates(role);
        var selected = group == null ? Set.<UUID>of() : group.members();
        var eligible = candidates.stream().map(Recipient::id).collect(Collectors.toSet());
        model.addAttribute("group", group);
        model.addAttribute("role", role);
        model.addAttribute("candidates", candidates);
        model.addAttribute("selected", selected);
        model.addAttribute("unavailable", selected.stream().filter(id -> !eligible.contains(id)).sorted().toList());
        model.addAttribute("formAction", group == null ? BASE + "/groups/create" : BASE + "/groups/" + group.id() + "/update");
        model.addAttribute("accountName", "Banco");
        return "communications/group-form";
    }
    @PostMapping("/preview") public String preview(@RequestParam ActorRole role,
            @RequestParam(required = false) UUID groupId, HttpSession session, Model model, RedirectAttributes flash) {
        session.removeAttribute(TICKET);
        try {
            var preview = communications.preview(new Selection(role, groupId));
            session.setAttribute(TICKET, preview);
            return compose(model, preview, "", "", null);
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("workflowError", "Selezione destinatari non valida.");
            return "redirect:" + BASE;
        }
    }
    @PostMapping(value = "/send", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public String send(@RequestParam UUID token, @RequestParam String subject, @RequestParam String body,
            @RequestParam(required = false) List<MultipartFile> attachments,
            HttpSession session, Model model, RedirectAttributes flash) {
        if (!(session.getAttribute(TICKET) instanceof Preview preview) || !preview.token().equals(token)) {
            flash.addFlashAttribute("workflowError", "Anteprima non disponibile: seleziona nuovamente i destinatari.");
            return "redirect:" + BASE;
        }
        try {
            UUID id = communications.send(preview, subject, body, readFiles(attachments));
            session.removeAttribute(TICKET);
            flash.addFlashAttribute("workflowSuccess", "Comunicazione inviata.");
            return "redirect:" + BASE + "/" + id;
        } catch (OptimisticLockingFailureException | DataIntegrityViolationException ex) {
            session.removeAttribute(TICKET);
            flash.addFlashAttribute("workflowError", "Destinatari modificati, anteprima scaduta o invio gia registrato. Ripeti la selezione.");
            return "redirect:" + BASE;
        } catch (IllegalArgumentException | IOException ex) {
            return compose(model, preview, subject, body,
                    "Controlla oggetto, contenuto e allegati. Seleziona nuovamente i file prima di salvare.");
        }
    }
    private static List<AttachmentUpload> readFiles(List<MultipartFile> attachments) throws IOException {
        if (attachments == null) return List.of();
        var result = new ArrayList<AttachmentUpload>();
        long total = 0;
        for (var file : attachments) {
            if (file.isEmpty() && (file.getOriginalFilename() == null || file.getOriginalFilename().isBlank())) continue;
            total += file.getSize();
            if (result.size() >= AttachmentPolicy.MAX_FILES || file.getSize() > AttachmentPolicy.MAX_BYTES
                    || total > AttachmentPolicy.MAX_TOTAL_BYTES) throw new IllegalArgumentException("Allegati troppo grandi");
            result.add(new AttachmentUpload(file.getOriginalFilename(), file.getBytes()));
        }
        return result;
    }
    private static String compose(Model model, Preview preview, String subject, String body, String error) {
        model.addAttribute("preview", preview);
        model.addAttribute("subject", subject);
        model.addAttribute("body", body);
        model.addAttribute("workflowError", error);
        model.addAttribute("accountName", "Banco");
        return "communications/compose";
    }
    @ExceptionHandler(NoSuchElementException.class) @ResponseStatus(HttpStatus.NOT_FOUND) public void missing() {}
    @ExceptionHandler(IllegalArgumentException.class) @ResponseStatus(HttpStatus.BAD_REQUEST) public void invalid() {}
}
