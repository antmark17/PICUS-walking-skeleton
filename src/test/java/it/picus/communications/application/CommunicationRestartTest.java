package it.picus.communications.application;

import it.picus.PicusApplication;
import it.picus.communications.api.CommunicationUseCases;
import it.picus.identity.api.ActorRole;
import it.picus.identity.infrastructure.DemoUserDetailsService;
import it.picus.identity.infrastructure.persistence.OptAccountService;
import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import static it.picus.communications.api.CommunicationModels.*;
import static org.junit.jupiter.api.Assertions.*;

class CommunicationRestartTest {
    @TempDir Path temp;
    @Test void messagesGroupsRecipientsAndAttachmentsSurviveRestart() {
        String db = "jdbc:h2:file:" + temp.resolve("communications").toAbsolutePath().toString().replace('\\', '/') + ";DB_CLOSE_ON_EXIT=FALSE";
        UUID opt = UUID.randomUUID(); String username = "opt_" + opt.toString().replace("-", "");
        UUID message; UUID groupId; UUID attachmentId;
        byte[] bytes = "Promemoria".getBytes(StandardCharsets.UTF_8);
        try (var context = start(db)) {
            context.getBean(OrganizationRepository.class).create(new Organization(opt, "OPT restart"));
            context.getBean(OptAccountService.class).create(opt, username, "password-sintetica-restart");
            authenticate(context, "banco");
            var service = context.getBean(CommunicationUseCases.class);
            var group = service.createGroup("Gruppo persistente", ActorRole.OPT, Set.of(opt)); groupId = group.id();
            var preview = service.preview(new Selection(ActorRole.OPT, groupId));
            message = service.send(preview, "Promemoria persistente", "Test", List.of(new AttachmentUpload("avviso.txt", bytes)));
            attachmentId = service.detail(message).attachments().getFirst().id();
        } finally { SecurityContextHolder.clearContext(); }
        try (var context = start(db)) {
            authenticate(context, "banco");
            var service = context.getBean(CommunicationUseCases.class);
            assertEquals(Set.of(opt), service.group(groupId).members());
            assertEquals(opt, service.detail(message).recipients().getFirst().id());
            authenticate(context, username);
            assertTrue(service.listMine().stream().anyMatch(r -> r.id().equals(message)));
            assertEquals("Promemoria persistente", service.detail(message).summary().subject());
            assertArrayEquals(bytes, service.download(message, attachmentId).bytes());
        } finally { SecurityContextHolder.clearContext(); }
    }
    private static void authenticate(ConfigurableApplicationContext context, String username) {
        var principal = context.getBean(DemoUserDetailsService.class).loadUserByUsername(username);
        var security = SecurityContextHolder.createEmptyContext();
        security.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        SecurityContextHolder.setContext(security);
    }
    private static ConfigurableApplicationContext start(String db) {
        return new SpringApplicationBuilder(PicusApplication.class).web(WebApplicationType.SERVLET).run(
                "--spring.profiles.active=demo", "--spring.datasource.url=" + db, "--spring.datasource.username=sa",
                "--spring.datasource.password=", "--spring.jpa.hibernate.ddl-auto=update", "--spring.jpa.open-in-view=false",
                "--PICUS_DEMO_PASSWORD=password-sintetica-restart", "--server.port=0");
    }
}
