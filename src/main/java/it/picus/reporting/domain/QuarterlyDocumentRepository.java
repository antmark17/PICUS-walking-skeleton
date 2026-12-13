package it.picus.reporting.domain;

import it.picus.reporting.api.QuarterlyDocumentUseCases.Receipt;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QuarterlyDocumentRepository {
    boolean exists(UUID operatorId, int year, int quarter);
    void store(Receipt receipt, byte[] bytes);
    Optional<Receipt> receipt(UUID id);
    List<Receipt> mine(UUID operatorId);
    List<Receipt> received(Integer year, Integer quarter, UUID operatorId);
    Optional<byte[]> content(UUID id);
}
