package it.picus.reporting.application;

import it.picus.PicusApplication;
import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.operators.api.DemoOperatorIds;
import it.picus.reporting.api.QuarterlyDocumentUseCases;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class QuarterlyDocumentRestartTest {
    @TempDir Path directory;
    @Test void originalDocumentSurvivesRestartAndRevocation() throws Exception {
        String url = "jdbc:h2:file:" + directory.resolve("ren-restart").toAbsolutePath().toString().replace('\\', '/') + ";DB_CLOSE_ON_EXIT=FALSE";
        byte[] bytes;
        try (var doc = new PDDocument(); var out = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage()); doc.save(out); bytes = out.toByteArray();
        }
        QuarterlyDocumentUseCases.Receipt receipt;
        try (var first = start(url)) {
            try {
                authenticate(first, "operator_internal");
                receipt = first.getBean(QuarterlyDocumentUseCases.class).submit(2025, 4, "scheda.pdf", bytes, true);
                first.getBean(OperatorAccountService.class).disable(DemoOperatorIds.INTERNAL);
            } finally { SecurityContextHolder.clearContext(); }
        }
        try (var second = start(url)) {
            try {
                assertFalse(second.getBean(OperatorAccountService.class).findByOperatorId(DemoOperatorIds.INTERNAL).orElseThrow().enabled());
                authenticate(second, "banco");
                var service = second.getBean(QuarterlyDocumentUseCases.class);
                assertEquals(receipt, service.detail(receipt.id()));
                assertArrayEquals(bytes, service.download(receipt.id()).bytes());
            } finally { SecurityContextHolder.clearContext(); }
        }
    }
    private static void authenticate(ConfigurableApplicationContext context, String username) {
        var principal = context.getBean(UserDetailsService.class).loadUserByUsername(username);
        assertTrue(principal.isEnabled());
        var security = SecurityContextHolder.createEmptyContext();
        security.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        SecurityContextHolder.setContext(security);
    }
    private static ConfigurableApplicationContext start(String url) {
        return new SpringApplicationBuilder(PicusApplication.class).web(WebApplicationType.SERVLET).run(
                "--spring.profiles.active=demo", "--spring.datasource.url=" + url, "--spring.datasource.username=sa",
                "--spring.datasource.password=", "--spring.jpa.hibernate.ddl-auto=update", "--spring.jpa.open-in-view=false",
                "--PICUS_DEMO_PASSWORD=password-sintetica-ren-restart", "--server.port=0");
    }
}
