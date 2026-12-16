package it.picus.communications.domain;

import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static it.picus.communications.api.CommunicationModels.AttachmentUpload;
import static org.junit.jupiter.api.Assertions.*;

class AttachmentPolicyTest {
    private static AttachmentUpload file(String name, String content) {
        return new AttachmentUpload(name, content.getBytes(StandardCharsets.UTF_8));
    }
    @Test void acceptsPdfAndUtf8Text() {
        assertEquals(2, AttachmentPolicy.validate(List.of(file("avviso.pdf", "%PDF-1.7\n"), file("avviso.txt", "Scadenza"))).size());
    }
    @Test void rejectsPathTraversalAndHeaderInjection() {
        assertThrows(IllegalArgumentException.class, () -> AttachmentPolicy.validate(List.of(file("../avviso.pdf", "%PDF-1.7"))));
        assertThrows(IllegalArgumentException.class, () -> AttachmentPolicy.validate(List.of(file("bad\r\n.pdf", "%PDF-1.7"))));
        assertThrows(IllegalArgumentException.class, () -> AttachmentPolicy.validate(List.of(file("C:\\test.pdf", "%PDF-1.7"))));
    }
    @Test void rejectsUnapprovedExtensionAndForgedPdf() {
        assertThrows(IllegalArgumentException.class, () -> AttachmentPolicy.validate(List.of(file("script.html", "<script>"))));
        assertThrows(IllegalArgumentException.class, () -> AttachmentPolicy.validate(List.of(file("avviso.pdf", "not pdf"))));
        assertThrows(IllegalArgumentException.class, () -> AttachmentPolicy.validate(List.of(new AttachmentUpload("bad.txt", new byte[]{(byte) 0xff}))));
    }
    @Test void rejectsEmptyOversizedAndExcessiveFileCount() {
        assertThrows(IllegalArgumentException.class, () -> AttachmentPolicy.validate(List.of(file("empty.txt", ""))));
        assertThrows(IllegalArgumentException.class, () -> AttachmentPolicy.validate(List.of(new AttachmentUpload("big.txt", new byte[AttachmentPolicy.MAX_BYTES + 1]))));
        assertThrows(IllegalArgumentException.class, () -> AttachmentPolicy.validate(java.util.Collections.nCopies(6, file("a.txt", "x"))));
    }
    @Test void rejectsExcessiveCombinedSize() {
        byte[] pdf = new byte[AttachmentPolicy.MAX_BYTES];
        System.arraycopy("%PDF-".getBytes(StandardCharsets.US_ASCII), 0, pdf, 0, 5);
        var f = new AttachmentUpload("large.pdf", pdf);
        assertThrows(IllegalArgumentException.class, () -> AttachmentPolicy.validate(java.util.Collections.nCopies(4, f)));
    }
    @Test void uploadBytesAreDefensivelyCopied() {
        byte[] bytes = {65}; var file = new AttachmentUpload("a.txt", bytes);
        bytes[0] = 66; file.bytes()[0] = 67;
        assertArrayEquals(new byte[]{65}, file.bytes());
    }
}
