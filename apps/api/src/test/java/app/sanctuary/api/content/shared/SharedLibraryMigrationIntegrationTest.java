package app.sanctuary.api.content.shared;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import app.sanctuary.api.admin.AdminAuthService;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ADMIN_TEST_DB_URL",matches="jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/.*")
class SharedLibraryMigrationIntegrationTest {
    static JdbcTemplate db;
    @BeforeAll static void database() {
        var source=new DriverManagerDataSource(System.getenv("ADMIN_TEST_DB_URL"),"sanctuary_test","sanctuary_test");Flyway.configure().dataSource(source).load().migrate();db=new JdbcTemplate(source);
    }
    @Test void initializationPreservesAllRowsAndAudioAndCannotOverwriteExistingSharedLibrary() {
        String id="shared-copy-"+UUID.randomUUID();UUID audio=UUID.randomUUID();byte[] bytes={'I','D','3',1,2,3,4};
        db.update("INSERT INTO sleep_media_assets(id,kind,content_type,data,created_by) VALUES(?,'audio','audio/mpeg',?,'shared-copy-test')",audio,bytes);
        db.update("INSERT INTO sleep_stories(id,slug,title_en,cover_key,audio_media_id,transcript_en,status) VALUES(?,?,?,'garden-v1',?,'Preserved transcript','published')",id,id,"Preserved story",audio);
        try {
            var objects=mock(SharedContentObjects.class);Map<String,SharedContentObjects.ObjectData> storage=new ConcurrentHashMap<>();
            when(objects.configured()).thenReturn(true);when(objects.active()).thenReturn(false);
            when(objects.get(anyString())).thenAnswer(a->storage.get(a.getArgument(0)));
            when(objects.mediaExists(any(),any())).thenAnswer(a->storage.containsKey(SharedContentObjects.mediaKey(a.getArgument(0),a.getArgument(1))));
            doAnswer(a->{String key=a.getArgument(0);if(storage.containsKey(key))throw new SharedContentObjects.Conflict();storage.put(key,new SharedContentObjects.ObjectData(a.getArgument(1),UUID.randomUUID().toString(),a.getArgument(2)));return null;}).when(objects).put(anyString(),any(byte[].class),anyString(),isNull());
            var library=new SharedSleepLibrary(objects,new ObjectMapper());var auth=mock(AdminAuthService.class);when(auth.authenticate("fixture")).thenReturn("owner");
            var controller=new SharedLibraryController(library,objects,db,auth);
            var before=db.queryForList("SELECT * FROM sleep_stories ORDER BY id");
            assertThrows(RuntimeException.class,()->controller.initialize("fixture",Map.of()));
            controller.initialize("fixture",Map.of("confirmation","COPY EXISTING CONTENT"));
            assertEquals(before,db.queryForList("SELECT * FROM sleep_stories ORDER BY id"));
            assertArrayEquals(bytes,db.queryForObject("SELECT data FROM sleep_media_assets WHERE id=?",byte[].class,audio));
            assertArrayEquals(bytes,storage.get(SharedContentObjects.mediaKey(audio,"audio")).bytes());
            assertEquals(before.size(),library.status().get("entries"));
            assertEquals(SharedLibraryStartupGuard.fingerprint(db),library.sourceFingerprint());
            when(objects.active()).thenReturn(true);
            new SharedLibraryStartupGuard(library,db,true).verify();
            var story=library.live().stream().filter(v->v.get("id").equals(id)).findFirst().orElseThrow();
            assertEquals("Preserved transcript",story.get("transcript_en"));assertEquals("published",story.get("status"));assertEquals(audio.toString(),story.get("audio_media_id"));assertTrue(story.get("cover_key").toString().startsWith("asset:"));
            assertThrows(RuntimeException.class,()->controller.initialize("fixture",Map.of("confirmation","COPY EXISTING CONTENT")));
            db.update("UPDATE sleep_stories SET title_en='Changed after copy' WHERE id=?",id);
            assertThrows(IllegalStateException.class,()->new SharedLibraryStartupGuard(library,db,true).verify());
        } finally {db.update("DELETE FROM sleep_stories WHERE id=?",id);db.update("DELETE FROM sleep_media_assets WHERE id=?",audio);}
    }
}
