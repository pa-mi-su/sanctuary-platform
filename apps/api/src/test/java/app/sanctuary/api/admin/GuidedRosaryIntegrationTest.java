package app.sanctuary.api.admin;

import app.sanctuary.api.auth.service.AuthFlowException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ADMIN_TEST_DB_URL", matches="jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/.*")
class GuidedRosaryIntegrationTest {
    @Test void allTwelveTranscriptsAndLanguageSpecificAdminEdits() throws Exception {
        var source = new DriverManagerDataSource(System.getenv("ADMIN_TEST_DB_URL"), "sanctuary_test", "sanctuary_test");
        Flyway.configure().dataSource(source).load().migrate();
        var db = new JdbcTemplate(source);
        var migration = new ClassPathResource("db/migration/V40__guided_rosary_transcripts.sql")
            .getContentAsString(StandardCharsets.UTF_8);
        new TransactionTemplate(new DataSourceTransactionManager(source)).executeWithoutResult(tx -> {
            tx.setRollbackOnly();
            db.execute("CREATE TEMP TABLE prayers (LIKE public.prayers INCLUDING ALL) ON COMMIT DROP");
            var sets = List.of("joyful", "sorrowful", "glorious", "luminous");
            for (String slug : List.of("rosary_joyful_mysteries", "rosary_sorrowful_mysteries", "rosary_glorious_mysteries",
                    "rosary_luminous_mysteries", "how_to_pray_the_rosary"))
                db.update("INSERT INTO prayers (id,slug,category,title_en,title_es,title_pl,body_en,body_es,body_pl,alternate_title_en,alternate_title_es,alternate_title_pl,note_en,note_es,note_pl,image_url,source_title,source_type) VALUES (?,?,'rosary','old','old','old','before','before','before','','','','','','','https://example.org/unchanged.jpg','','')", slug, slug);
            assertEquals(4, db.update(migration));
            assertEquals(0, db.update(migration));
            assertEquals("before", db.queryForObject("SELECT body_en FROM prayers WHERE slug='how_to_pray_the_rosary'",String.class));
            for (String set : sets) {
                var row = db.queryForMap("SELECT * FROM prayers WHERE slug=?", "rosary_"+set+"_mysteries");
                assertEquals("https://example.org/unchanged.jpg", row.get("image_url"));
                for (String lang : List.of("en","es","pl")) {
                    String[] starts = switch (lang) {
                        case "en" -> new String[]{"Hail Mary,", "Our Father,", "Glory be to the Father,", "O my Jesus,", "The fifth mystery:"};
                        case "es" -> new String[]{"Dios te salve, María,", "Padre nuestro,", "Gloria al Padre,", "Oh Jesús mío,", "Quinto misterio:"};
                        default -> new String[]{"Zdrowaś Maryjo,", "Ojcze nasz,", "Chwała Ojcu ", "O mój Jezu,", "Tajemnica piąta:"};
                    };
                    var paragraphs = Arrays.asList(row.get("body_"+lang).toString().split("\n\n"));
                    int[] counts = {53,6,6,5,1};
                    for (int i = 0; i < counts.length; i++) {
                        String prefix = starts[i];
                        assertEquals(counts[i], paragraphs.stream().filter(s -> s.startsWith(prefix)).count(), set+":"+lang+":"+prefix);
                    }
                    String transcript = row.get("body_"+lang).toString();
                    var sections = app.sanctuary.api.content.dto.RosaryNarration.sections(row.get("slug").toString(),lang,transcript);
                    assertEquals(8,sections.size(),set+":"+lang);
                    assertTrue(transcript.substring(sections.getLast().start()).strip().lines().count()==5);
                    assertEquals(paragraphs.getFirst(), paragraphs.get(paragraphs.size()-2));
                    assertEquals(6, paragraphs.getLast().lines().count()); // label and five references
                }
            }
            var service = new AdminContentService(db, new ObjectMapper());
            String id = "rosary_joyful_mysteries";
            var detail = service.detail("prayers", id);
            @SuppressWarnings("unchecked") var values = new HashMap<>((Map<String,Object>)detail.get("values"));
            UUID es = UUID.randomUUID();
            db.update("INSERT INTO sleep_media_assets(id,kind,content_type,data,created_by) VALUES (?,'audio','audio/mpeg',?,'test')", es, new byte[]{1});
            values.put("body_es", "Texto revisado."); values.put("audio_media_id_es", es.toString());
            var saved = service.save("editor","prayers",id,new AdminContentService.Save(values, detail.get("version").toString(),"Attach Spanish recording"), false);
            assertEquals(es, db.queryForObject("SELECT audio_media_id_es FROM prayers WHERE id=?",UUID.class,id));
            assertNull(db.queryForObject("SELECT audio_media_id_en FROM prayers WHERE id=?",UUID.class,id));
            var content = new app.sanctuary.api.content.repository.PrayerContentRepository(db);
            var spanish = app.sanctuary.api.content.support.SupportedLanguage.from("es");
            var controller = new app.sanctuary.api.content.web.RosaryAudioController(db,
                new app.sanctuary.api.content.sleep.SleepMedia(db,"https://test.invalid"));
            assertNull(content.findBySlug(id,spanish).orElseThrow().narration());
            assertThrows(org.springframework.web.server.ResponseStatusException.class,()->controller.audio(id,"es",es,null));
            String text = "Primer misterio: La anunciación.\n\nDios te salve, María, llena eres de gracia.\n\nDios te salve, María, llena eres de gracia.\n\nPasajes bíblicos para meditar:\nLc 1";
            values.put("body_es",text);
            values.put("playback_es", es+"|"+app.sanctuary.api.content.dto.RosaryNarration.digest(text)+"|0,1000,2000");
            saved = service.save("editor","prayers",id,new AdminContentService.Save(values,saved.get("version").toString(),"Publish verified Spanish narration"),false);
            var track = content.findBySlug(id,spanish).orElseThrow().narration();
            assertEquals(3,track.cues().size());
            assertEquals("2 / 2",track.cues().getLast().bead());
            assertEquals("Primer misterio: La anunciación.",track.cues().getLast().heading());
            assertTrue(track.audioUrl().endsWith(id+"/narration/es/"+es));
            var audio = controller.audio(id,"es",es,"bytes=0-0");
            assertEquals(206,audio.getStatusCode().value());
            var bytes = new java.io.ByteArrayOutputStream();
            try { audio.getBody().writeTo(bytes); } catch (java.io.IOException ex) { throw new AssertionError(ex); }
            assertArrayEquals(new byte[]{1},bytes.toByteArray());
            assertThrows(org.springframework.web.server.ResponseStatusException.class,()->controller.audio(id,"pl",es,null));
            assertThrows(org.springframework.web.server.ResponseStatusException.class,()->controller.audio("rosary_luminous_mysteries","es",es,null));
            assertThrows(org.springframework.web.server.ResponseStatusException.class,()->controller.audio(id,"es",UUID.randomUUID(),null));
            values.put("body_es","Texto revisado.");
            saved = service.save("editor","prayers",id,new AdminContentService.Save(values,saved.get("version").toString(),"Edit transcript after narration"),false);
            assertTrue(content.findBySlug(id,spanish).orElseThrow().narration().cues().isEmpty());
            values.put("playback_es",null);
            String version = saved.get("version").toString();
            values.put("audio_media_id_pl", UUID.randomUUID().toString());
            assertThrows(AuthFlowException.class, () -> service.save("editor","prayers",id,new AdminContentService.Save(values,version,"Unknown asset"),false));
            values.put("audio_media_id_pl", null); values.put("audio_media_id_es", null);
            service.save("editor","prayers",id,new AdminContentService.Save(values,version,"Detach Spanish recording"),false);
            assertNull(db.queryForObject("SELECT audio_media_id_es FROM prayers WHERE id=?",UUID.class,id));
            assertEquals("Texto revisado.", db.queryForObject("SELECT body_es FROM prayers WHERE id=?",String.class,id));
            assertThrows(org.springframework.web.server.ResponseStatusException.class,()->controller.audio(id,"es",es,null));

            var shared=org.mockito.Mockito.mock(app.sanctuary.api.content.shared.SharedRosaryLibrary.class);
            org.mockito.Mockito.when(shared.active()).thenReturn(true);
            var sharedEdition=new app.sanctuary.api.content.shared.SharedRosaryLibrary.Edition(text,es,
                es+"|"+app.sanctuary.api.content.dto.RosaryNarration.digest(text)+"|0,1000,2000");
            org.mockito.Mockito.when(shared.live(id,"es")).thenReturn(sharedEdition);
            org.springframework.test.util.ReflectionTestUtils.setField(content,"rosaries",shared);
            var published=content.findBySlug(id,spanish).orElseThrow();
            assertEquals(text,published.body());
            assertEquals(3,published.narration().cues().size());
            assertTrue(published.narration().audioUrl().endsWith("/es/"+es));
            assertEquals("Texto revisado.",db.queryForObject("SELECT body_es FROM prayers WHERE id=?",String.class,id));

            org.springframework.test.util.ReflectionTestUtils.setField(service,"rosaries",shared);
            var local=service.detail("prayers",id);
            assertTrue(local.containsKey("rosaryEditions"));
            @SuppressWarnings("unchecked") var localValues=new HashMap<>((Map<String,Object>)local.get("values"));
            localValues.put("body_es","This must not be saved locally");
            assertThrows(AuthFlowException.class,()->service.save("editor","prayers",id,
                new AdminContentService.Save(localValues,local.get("version").toString(),"Wrong editor"),false));
            localValues.keySet().removeIf(k->k.matches("(body|audio_media_id|playback)_(en|es|pl)"));
            localValues.put("note_es","Card metadata only");
            service.save("editor","prayers",id,new AdminContentService.Save(localValues,local.get("version").toString(),"Metadata only"),false);
            assertEquals("Texto revisado.",db.queryForObject("SELECT body_es FROM prayers WHERE id=?",String.class,id));
            db.execute("CREATE TEMP TABLE admin_rosary_card_drafts (LIKE public.admin_rosary_card_drafts INCLUDING ALL) ON COMMIT DROP");
            db.execute("CREATE TEMP TABLE prayer_tags (LIKE public.prayer_tags INCLUDING ALL) ON COMMIT DROP");
            String base=service.detail("prayers",id).get("version").toString();
            var fields=Map.<String,Object>of("note_es","Preview description");
            var edit=new AdminContentService.CardEdit(base,"",fields,List.of("rosary"));
            var draft=service.prepareRosaryCard("editor",id,edit,"draft","Prepare recording");
            assertEquals("Card metadata only",content.findBySlug(id,spanish).orElseThrow().note());
            assertTrue(content.findBySlug(id,spanish).orElseThrow().tags().isEmpty());
            assertTrue(service.detail("prayers",id).containsKey("rosaryCardDraft"));
            assertThrows(AuthFlowException.class,()->service.prepareRosaryCard("editor",id,edit,"published","Stale draft"));
            var publish=new AdminContentService.CardEdit(base,draft.draftVersion(),fields,List.of("rosary"));
            service.prepareRosaryCard("editor",id,publish,"coming_soon","Release preview");
            assertEquals("Preview description",content.findBySlug(id,spanish).orElseThrow().note());
            assertEquals(List.of("rosary"),content.findBySlug(id,spanish).orElseThrow().tags());
            assertFalse(service.detail("prayers",id).containsKey("rosaryCardDraft"));
        });
    }
}
