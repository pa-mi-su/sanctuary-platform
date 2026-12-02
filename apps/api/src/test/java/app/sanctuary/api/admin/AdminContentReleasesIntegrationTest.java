package app.sanctuary.api.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.util.*;
import java.io.*;
import java.util.zip.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.mock.web.MockMultipartFile;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ADMIN_TEST_DB_URL",matches="jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/.*")
class AdminContentReleasesIntegrationTest {
    static JdbcTemplate db; static TransactionTemplate tx;
    AdminContentService content; AdminContentReleases releases; ObjectMapper json;
    String id; UUID audio;
    @BeforeAll static void migrate() {
        var ds=new DriverManagerDataSource(System.getenv("ADMIN_TEST_DB_URL"),"sanctuary_test","sanctuary_test");
        Flyway.configure().dataSource(ds).load().migrate();db=new JdbcTemplate(ds);tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
    }
    @BeforeEach void setup() {
        json=new ObjectMapper().findAndRegisterModules();content=new AdminContentService(db,json);releases=new AdminContentReleases(db,json,content);id="release-test-"+UUID.randomUUID();audio=UUID.randomUUID();
        db.update("INSERT INTO sleep_media_assets(id,kind,content_type,data,created_by) VALUES(?,'audio','audio/mpeg',?,'release-test')",audio,new byte[]{'I','D','3',1,2,3});
        db.update("INSERT INTO sleep_stories(id,slug,title_en,kind,cover_key,audio_media_id,transcript_en,status) VALUES(?,?,?,'story','garden-v1',?,'A quiet prayer.','published')",id,id,"Release test",audio);
    }
    @AfterEach void cleanup() {
        db.update("DELETE FROM admin_content_releases WHERE created_by='release-test'");
        db.update("DELETE FROM sleep_stories WHERE id=?",id);
        db.update("DELETE FROM sleep_media_assets WHERE created_by='release-test'");
    }
    byte[] bundle() throws Exception {
        var file=tx.execute(status->releases.export(List.of(id),"Test collection"));
        try {return Files.readAllBytes(file.path());} finally {Files.delete(file.path());}
    }
    Map<String,Object> stage(byte[] bytes) {return tx.execute(s->releases.preview("release-test",new MockMultipartFile("file","release.zip","application/zip",bytes)));}
    UUID releaseId(Map<String,Object> r) {return UUID.fromString(r.get("id").toString());}
    @SuppressWarnings("unchecked") Map<String,Object> row() {return (Map<String,Object>)content.detail("sleep-stories",id).get("values");}
    @Test void exportIncludesPrivateMediaAndCreatesDraftThenRollbackArchivesIt() throws Exception {
        byte[] bytes=bundle();db.update("DELETE FROM sleep_stories WHERE id=?",id);db.update("DELETE FROM sleep_media_assets WHERE id=?",audio);
        var review=stage(bytes);UUID release=releaseId(review);
        assertEquals(2,review.get("mediaCount"));assertEquals(0,db.queryForObject("SELECT count(*) FROM sleep_stories WHERE id=?",Integer.class,id));
        tx.execute(s->releases.apply("release-test",release,"Reviewed target content"));
        assertEquals("draft",row().get("status"));assertEquals(audio,row().get("audio_media_id"));
        assertArrayEquals(new byte[]{'I','D','3',1,2,3},db.queryForObject("SELECT data FROM sleep_media_assets WHERE id=?",byte[].class,audio));
        tx.execute(s->releases.rollback("release-test",release,"Return to prior library"));assertEquals("archived",row().get("status"));
    }
    @Test void existingAvailabilityAndAudioSurviveImportAndRollbackRestoresBeforeSnapshot() throws Exception {
        byte[] bytes=bundle();UUID priorAudio=UUID.randomUUID();
        db.update("INSERT INTO sleep_media_assets(id,kind,content_type,data,created_by) VALUES(?,'audio','audio/mpeg',?,'release-test')",priorAudio,new byte[]{'I','D','3',8,9});
        db.update("UPDATE sleep_stories SET title_en='Target edited title',audio_media_id=? WHERE id=?",priorAudio,id);
        var review=stage(bytes);UUID release=releaseId(review);
        tx.execute(s->releases.apply("release-test",release,"Reviewed replacement"));
        assertEquals("Release test",row().get("title_en"));assertEquals("published",row().get("status"));assertEquals(audio,row().get("audio_media_id"));
        tx.execute(s->releases.rollback("release-test",release,"Restore title"));assertEquals("Target edited title",row().get("title_en"));assertEquals("published",row().get("status"));assertEquals(priorAudio,row().get("audio_media_id"));
        assertThrows(RuntimeException.class,()->tx.execute(s->releases.apply("release-test",release,"Cannot reapply")));
    }
    @Test void stalePreviewAndLaterEditBlockApplyAndRollback() throws Exception {
        var review=stage(bundle());UUID release=releaseId(review);
        db.update("UPDATE sleep_stories SET title_en='Someone changed this' WHERE id=?",id);
        assertThrows(RuntimeException.class,()->tx.execute(s->releases.apply("release-test",release,"Do not overwrite edit")));
        UUID fresh=releaseId(stage(bundle()));tx.execute(s->releases.apply("release-test",fresh,"Reviewed fresh version"));
        db.update("UPDATE sleep_stories SET title_en='Later edit' WHERE id=?",id);
        assertThrows(RuntimeException.class,()->tx.execute(s->releases.rollback("release-test",fresh,"Do not overwrite later edit")));assertEquals("Later edit",row().get("title_en"));
    }
    @Test void corruptMediaAndUnrelatedFilesRejectEntirePreview() throws Exception {
        byte[] original=bundle();var out=new ByteArrayOutputStream();
        try(var input=new ZipInputStream(new ByteArrayInputStream(original));var zip=new ZipOutputStream(out)) {
            ZipEntry e;while((e=input.getNextEntry())!=null) {zip.putNextEntry(new ZipEntry(e.getName()));byte[] bytes=input.readAllBytes();if(e.getName().startsWith("media/"))bytes[0]^=1;zip.write(bytes);zip.closeEntry();}
        }
        assertThrows(RuntimeException.class,()->stage(out.toByteArray()));
        assertEquals(0,db.queryForObject("SELECT count(*) FROM admin_content_releases WHERE created_by='release-test'",Integer.class));
        out.reset();try(var input=new ZipInputStream(new ByteArrayInputStream(original));var zip=new ZipOutputStream(out)) {ZipEntry e;while((e=input.getNextEntry())!=null){zip.putNextEntry(new ZipEntry(e.getName()));input.transferTo(zip);zip.closeEntry();}zip.putNextEntry(new ZipEntry("../users.json"));zip.write("{}".getBytes());zip.closeEntry();}
        assertThrows(RuntimeException.class,()->stage(out.toByteArray()));
    }
    @Test void mediaIdCollisionRejectsWithoutChangingLibrary() throws Exception {
        byte[] bytes=bundle();db.update("UPDATE sleep_media_assets SET data=? WHERE id=?",new byte[]{'I','D','3',9},audio);
        assertThrows(RuntimeException.class,()->stage(bytes));assertEquals("published",row().get("status"));
    }
    @Test void failedMultiEntryApplyRollsBackEarlierRecordsAndMedia() throws Exception {
        String second=id+"-second";
        db.update("INSERT INTO sleep_stories(id,slug,title_en,cover_key,audio_media_id,transcript_en,status) VALUES(?,?,?,'garden-v1',?,'Test prayer','published')",second,second,"Second source",audio);
        try {
            var file=tx.execute(status->releases.export(List.of(id,second),"Atomic test"));byte[] bytes;
            try {bytes=Files.readAllBytes(file.path());} finally {Files.delete(file.path());}
            var out=new ByteArrayOutputStream();
            try(var input=new ZipInputStream(new ByteArrayInputStream(bytes));var zip=new ZipOutputStream(out)) {
                ZipEntry entry;while((entry=input.getNextEntry())!=null) {
                    zip.putNextEntry(new ZipEntry(entry.getName()));byte[] data=input.readAllBytes();
                    if(entry.getName().equals("manifest.json")) {
                        var manifest=json.readTree(data);((com.fasterxml.jackson.databind.node.ObjectNode)manifest.get("items").get(1).get("values")).putNull("audio_media_id");data=json.writeValueAsBytes(manifest);
                    }
                    zip.write(data);zip.closeEntry();
                }
            }
            db.update("UPDATE sleep_stories SET title_en='Target preserved' WHERE id=?",id);
            UUID release=releaseId(stage(out.toByteArray()));
            assertThrows(RuntimeException.class,()->tx.execute(status->releases.apply("release-test",release,"Reject invalid second record")));
            assertEquals("Target preserved",row().get("title_en"));
            assertEquals("preview",releases.review(release).get("state"));
            assertTrue(db.queryForObject("SELECT count(*) FROM admin_release_media WHERE release_id=?",Integer.class,release)>0);
        } finally {db.update("DELETE FROM sleep_stories WHERE id=?",second);}
    }
    @Test void discardRemovesStagedAudioAndLeavesLiveContentUnchanged() throws Exception {
        UUID release=releaseId(stage(bundle()));
        assertTrue(db.queryForObject("SELECT count(*) FROM admin_release_media WHERE release_id=?",Integer.class,release)>0);
        tx.execute(s->releases.discard("release-test",release));
        assertEquals(0,db.queryForObject("SELECT count(*) FROM admin_release_media WHERE release_id=?",Integer.class,release));
        assertEquals("published",row().get("status"));
        assertThrows(RuntimeException.class,()->tx.execute(s->releases.apply("release-test",release,"Cannot apply discarded preview")));
    }
    @Test void historyUsesHumanTitleAndSearchesAcrossAllPages() {
        tx.execute(s->{var current=content.detail("sleep-stories",id);return content.save("release-test","sleep-stories",id,new AdminContentService.Save(row(),current.get("version").toString(),"Review history test",Map.of()),false);});
        @SuppressWarnings("unchecked")var items=(List<Map<String,Object>>)content.audit(0,"Review history test","sleep-stories").get("items");assertFalse(items.isEmpty());assertEquals("Release test",items.getFirst().get("title"));
    }
}
