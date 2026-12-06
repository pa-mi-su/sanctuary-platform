package app.sanctuary.api.content.shared;

import app.sanctuary.api.auth.service.AuthFlowException;
import app.sanctuary.api.content.dto.RosaryNarration;
import app.sanctuary.api.content.sleep.SleepMedia;
import app.sanctuary.api.content.web.RosaryAudioController;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SharedRosaryLibraryTest {
    static final String SLUG="rosary_joyful_mysteries";
    final UUID original=UUID.randomUUID(), replacement=UUID.randomUUID();
    final Map<String, SharedContentObjects.ObjectData> bucket=new HashMap<>();
    final SharedContentObjects objects=mock(SharedContentObjects.class);
    final SharedRosaryLibrary dev=new SharedRosaryLibrary(objects,new ObjectMapper());
    final SharedRosaryLibrary prod=new SharedRosaryLibrary(objects,new ObjectMapper());
    @BeforeEach void setup() {
        when(objects.rosaryActive()).thenReturn(true); // Sleep Stories can still be local.
        when(objects.mediaExists(any(),eq("rosary-audio"))).thenReturn(true);
        when(objects.get(anyString())).thenAnswer(a->bucket.get(a.getArgument(0)));
        doAnswer(a->{
            String key=a.getArgument(0), expected=a.getArgument(3);
            var old=bucket.get(key);
            if(!Objects.equals(old==null?null:old.etag(),expected)) throw new SharedContentObjects.Conflict();
            bucket.put(key,new SharedContentObjects.ObjectData(a.getArgument(1),UUID.randomUUID().toString(),a.getArgument(2)));return null;
        }).when(objects).put(anyString(),any(byte[].class),anyString(),nullable(String.class));
    }
    SharedRosaryLibrary.Edit edit(String version,String action,String body,UUID asset) {
        return new SharedRosaryLibrary.Edit(version,action,"Reviewed recording",
            new SharedRosaryLibrary.Edition(body,asset,asset==null?null:asset.toString()));
    }
    @Test void uploadOncePublishAndReplaceWithoutLeakingDraftsOrCrossingLanguages() {
        var draft=dev.save(SLUG,"en",edit("","draft","First script",original),"editor");
        assertEquals(draft,prod.editor(SLUG,"en")); assertNull(prod.live(SLUG,"en"));
        var publicVersion=prod.save(SLUG,"en",edit(draft.version(),"publish","First script",original),"editor");
        assertEquals(original,dev.live(SLUG,"en").asset());
        var pending=dev.save(SLUG,"en",edit(publicVersion.version(),"draft","Edited script",replacement),"editor");
        assertEquals(original,prod.live(SLUG,"en").asset()); assertEquals("Edited script",prod.editor(SLUG,"en").draft().body());
        assertNull(prod.live(SLUG,"pl")); assertNull(prod.live("rosary_luminous_mysteries","en"));
        assertThrows(AuthFlowException.class,()->prod.save(SLUG,"en",edit(publicVersion.version(),"publish","Stale edit",original),"editor"));
        var db=mock(JdbcTemplate.class); var media=mock(SleepMedia.class);
        var audio=new RosaryAudioController(db,media); ReflectionTestUtils.setField(audio,"rosaries",prod);
        assertThrows(ResponseStatusException.class,()->audio.audio(SLUG,"en",replacement,null));
        when(objects.signedAudio(original,"rosary-audio")).thenReturn("https://example.org/signed");
        assertEquals(307,audio.audio(SLUG,"en",original,null).getStatusCode().value());
        var second=dev.save(SLUG,"en",edit(pending.version(),"publish","Edited script",replacement),"editor");
        assertEquals(replacement,prod.live(SLUG,"en").asset());
        assertThrows(ResponseStatusException.class,()->audio.audio(SLUG,"en",original,null));
        prod.save(SLUG,"en",edit(second.version(),"publish","Read this without audio",null),"editor");
        assertNull(dev.live(SLUG,"en").asset()); assertEquals("Read this without audio",dev.live(SLUG,"en").body());
        assertThrows(ResponseStatusException.class,()->audio.audio(SLUG,"en",replacement,null));verifyNoInteractions(db,media);
        assertTrue(bucket.keySet().stream().allMatch(k->k.startsWith("sleep/rosary/")));
    }
    @Test void availabilitySeparatesPrivateAssetsFromPublicAudioAndArchiveSuppressesLegacyFallback() {
        var ready=dev.save(SLUG,"en",edit("","published","First",original),"editor");
        assertThrows(AuthFlowException.class,()->dev.save(SLUG,"en",edit(ready.version(),"published","Missing",null),"editor"));
        var preview=dev.save(SLUG,"en",edit(ready.version(),"coming_soon","Preview",replacement),"editor");
        assertNull(prod.live(SLUG,"en").asset());
        assertEquals("Preview",prod.live(SLUG,"en").body());
        assertEquals(replacement,prod.editor(SLUG,"en").draft().asset());
        var draft=dev.save(SLUG,"en",edit(preview.version(),"draft","Private",replacement),"editor");
        assertEquals("Preview",prod.live(SLUG,"en").body());
        var archive=dev.save(SLUG,"en",edit(draft.version(),"archived","Private",replacement),"editor");
        var next=dev.save(SLUG,"en",edit(archive.version(),"draft","Restore later",replacement),"editor");
        assertEquals("archived",prod.editor(SLUG,"en").liveStatus());
        assertNull(prod.live(SLUG,"en").body());
        var db=mock(JdbcTemplate.class);var media=mock(SleepMedia.class);
        var audio=new RosaryAudioController(db,media);ReflectionTestUtils.setField(audio,"rosaries",prod);
        assertThrows(ResponseStatusException.class,()->audio.audio(SLUG,"en",original,null)); verifyNoInteractions(db,media);
        dev.save(SLUG,"en",edit(next.version(),"published","Restored",replacement),"editor");
        assertEquals(replacement,prod.live(SLUG,"en").asset());
    }
    @Test void timingsTravelWithExactTranscriptAndUnreachableStorageNeverReadsAnotherEdition() {
        String text="Uno.\n\nDos.", config=original+"|"+RosaryNarration.digest(text)+"|0,1500";
        var v=new SharedRosaryLibrary.Edition(text,original,config);
        var one=dev.save(SLUG,"es",new SharedRosaryLibrary.Edit("","publish","Approve timings",v),"editor");
        var live=prod.live(SLUG,"es");
        assertEquals(2,RosaryNarration.resolve("",SLUG,"es",original.toString(),live.playback(),live.body()).cues().size());
        dev.save(SLUG,"es",new SharedRosaryLibrary.Edit(one.version(),"publish","Edit the text",new SharedRosaryLibrary.Edition("Cambio",original,config)),"editor");
        assertEquals(original.toString(),prod.live(SLUG,"es").playback());
        when(objects.get(anyString())).thenThrow(SharedContentObjects.unavailable());
        assertThrows(AuthFlowException.class,()->prod.live(SLUG,"es"));
    }
    @Test void forbidsUnrelatedPrayersLanguagesAndSleepOnlyAssets() {
        assertThrows(AuthFlowException.class,()->dev.editor("how_to_pray_the_rosary","en"));
        assertThrows(AuthFlowException.class,()->dev.editor(SLUG,"fr"));
        when(objects.mediaExists(original,"rosary-audio")).thenReturn(false);
        when(objects.mediaExists(original,"audio")).thenReturn(true);
        assertThrows(AuthFlowException.class,()->dev.save(SLUG,"en",edit("","publish","New script",original),"editor"));
        assertNull(prod.live(SLUG,"en"));
    }
}
