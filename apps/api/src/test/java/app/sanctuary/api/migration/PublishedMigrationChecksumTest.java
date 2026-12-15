package app.sanctuary.api.migration;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PublishedMigrationChecksumTest {
    @Test void everyProductionMigrationRemainsByteCompatible() throws Exception {
        var loader = getClass().getClassLoader();
        for (int version = 28; version <= 33; version++) {
            // Retired feature migrations must never be brought back to fresh/PROD databases.
            assertNull(loader.getResource("db/migration/" + switch(version) {
                case 28 -> "V28__learning_library.sql"; case 29 -> "V29__learning_starter_drafts.sql";
                case 30 -> "V30__learning_progress_reporting.sql"; case 31 -> "V31__learning_admin_search_indexes.sql";
                case 32 -> "V32__learning_start_requests.sql"; default -> "V33__learning_initial_curriculum_drafts.sql";
            }));
        }
        for (String environment : new String[]{"prod"}) {
            var history = new ObjectMapper().readTree(loader.getResourceAsStream("migration-audit/" + environment + "-history.json"));
            for (var migration : history) {
                String path = "db/migration/" + migration.get("script").asText();
                try (var stream = loader.getResourceAsStream(path)) {
                    assertNotNull(stream, "Previously deployed migration missing: " + path);
                    var crc = new CRC32();
                    new String(stream.readAllBytes(), StandardCharsets.UTF_8).replace("\uFEFF", "")
                        .lines().forEach(line -> crc.update(line.getBytes(StandardCharsets.UTF_8)));
                    assertEquals(migration.get("checksum").asInt(), (int)crc.getValue(), environment + ": " + path);
                }
            }
        }
    }
}
