package it.picus.reporting.application;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.AuthenticatedActor;
import it.picus.identity.api.CommunicationRecipientDirectory;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.reporting.api.QuarterlyDocumentUseCases;
import it.picus.reporting.domain.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class QuarterlyDocumentService implements QuarterlyDocumentUseCases {
    private final QuarterlyDocumentRepository repository;
    private final CurrentActorProvider actors;
    private final CommunicationRecipientDirectory accounts;
    private final Clock clock;
    public QuarterlyDocumentService(QuarterlyDocumentRepository repository, CurrentActorProvider actors,
            CommunicationRecipientDirectory accounts, @Qualifier("reportingClock") Clock clock) {
        this.repository = repository; this.actors = actors; this.accounts = accounts; this.clock = clock;
    }
    @Override @Transactional public Receipt submit(int year, int quarter, String filename, byte[] bytes, boolean confirmed) {
        var owner = requireOperator(actor());
        var period = new ReportingPeriod(year, quarter);
        if (period.startDate().isAfter(LocalDate.now(clock.withZone(ZoneId.of("Europe/Rome"))))) {
            throw new IllegalArgumentException("Trimestre futuro");
        }
        if (!confirmed) throw new IllegalArgumentException("Conferma obbligatoria");
        if (bytes == null || bytes.length > QuarterlyDocumentPolicy.MAX_BYTES) throw new IllegalArgumentException("Documento non valido");
        byte[] original = bytes.clone();
        QuarterlyDocumentPolicy.validate(filename, original);
        if (repository.exists(owner.id(), year, quarter)) throw new DuplicateQuarterlyDocumentException();
        var r = new Receipt(UUID.randomUUID(), owner.id(), owner.displayName(), year, quarter, filename,
                original.length, digest(original), clock.instant().truncatedTo(ChronoUnit.MICROS));
        repository.store(r, original);
        return r;
    }
    @Override public List<Receipt> listMine() { return repository.mine(requireOperator(actor()).id()); }
    @Override public List<Receipt> listReceived(Integer year, Integer quarter, UUID operatorId) {
        if (actor().role() != ActorRole.BANCO) throw new AccessDeniedException("Consultazione riservata al Banco");
        if (year != null && (year < 1 || year > 9999) || quarter != null && (quarter < 1 || quarter > 4)) {
            throw new IllegalArgumentException("Periodo non valido");
        }
        return repository.received(year, quarter, operatorId);
    }
    @Override public Receipt detail(UUID id) {
        var a = actor();
        if (a.role() == ActorRole.BANCO) return receipt(id);
        var owner = requireOperator(a);
        return repository.receipt(id).filter(r -> r.operatorId().equals(owner.id()))
                .orElseThrow(() -> new NoSuchElementException("Documento non disponibile"));
    }
    @Override public Download download(UUID id) {
        var r = detail(id); // authorize metadata BEFORE fetching the binary
        byte[] bytes = repository.content(id).orElseThrow(() -> new NoSuchElementException("Documento non disponibile"));
        if (bytes.length != r.size() || !digest(bytes).equals(r.sha256())) {
            throw new IllegalStateException("Integrita documento non verificata");
        }
        return new Download(r.filename(), bytes);
    }
    private Receipt receipt(UUID id) { return repository.receipt(id).orElseThrow(() -> new NoSuchElementException("Documento non disponibile")); }
    private AuthenticatedActor actor() {
        var a = actors.currentActor();
        if (a == null) throw new AccessDeniedException("Attore non autenticato");
        return a;
    }
    private CommunicationRecipientDirectory.Recipient requireOperator(AuthenticatedActor a) {
        if (a.role() != ActorRole.OPERATORE) throw new AccessDeniedException("Operazione riservata agli operatori pagati dal Banco");
        return accounts.findEligible(ActorRole.OPERATORE, a.operatorId().orElseThrow())
                .filter(r -> r.username().equals(a.username()))
                .orElseThrow(() -> new AccessDeniedException("Account non autorizzato"));
    }
    private static String digest(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
}
