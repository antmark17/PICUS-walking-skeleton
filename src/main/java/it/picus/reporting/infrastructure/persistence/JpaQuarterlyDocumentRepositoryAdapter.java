package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.api.QuarterlyDocumentUseCases.Receipt;
import it.picus.reporting.domain.DuplicateQuarterlyDocumentException;
import it.picus.reporting.domain.QuarterlyDocumentRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(readOnly = true)
public class JpaQuarterlyDocumentRepositoryAdapter implements QuarterlyDocumentRepository {
    private final SpringDataQuarterlyDocumentRepository repository;
    public JpaQuarterlyDocumentRepositoryAdapter(SpringDataQuarterlyDocumentRepository repository) { this.repository = repository; }
    @Override public boolean exists(UUID id, int year, int quarter) {
        return repository.existsByOperatorIdAndReportYearAndReportQuarter(id, year, quarter);
    }
    @Override @Transactional public void store(Receipt r, byte[] bytes) {
        var e = new QuarterlyDocumentEntity();
        e.id = r.id(); e.operatorId = r.operatorId(); e.operatorName = r.operatorName();
        e.reportYear = r.year(); e.reportQuarter = r.quarter(); e.filename = r.filename();
        e.fileSize = r.size(); e.sha256 = r.sha256(); e.receivedAt = r.receivedAt(); e.payload = bytes.clone();
        try { repository.saveAndFlush(e); }
        catch (DataIntegrityViolationException ex) { throw new DuplicateQuarterlyDocumentException(); }
    }
    @Override public Optional<Receipt> receipt(UUID id) { return repository.findHeader(id).map(this::map); }
    @Override public List<Receipt> mine(UUID id) { return repository.findMine(id).stream().map(this::map).toList(); }
    @Override public List<Receipt> received(Integer year, Integer quarter, UUID id) {
        return repository.findReceived().stream()
                .filter(h -> year == null || h.getReportYear() == year)
                .filter(h -> quarter == null || h.getReportQuarter() == quarter)
                .filter(h -> id == null || h.getOperatorId().equals(id)).map(this::map).toList();
    }
    @Override public Optional<byte[]> content(UUID id) { return repository.findContent(id).map(byte[]::clone); }
    private Receipt map(SpringDataQuarterlyDocumentRepository.Header h) {
        return new Receipt(h.getId(), h.getOperatorId(), h.getOperatorName(), h.getReportYear(), h.getReportQuarter(),
                h.getFilename(), h.getFileSize(), h.getSha256(), h.getReceivedAt());
    }
}
