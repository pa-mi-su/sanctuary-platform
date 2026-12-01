package app.sanctuary.api.admin;

import app.sanctuary.api.content.web.SleepStoryController;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ADMIN_TEST_DB_URL", matches="jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/.*")
class SleepStoryIntegrationTest {
    static JdbcTemplate db;
    AdminContentService admin;
    SleepStoryController publicCatalog;
    String id;
    @BeforeAll static void migrate() {
        var source = new DriverManagerDataSource(System.getenv("ADMIN_TEST_DB_URL"), "sanctuary_test", "sanctuary_test");
        Flyway.configure().dataSource(source).load().migrate();
        db = new JdbcTemplate(source);
    }
    @BeforeEach void setup() {
        id = "sleep-test-" + UUID.randomUUID();
        admin = new AdminContentService(db, new ObjectMapper().findAndRegisterModules());
        publicCatalog = new SleepStoryController(db);
    }
    @AfterEach void cleanup() { db.update("DELETE FROM sleep_stories WHERE id = ?", id); db.update("DELETE FROM sleep_media_assets WHERE created_by=?",id); }

    @Test void draftCreatePublishLocalizeAndWithdrawRetainsAudit() {
        var values = new LinkedHashMap<String, Object>();
        values.put("id", id); values.put("slug", id); values.put("title_en", "Test bedtime story");
        var draft = admin.save("owner", "sleep-stories", "", new AdminContentService.Save(values, "", "Create draft story"), true);
        assertTrue(publicCatalog.list("en").stream().noneMatch(story -> story.id().equals(id)));
        @SuppressWarnings("unchecked") var edited = new LinkedHashMap<>((Map<String, Object>) draft.get("values"));
        edited.put("image_url", "https://example.com/cover.jpg");
        edited.put("audio_url", "https://example.com/narration.mp3");
        edited.put("cover_key", "garden-v1"); edited.put("transcript_en", "Original test transcript");
        UUID audio = UUID.randomUUID();
        db.update("INSERT INTO sleep_media_assets(id,kind,content_type,data,created_by) VALUES(?,'audio','audio/mpeg',?,?)",audio,new byte[]{73,68,51,0},id);
        edited.put("audio_media_id",audio);
        edited.put("status", "published"); edited.put("title_es", "Historia de prueba");
        var published = admin.save("owner", "sleep-stories", id,
            new AdminContentService.Save(edited, (String) draft.get("version"), "Publish ready story"), false);
        assertEquals("Historia de prueba", publicCatalog.list("es").stream().filter(story -> story.id().equals(id)).findFirst().orElseThrow().title());
        assertEquals("Test bedtime story", publicCatalog.list("pl").stream().filter(story -> story.id().equals(id)).findFirst().orElseThrow().title());
        assertTrue(publicCatalog.list("en").stream().filter(story -> story.id().equals(id)).findFirst().orElseThrow().audioUrl().contains("/sleep-media/"));
        edited.put("status", "draft");
        admin.save("owner", "sleep-stories", id,
            new AdminContentService.Save(edited, (String) published.get("version"), "Withdraw story"), false);
        assertTrue(publicCatalog.list("en").stream().noneMatch(story -> story.id().equals(id)));
        assertEquals(3, db.queryForObject("SELECT count(*) FROM admin_content_audit WHERE record_id = ?", Integer.class, id));
    }

    @Test void scriptureIsSeparatedAndRequiresReferenceAndTranslationBeforePublishing() {
        db.update("INSERT INTO sleep_stories(id,slug,title_en,kind,image_url,audio_url) VALUES(?,?,?,'scripture',?,?)",
            id,id,"Test Scripture","https://example.com/cover.jpg","https://example.com/audio.mp3");
        assertThrows(DataIntegrityViolationException.class, () -> db.update("UPDATE sleep_stories SET status='published' WHERE id=?", id));
        UUID audio = UUID.randomUUID();
        db.update("INSERT INTO sleep_media_assets(id,kind,content_type,data,created_by) VALUES(?,'audio','audio/mpeg',?,?)",audio,new byte[]{73,68,51,0},id);
        db.update("UPDATE sleep_stories SET status='published',cover_key='shepherd-v1',transcript_en='Test Scripture',audio_media_id=?,scripture_reference='Psalm 23',bible_translation='Approved test translation' WHERE id=?", audio,id);
        assertTrue(publicCatalog.list("en").stream().noneMatch(story -> story.id().equals(id)));
        var item = publicCatalog.list("en", "scripture").stream().filter(story -> story.id().equals(id)).findFirst().orElseThrow();
        assertEquals("scripture", item.kind()); assertEquals("Psalm 23", item.scriptureReference());
        assertEquals("Approved test translation", item.bibleTranslation());
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> publicCatalog.list("en", "invalid"));
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> publicCatalog.list("en", "story' OR 1=1--"));
    }

    @Test void cannotPublishWithoutMediaOrStoreUnsafeMedia() {
        assertThrows(DataIntegrityViolationException.class, () -> db.update(
            "INSERT INTO sleep_stories(id, slug, title_en, status) VALUES(?,?,?,'published')", id, id, "Not ready"));
        assertThrows(DataIntegrityViolationException.class, () -> db.update(
            "INSERT INTO sleep_stories(id, slug, title_en, audio_url) VALUES(?,?,?,?)", id, id, "Unsafe", "javascript:alert(1)"));
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> publicCatalog.list("xx;DROP TABLE sleep_stories"));
    }
}
