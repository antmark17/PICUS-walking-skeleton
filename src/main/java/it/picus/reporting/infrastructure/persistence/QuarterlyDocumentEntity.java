package it.picus.reporting.infrastructure.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "quarterly_documents", uniqueConstraints = @UniqueConstraint(
        name = "uk_quarterly_document_period", columnNames = {"operator_id", "report_year", "report_quarter"}))
public class QuarterlyDocumentEntity {
    @Id UUID id;
    @Column(name = "operator_id", nullable = false, updatable = false) UUID operatorId;
    @Column(nullable = false, updatable = false, length = 520) String operatorName;
    @Column(name = "report_year", nullable = false, updatable = false) int reportYear;
    @Column(name = "report_quarter", nullable = false, updatable = false) int reportQuarter;
    @Column(nullable = false, updatable = false, length = 150) String filename;
    @Column(name = "file_size", nullable = false, updatable = false) long fileSize;
    @Column(nullable = false, updatable = false, length = 64) String sha256;
    @Column(nullable = false, updatable = false) Instant receivedAt;
    @Lob @Basic(fetch = FetchType.LAZY) @Column(nullable = false, updatable = false) byte[] payload;
    protected QuarterlyDocumentEntity() {}
}
