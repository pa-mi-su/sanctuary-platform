package app.sanctuary.api.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ADMIN_TEST_DB_URL", matches="jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/.*")
class SleepMigrationUpgradeTest {
    DriverManagerDataSource source;
    JdbcTemplate db;
    String schema;
    @BeforeEach void setup() {
        schema = "sleep_upgrade_" + UUID.randomUUID().toString().replace("-", "");
        String url = System.getenv("ADMIN_TEST_DB_URL");
        source = new DriverManagerDataSource(url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema + ",public", "sanctuary_test", "sanctuary_test");
        db = new JdbcTemplate(source);
    }
    Flyway at(String target) {
        return Flyway.configure().dataSource(source).schemas(schema).defaultSchema(schema).target(target).load();
    }
    @AfterEach void cleanup() { db.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE"); }
    @Test void freshDatabaseStartsWithEmptySleepLibrary() { at("latest").migrate(); verify(); }
    @Test void productionV27UpgradePreservesAccountsAndProgressWithoutLearningTables() {
        at("27").migrate();
        UUID user = UUID.randomUUID();
        db.update("INSERT INTO " + schema + ".users(id,cognito_sub,email,last_sign_in_at) VALUES(?,?,?,now())", user,"upgrade-sentinel","upgrade@example.invalid");
        db.update("INSERT INTO " + schema + ".user_favorites(user_id,item_type,item_id) VALUES(?,'saint','sentinel-saint')", user);
        db.update("INSERT INTO " + schema + ".user_content_reminders(user_id,kind,slug,title,hour,minute) VALUES(?,'prayers','sentinel-prayer','Sentinel',8,30)", user);
        db.update("INSERT INTO " + schema + ".novenas(id,slug,title_en,title_es,title_pl,description_en,description_es,description_pl,duration_days) VALUES('sentinel','sentinel','Sentinel','','','','','',9)");
        db.update("INSERT INTO " + schema + ".user_novena_commitments(user_id,novena_id,started_at,current_day,completed_days,reminder_enabled,reminder_time_zone_id,status,updated_at) VALUES(?,'sentinel',now(),4,ARRAY[1,2,3],false,'America/New_York','active',now())", user);
        var preserved = new java.util.LinkedHashMap<String,String>();
        for (var table : java.util.List.of("users","user_favorites","user_content_reminders","novenas","user_novena_commitments")) {
            preserved.put(table, fingerprint(table));
        }
        at("latest").migrate(); verify(); at("latest").validate();
        preserved.forEach((table,before) -> assertEquals(before, fingerprint(table), table + " must remain unchanged"));
        assertEquals(0, db.queryForObject("SELECT count(*) FROM information_schema.tables WHERE table_schema=? AND table_name LIKE 'learning%'", Integer.class, schema));
    }
    @Test void resetRemovesLegacyRecordingsMediaAndReleasePackagesOnce() {
        at("37").migrate();
        UUID media = UUID.randomUUID(), release = UUID.randomUUID();
        db.update("INSERT INTO sleep_media_assets(id,kind,content_type,data,created_by) VALUES(?,'audio','audio/mpeg',?,'reset-test')", media, new byte[]{1,2,3});
        db.update("INSERT INTO sleep_media_tickets(token_hash,media_key,subject,expires_at) VALUES('reset-token','audio:test','reset-test',now()+interval '1 hour')");
        db.update("INSERT INTO admin_content_releases(id,name,state,manifest,before_snapshot,created_by) VALUES(?,'Old library','preview','{}','{}','reset-test')", release);
        db.update("INSERT INTO admin_release_media(release_id,id,kind,content_type,sha256,data) VALUES(?,?,'audio','audio/mpeg','test',?)", release, media, new byte[]{1,2,3});
        at("latest").migrate(); verify();
        db.update("INSERT INTO sleep_stories(id,slug,title_en,kind) VALUES('new-story','new-story','A new beginning','story')");
        at("latest").migrate();
        assertEquals(1, db.queryForObject("SELECT count(*) FROM sleep_stories", Integer.class), "Subsequent startups must preserve new stories");
    }
    String fingerprint(String table) {
        return db.queryForObject("SELECT md5(coalesce(string_agg(row_to_json(r)::text,'' ORDER BY row_to_json(r)::text),'')) FROM " + schema + "." + table + " r", String.class);
    }
    @Test void anUnexpectedChecksumChangeStillBlocksDeployment() {
        at("27").migrate();
        db.update("UPDATE " + schema + ".flyway_schema_history SET checksum=0 WHERE version='27'");
        assertThrows(org.flywaydb.core.api.FlywayException.class, () -> at("latest").migrate());
    }
    @Test void devWithRetiredMigrationRecordsFailsClosedUntilExplicitlyReconciled() {
        at("27").migrate();
        db.update("INSERT INTO " + schema + ".flyway_schema_history(installed_rank,version,description,type,script,checksum,installed_by,execution_time,success) VALUES(28,'28','learning library','SQL','V28__learning_library.sql',-1474407539,'test',0,true)");
        assertThrows(org.flywaydb.core.api.FlywayException.class, () -> at("latest").migrate());
        // Explicit DEV-only cleanup is an operations step, never an application startup bypass.
        db.update("DELETE FROM " + schema + ".flyway_schema_history WHERE version='28'");
        at("latest").migrate(); verify();
    }
    void verify() {
        assertEquals("43", at("latest").info().current().getVersion().getVersion());
        assertEquals(0, db.queryForObject("SELECT count(*) FROM " + schema + ".admin_rosary_card_drafts", Integer.class));
        assertEquals(0, db.queryForObject("SELECT count(*) FROM " + schema + ".admin_content_releases", Integer.class));
        assertEquals(0, db.queryForObject("SELECT count(*) FROM " + schema + ".admin_release_media", Integer.class));
        for (String table : java.util.List.of("sleep_stories", "sleep_media_assets", "sleep_media_tickets")) {
            assertEquals(0, db.queryForObject("SELECT count(*) FROM " + schema + "." + table, Integer.class));
        }
    }
}
