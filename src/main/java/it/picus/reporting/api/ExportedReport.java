package it.picus.reporting.api;

import java.util.Objects;

public record ExportedReport(
        String filename,
        String contentType,
        byte[] content
) {

    public ExportedReport {

        Objects.requireNonNull(filename, "filename");
        Objects.requireNonNull(contentType, "contentType");
        Objects.requireNonNull(content, "content");

        content = content.clone();
    }

    @Override
    public byte[] content() {
        return content.clone();
    }
}