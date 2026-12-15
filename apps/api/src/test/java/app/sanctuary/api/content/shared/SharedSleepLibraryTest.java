package app.sanctuary.api.content.shared;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.*;
import org.springframework.http.HttpStatus;
import app.sanctuary.api.auth.service.AuthFlowException;
import app.sanctuary.api.content.sleep.SleepMedia;
import app.sanctuary.api.content.web.SleepStoryController;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class SharedSleepLibraryTest {
    SharedContentObjects objects;
    SharedSleepLibrary dev,prod;
    Map<String,SharedContentObjects.ObjectData> storage;
    AtomicBoolean conflict;
    Map<String,Object> values(String id,String state) {
        var values=new LinkedHashMap<String,Object>();values.put("id",id);values.put("slug",id);values.put("title_en","Original title");values.put("kind","scripture");values.put("scripture_reference","Psalm 4");values.put("bible_translation","Douay–Rheims");values.put("transcript_en","Original transcript");values.put("status",state);values.put("cover_key","asset:00000000-0000-0000-0000-000000000001");values.put("audio_media_id","00000000-0000-0000-0000-000000000002");values.put("sort_order",0);return values;
    }
    @BeforeEach void setup() {
        objects=mock(SharedContentObjects.class);storage=new ConcurrentHashMap<>();conflict=new AtomicBoolean();
        when(objects.active()).thenReturn(true);when(objects.configured()).thenReturn(true);when(objects.mediaExists(any(),any())).thenReturn(true);
        when(objects.get(anyString())).thenAnswer(a->storage.get(a.getArgument(0)));
        doAnswer(a->{String key=a.getArgument(0),expected=a.getArgument(3);byte[] bytes=a.getArgument(1);String type=a.getArgument(2);
            synchronized(storage) {var before=storage.get(key);if((expected==null?before!=null:before==null||!expected.equals(before.etag())) || (key.equals(SharedSleepLibrary.INDEX)&&conflict.getAndSet(false)))throw new SharedContentObjects.Conflict();storage.put(key,new SharedContentObjects.ObjectData(bytes.clone(),UUID.randomUUID().toString(),type));}return null;
        }).when(objects).put(anyString(),any(byte[].class),anyString(),nullable(String.class));
        var json=new ObjectMapper();dev=new SharedSleepLibrary(objects,json);prod=new SharedSleepLibrary(objects,json);
        dev.initialize(List.of(values("existing","published")),"migration");
    }
    @SuppressWarnings("unchecked") Map<String,Object> edit(SharedSleepLibrary library,String id) {return new LinkedHashMap<>((Map<String,Object>)library.detail(id).get("values"));}
    String version(SharedSleepLibrary library,String id) {return library.detail(id).get("version").toString();}
    @Test void resetCatalogWithdrawsCachedContentAndAcceptsNewStoriesWithoutReinitializing() throws Exception {
        dev.live(); prod.detail("existing"); // Warm both revision caches before the reset.
        var empty = new SharedSleepLibrary.Catalog(1, List.of(), List.of(), "d41d8cd98f00b204e9800998ecf8427e");
        storage.put(SharedSleepLibrary.INDEX, new SharedContentObjects.ObjectData(new ObjectMapper().writeValueAsBytes(empty), "reset-version", "application/json"));
        assertTrue(dev.live().isEmpty()); assertTrue(prod.live().isEmpty());
        assertEquals(List.of(), dev.list("", 0).get("items"));
        assertThrows(AuthFlowException.class, () -> prod.detail("existing"));
        var next = values("new-beginning", "draft"); next.put("kind", "story");
        next.put("scripture_reference", "Luke 15:11–32"); next.put("bible_translation", "");
        dev.save("owner", "", next, "", "Create first new Bible story", true);
        assertTrue(prod.live().isEmpty());
        next.put("status", "published");
        dev.save("owner", "new-beginning", next, version(dev, "new-beginning"), "Publish new Bible story", false);
        assertEquals(1, prod.live().size());
        assertEquals("new-beginning", prod.live().getFirst().get("id"));
    }
    @Test void bothEnvironmentsReadOneLibraryAndPendingEditsNeverChangeLiveVersion() {
        assertEquals("Original title",prod.live().getFirst().get("title_en"));
        var edit=edit(dev,"existing");assertEquals("draft",edit.get("status"));edit.put("title_en","Pending title");edit.put("transcript_en","Pending transcript");edit.put("sort_order",99);
        dev.save("owner","existing",edit,version(dev,"existing"),"Save pending edits",false);
        assertEquals("Original title",prod.live().getFirst().get("title_en"));assertEquals(0,prod.live().getFirst().get("sort_order"));
        assertEquals("Pending title",edit(prod,"existing").get("title_en"));
        edit.put("status","published");dev.save("owner","existing",edit,version(dev,"existing"),"Approve revised recording",false);
        assertEquals("Pending title",prod.live().getFirst().get("title_en"));assertEquals("Pending transcript",prod.live().getFirst().get("transcript_en"));
    }
    @Test void detailIdentifiesTranscriptLanguageButPreviewDoesNotExposeTextOrLanguage() {
        var catalog = new SleepStoryController(mock(JdbcTemplate.class), mock(SleepMedia.class), prod);
        var edition = values("localized", "published");
        edition.put("transcript_es", "Texto en español");
        dev.save("owner", "", edition, "", "Publish localized story", true);
        var spanish = catalog.detail("localized", "es");
        assertEquals("es", spanish.transcriptLanguage());
        assertEquals("Texto en español", spanish.transcript());
        var fallback = catalog.detail("localized", "pl");
        assertEquals("en", fallback.transcriptLanguage());
        assertEquals("Original transcript", fallback.transcript());
        var preview = catalog.preview("localized", "pl");
        assertTrue(preview.transcript().isEmpty());
        assertNull(preview.transcriptLanguage());
    }
    @Test void newDraftIsHiddenUntilPublishedAndArchiveWithdrawsItEverywhere() {
        dev.save("owner","",values("new","draft"),"","Create draft",true);assertEquals(1,prod.live().size());
        dev.save("owner","new",values("new","published"),version(dev,"new"),"Publish new recording",false);assertEquals(2,prod.live().size());
        dev.save("owner","new",values("new","archived"),version(dev,"new"),"Archive recording",false);assertEquals(1,prod.live().size());
    }
    @Test void staleEditsAreRejectedAndUnrelatedCatalogWriteConflictsAreRetried() {
        String stale=version(prod,"existing");var edit=edit(dev,"existing");edit.put("title_en","First saved edit");
        conflict.set(true);dev.save("owner","existing",edit,stale,"First edit",false);
        var error=assertThrows(AuthFlowException.class,()->prod.save("owner","existing",edit,stale,"Stale edit",false));assertEquals(HttpStatus.CONFLICT,error.status());
        assertEquals("First saved edit",edit(prod,"existing").get("title_en"));
    }
    @Test void initializeCannotOverwriteTheLibraryAndMissingMediaCannotPublish() {
        assertThrows(AuthFlowException.class,()->prod.initialize(List.of(values("other","published")),"owner"));
        when(objects.mediaExists(any(),eq("audio"))).thenReturn(false);
        assertThrows(AuthFlowException.class,()->dev.save("owner","",values("new","published"),"","Missing audio",true));assertEquals(1,prod.live().size());
    }
    @Test void activeLibraryFailureDoesNotFallBackToEnvironmentDatabase() {
        when(objects.get(SharedSleepLibrary.INDEX)).thenThrow(SharedContentObjects.unavailable());
        var db=mock(JdbcTemplate.class);var media=new SleepMedia(db,"https://dev.example",objects);var controller=new SleepStoryController(db,media,dev);
        assertThrows(AuthFlowException.class,()->controller.previews("en","scripture"));verifyNoInteractions(db);
    }
    @Test void filtersCountAllMatchingEntriesBeforePaginationAndKeepLiveStatusVisibleDuringDraftEdits() {
        for(int i=0;i<23;i++) {var v=values("draft-"+i,"draft");v.put("audio_media_id",null);dev.save("owner","",v,"","Create draft",true);}
        var edit=edit(dev,"existing");dev.save("owner","existing",edit,version(dev,"existing"),"Draft edits to approved recording",false);
        @SuppressWarnings("unchecked") var first=(List<Map<String,Object>>)dev.list("",0,"audio_needed").get("items");
        @SuppressWarnings("unchecked") var second=(List<Map<String,Object>>)dev.list("",1,"audio_needed").get("items");
        assertEquals(20,first.size());assertEquals(3,second.size());
        @SuppressWarnings("unchecked") var counts=(Map<String,Long>)dev.list("",0,"all").get("counts");assertEquals(23L,counts.get("audio_needed"));assertEquals(24L,counts.get("draft"));assertEquals(1L,counts.get("published"));
        @SuppressWarnings("unchecked") var published=(List<Map<String,Object>>)dev.list("",0,"published").get("items");
        assertEquals(1,published.size());assertEquals("published",published.getFirst().get("live_status"));assertEquals(true,published.getFirst().get("pending_changes"));assertEquals("draft",published.getFirst().get("status"));
        assertThrows(AuthFlowException.class,()->dev.list("",0,"invalid"));
    }
    @Test void productionCannotInitializeFromItsOwnSeparateDatabase() {
        var db=mock(JdbcTemplate.class);var auth=mock(app.sanctuary.api.admin.AdminAuthService.class);when(auth.authenticate("owner")).thenReturn("owner");
        var controller=new SharedLibraryController(dev,objects,db,auth,false);
        var error=assertThrows(AuthFlowException.class,()->controller.initialize("owner",Map.of("confirmation","COPY EXISTING CONTENT")));assertEquals(HttpStatus.FORBIDDEN,error.status());verifyNoInteractions(db);
    }
    @Test void cutoverRejectsChangedSourceButProductionDoesNotReadTheDevDatabase() {
        var db=mock(JdbcTemplate.class);var library=mock(SharedSleepLibrary.class);when(library.active()).thenReturn(true);when(library.sourceFingerprint()).thenReturn("original");
        when(db.queryForObject(anyString(),eq(String.class))).thenReturn("changed");
        assertThrows(IllegalStateException.class,()->new SharedLibraryStartupGuard(library,db,true).verify());
        reset(db);new SharedLibraryStartupGuard(library,db,false).verify();verifyNoInteractions(db);
    }
    @Test void publicPreviewsNeverGetAudioCredentialsOrFullTranscriptAndCoversHaveStableUrls() {
        var db=mock(JdbcTemplate.class);var media=new SleepMedia(db,"https://dev.example",objects);var controller=new SleepStoryController(db,media,dev);
        var first=controller.preview("existing","en");var second=controller.preview("existing","en");
        assertEquals("",first.audioUrl());assertEquals("",first.transcript());assertEquals(first.imageUrl(),second.imageUrl());assertTrue(first.imageUrl().contains("/content/sleep-covers/"));verify(objects,never()).audioUrl(any());verifyNoInteractions(db);
    }
}
