package it.picus.communications.domain;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.charset.CharacterCodingException;
import java.util.List;
import java.util.Locale;
import static it.picus.communications.api.CommunicationModels.AttachmentUpload;

/** Provisional local-demo limits, pending approval. This is not a malware scanner. */
public final class AttachmentPolicy {
    public static final int MAX_FILES = 5;
    public static final int MAX_BYTES = 5 * 1024 * 1024;
    public static final int MAX_TOTAL_BYTES = 15 * 1024 * 1024;
    private AttachmentPolicy() {}

    public static List<AttachmentUpload> validate(List<AttachmentUpload> files) {
        if (files == null || files.size() > MAX_FILES) throw invalid();
        long total = 0;
        for (var file : files) {
            if (file == null) throw invalid();
            String name = file.filename();
            if (name == null || name.length() > 120 || !name.matches("[A-Za-z0-9][A-Za-z0-9._ -]*")
                    || name.contains("..") || name.endsWith(" ")) throw invalid();
            byte[] data = file.bytes();
            total += data.length;
            if (data.length == 0 || data.length > MAX_BYTES || total > MAX_TOTAL_BYTES) throw invalid();
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".pdf")) {
                if (data.length < 5 || !new String(data, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) throw invalid();
            } else if (lower.endsWith(".txt")) {
                try {
                    var text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data));
                    for (int i = 0; i < text.length(); i++) {
                        char ch = text.charAt(i);
                        if (Character.isISOControl(ch) && ch != '\n' && ch != '\r' && ch != '\t') throw invalid();
                    }
                } catch (CharacterCodingException ex) { throw invalid(); }
            } else throw invalid();
        }
        return List.copyOf(files);
    }
    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Allegati non validi: PDF/TXT, nomi semplici, massimo 5 file, 5 MiB ciascuno e 15 MiB totali");
    }
}
