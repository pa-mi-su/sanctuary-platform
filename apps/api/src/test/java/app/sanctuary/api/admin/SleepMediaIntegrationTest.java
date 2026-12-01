package app.sanctuary.api.admin;

import app.sanctuary.api.content.sleep.SleepMedia;
import app.sanctuary.api.content.web.SleepStoryController;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ADMIN_TEST_DB_URL", matches="jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/.*")
class SleepMediaIntegrationTest {
    static JdbcTemplate db;
    SleepMedia media; String actor;
    @BeforeAll static void setupDatabase() {
        var source=new DriverManagerDataSource(System.getenv("ADMIN_TEST_DB_URL"),"sanctuary_test","sanctuary_test");
        Flyway.configure().dataSource(source).load().migrate();db=new JdbcTemplate(source);
    }
    @BeforeEach void setup() { media=new SleepMedia(db,"https://example.org");actor="media-test-"+UUID.randomUUID(); }
    @AfterEach void cleanup() {
        db.update("DELETE FROM sleep_stories WHERE id=?",actor);
        db.update("DELETE FROM sleep_media_tickets WHERE subject=?",actor);
        db.update("DELETE FROM sleep_media_assets WHERE created_by=?",actor);
    }
    String ticket(String url) { return url.substring(url.lastIndexOf('/')+1); }
    UUID audio() {
        byte[] bytes=new byte[2048];bytes[0]='I';bytes[1]='D';bytes[2]='3';
        return UUID.fromString((String)media.upload(actor,"audio",new MockMultipartFile("file","narration.mp3","audio/mpeg",bytes)).get("id"));
    }
    @Test void allSixUniqueBundledCoversArePrivateAndReadableWithAnIssuedCredential() {
        var hashes=new HashSet<Integer>();
        for(String key:SleepMedia.COVERS) {
            var result=media.read(ticket(media.url("cover:"+key,actor)),null);
            assertEquals(200,result.getStatusCode().value());assertEquals("image/jpeg",result.getHeaders().getContentType().toString());
            assertTrue(result.getBody().length>10000);hashes.add(Arrays.hashCode(result.getBody()));
            assertTrue(result.getHeaders().getCacheControl().contains("no-store"));
        }
        assertEquals(6,hashes.size());
        assertThrows(ResponseStatusException.class,()->media.read("invalid",null));
    }
    @Test void privateAudioSupportsSeekingAndExpiresWithoutExposingAStablePublicUrl() throws Exception {
        UUID id=audio();String credential=ticket(media.url("audio:"+id,actor));
        var streaming=media.stream(credential,"bytes=10-19");
        var out=new java.io.ByteArrayOutputStream();streaming.getBody().writeTo(out);
        assertEquals(10,out.size());assertEquals("bytes 10-19/2048",streaming.getHeaders().getFirst("Content-Range"));
        var range=media.read(credential,"bytes=10-19");
        assertEquals(206,range.getStatusCode().value());assertEquals("bytes 10-19/2048",range.getHeaders().getFirst("Content-Range"));assertEquals(10,range.getBody().length);
        assertEquals(20,media.read(credential,"bytes=-20").getBody().length);
        assertEquals(416,media.read(credential,"bytes=9999-").getStatusCode().value());
        assertEquals(416,media.read(credential,"bytes=0-1,4-8").getStatusCode().value());
        db.update("UPDATE sleep_media_tickets SET expires_at=now()-interval '1 minute' WHERE subject=?",actor);
        assertEquals(401,assertThrows(ResponseStatusException.class,()->media.read(credential,null)).getStatusCode().value());
    }
    @Test void uploadRejectsNonAudioAndHandlesPngCoverPixels() throws Exception {
        assertThrows(ResponseStatusException.class,()->media.upload(actor,"audio",new MockMultipartFile("file","fake.mp3","audio/mpeg","not audio".getBytes())));
        var image=new java.awt.image.BufferedImage(12,12,java.awt.image.BufferedImage.TYPE_INT_ARGB);
        var out=new java.io.ByteArrayOutputStream();javax.imageio.ImageIO.write(image,"png",out);
        var uploaded=media.upload(actor,"cover",new MockMultipartFile("file","cover.png","image/png",out.toByteArray()));
        var read=media.read(ticket(media.url("cover:"+uploaded.get("coverKey"),actor)),null);
        assertEquals("image/png",read.getHeaders().getContentType().toString());
    }
    @Test void adminCanCreateEditArchiveAndRestoreWithoutAnotherAppRelease() {
        var admin=new AdminContentService(db,new ObjectMapper().findAndRegisterModules());
        var values=new LinkedHashMap<String,Object>();
        values.put("id",actor);values.put("slug",actor);values.put("title_en","Custom recording");values.put("transcript_en","A complete original script");values.put("description_en","An editable description");values.put("cover_key","garden-v1");values.put("status","coming_soon");
        var created=admin.save(actor,"sleep-stories","",new AdminContentService.Save(values,"","Create recording"),true);
        var catalog=new SleepStoryController(db,media);
        var item=catalog.detail(actor,"en");assertEquals("A complete original script",item.transcript());assertEquals("",item.audioUrl());
        @SuppressWarnings("unchecked") var edited=new LinkedHashMap<>((Map<String,Object>)created.get("values"));
        edited.put("audio_media_id",audio());edited.put("status","published");
        var published=admin.save(actor,"sleep-stories",actor,new AdminContentService.Save(edited,(String)created.get("version"),"Publish recording"),false);
        assertEquals("",catalog.preview(actor,"en").audioUrl());
        assertEquals("",catalog.preview(actor,"en").transcript());
        String access=ticket(catalog.detail(actor,"en").audioUrl());assertEquals(200,media.read(access,null).getStatusCode().value());
        edited.put("status","archived");
        var archived=admin.save(actor,"sleep-stories",actor,new AdminContentService.Save(edited,(String)published.get("version"),"Archive recording"),false);
        assertThrows(ResponseStatusException.class,()->catalog.detail(actor,"en"));assertThrows(ResponseStatusException.class,()->catalog.preview(actor,"en"));assertThrows(ResponseStatusException.class,()->media.read(access,null));
        edited.put("status","published");
        admin.save(actor,"sleep-stories",actor,new AdminContentService.Save(edited,(String)archived.get("version"),"Restore recording"),false);
        assertEquals("published",catalog.detail(actor,"en").availability());
        assertEquals(4,db.queryForObject("SELECT count(*) FROM admin_content_audit WHERE record_id=? AND entity='sleep-stories'",Integer.class,actor));
    }
}
