package app.sanctuary.api.content.shared;

import app.sanctuary.api.content.dto.RosaryNarration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;

class RosaryAlignmentTest {
    private List<RosaryAlignment.Word> words(String text) {
        var r=new ArrayList<RosaryAlignment.Word>();
        for(String t:text.split(" "))r.add(new RosaryAlignment.Word(t,200L*r.size(),.99));
        return r;
    }
    @Test void skippedIdenticalPrayerNeedsReviewOnBothPossibleOccurrences() {
        var result=RosaryAlignment.align("Begin.\n\nHail Mary.\n\nHail Mary.\n\nFinish.","en",words("begin hail mary finish"));
        assertFalse(result.getFirst().review());assertTrue(result.get(1).review());assertTrue(result.get(2).review());
        assertFalse(result.getLast().review());
    }
    @Test void repeatedTextKeepsOffsetsAndWrittenReferencesInAllLanguages() {
        for(var entry:Map.of("en","Scripture for meditation:","es","Pasajes bíblicos para meditar:","pl","Pismo Święte do rozważania:").entrySet()) {
            String body="🙏 Ave. Amen.\r\n\r\nAve. Amen.\r\n\r\n"+entry.getValue()+"\nJohn 1";
            var tr=RosaryNarration.resolve("","rosary_glorious_mysteries",entry.getKey(),"id","id|"+RosaryNarration.digest(body)+"|p:100,500,1100,1500",body);
            assertEquals(4,tr.cues().size());
            assertEquals(List.of(0,1,2,3),tr.lines().stream().map(RosaryNarration.ReaderLine::cue).filter(Objects::nonNull).toList());
            assertTrue(tr.lines().stream().anyMatch(l->body.substring(l.start(),l.end()).contains("John 1") && l.cue()==null));
            assertTrue(tr.lines().stream().anyMatch(l->l.title()!=null && l.title().equals(entry.getValue())));
        }
    }
    @Test void differentBodyOrNonIncreasingTimesNeverHighlight() {
        String body="Hola. Amén.";
        for(var cfg:List.of("id|wrong|p:0,200","id|"+RosaryNarration.digest(body)+"|p:100,100"))
            assertTrue(RosaryNarration.resolve("","rosary_glorious_mysteries","es","id",cfg,body).lines().isEmpty());
    }
    @Test void unspokenScriptureIsNeverMatched() {
        var r=RosaryAlignment.align("Święta Maryjo. Amen.\n\nPismo Święte do rozważania:\nŁk 1","pl",words("święta maryjo amen"));
        assertEquals(List.of(0L,400L),r.stream().map(RosaryAlignment.Suggestion::startMs).toList());
        assertTrue(r.stream().noneMatch(RosaryAlignment.Suggestion::review));
    }
}
