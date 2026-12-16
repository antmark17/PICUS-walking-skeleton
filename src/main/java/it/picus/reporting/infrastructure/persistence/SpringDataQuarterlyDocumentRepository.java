package it.picus.reporting.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SpringDataQuarterlyDocumentRepository extends JpaRepository<QuarterlyDocumentEntity, UUID> {
    interface Header {
        UUID getId(); UUID getOperatorId(); String getOperatorName();
        int getReportYear(); int getReportQuarter(); String getFilename();
        long getFileSize(); String getSha256(); Instant getReceivedAt();
    }
    String HEADER = "select d.id as id, d.operatorId as operatorId, d.operatorName as operatorName, "
            + "d.reportYear as reportYear, d.reportQuarter as reportQuarter, d.filename as filename, "
            + "d.fileSize as fileSize, d.sha256 as sha256, d.receivedAt as receivedAt from QuarterlyDocumentEntity d ";
    boolean existsByOperatorIdAndReportYearAndReportQuarter(UUID operatorId, int reportYear, int reportQuarter);
    @Query(HEADER + "where d.id = :id") Optional<Header> findHeader(@Param("id") UUID id);
    @Query(HEADER + "where d.operatorId = :operatorId order by d.reportYear desc, d.reportQuarter desc, d.receivedAt desc, d.id")
    List<Header> findMine(@Param("operatorId") UUID operatorId);
    @Query(HEADER + "order by d.reportYear desc, d.reportQuarter desc, d.receivedAt desc, d.id")
    List<Header> findReceived();
    @Query("select d.payload from QuarterlyDocumentEntity d where d.id = :id") Optional<byte[]> findContent(@Param("id") UUID id);
}
