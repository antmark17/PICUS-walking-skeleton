package it.picus.reporting.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Original documents, distinct from the optional guided V34 reporting flow. */
public interface QuarterlyDocumentUseCases {
    record Receipt(UUID id, UUID operatorId, String operatorName, int year, int quarter,
                   String filename, long size, String sha256, Instant receivedAt) {}
    record Download(String filename, byte[] bytes) {
        public Download { bytes = bytes.clone(); }
        @Override public byte[] bytes() { return bytes.clone(); }
    }
    Receipt submit(int year, int quarter, String filename, byte[] bytes, boolean confirmed);
    List<Receipt> listMine();
    List<Receipt> listReceived(Integer year, Integer quarter, UUID operatorId);
    Receipt detail(UUID id);
    Download download(UUID id);
}
