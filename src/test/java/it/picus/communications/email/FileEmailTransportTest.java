package it.picus.communications.email;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;

class FileEmailTransportTest {

    @Test
    void writesTheMessageWithoutLookingUpTheMachineName(@TempDir Path directory) throws Exception {
        var transport = new EmailConfiguration().emailTransport(new MockEnvironment(), null, "file",
                directory.toString(), "no-reply@picus.example.test");

        transport.send("sede@demo.picus.test", "PICUS: prova", "Testo di prova");

        try (var files = Files.list(directory)) {
            var written = files.toList();
            assertEquals(1, written.size());
            String eml = Files.readString(written.get(0));
            // The Message-ID comes from the configured sender, so no host name resolution happens.
            assertTrue(eml.matches("(?s).*Message-ID: <[^>]*@picus\\.example\\.test>.*"), eml);
        }
    }
}
