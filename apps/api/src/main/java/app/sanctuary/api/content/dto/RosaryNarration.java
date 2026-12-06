package app.sanctuary.api.content.dto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

// Publication format: UUID alone, or UUID|SHA256(exact transcript)|starts (ms). "p:" selects phrases.
public record RosaryNarration(String audioUrl, String language, List<Cue> cues, List<ReaderLine> lines) {
    public record Cue(long startMs, String text, String heading, String bead) {}
    // UTF-16 offsets reference the existing body without returning another copy of the transcript.
    public record Section(String title, int start, int end) {}
    private static final java.util.regex.Pattern MYSTERY = java.util.regex.Pattern.compile(
        "^(The (first|second|third|fourth|fifth) mystery|(Primer|Segundo|Tercer|Cuarto|Quinto) misterio|Tajemnica [^:]+):.*",
        java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE);
    private static boolean closing(String t) {
        return t.equals("Together, let us turn to Mary, our Mother.") || t.equals("Dirijámonos juntos a María, nuestra Madre.")
            || t.equals("Zwróćmy się wspólnie do Maryi, naszej Matki.");
    }
    private static String sectionLabel(String lang, boolean opening) {
        return switch (lang) {
            case "pl" -> opening ? "Modlitwy początkowe" : "Modlitwy końcowe";
            case "es" -> opening ? "Oraciones iniciales" : "Oraciones finales";
            default -> opening ? "Opening prayers" : "Closing prayers";
        };
    }
    private static boolean references(String t) {
        return t.startsWith("Scripture for meditation:") || t.startsWith("Pasajes bíblicos para meditar:") || t.startsWith("Pismo Święte do rozważania:");
    }
    public static List<Section> sections(String slug, String lang, String body) {
        if (!guided(slug) || body == null) return List.of();
        List<Section> sections = new ArrayList<>();
        var lines = java.util.regex.Pattern.compile("(?m)^[^\\r\\n]+").matcher(body);
        String title = sectionLabel(lang,true);
        int start = 0;
        while (lines.find()) {
            String line = lines.group().strip();
            boolean isClosing = closing(line);
            if (!isClosing && !references(line) && !MYSTERY.matcher(line).matches()) continue;
            if (lines.start() > start) sections.add(new Section(title,start,lines.start()));
            title = isClosing ? sectionLabel(lang,false) : line;
            start = isClosing ? lines.start() : lines.end();
        }
        if (sections.isEmpty()) return List.of(); // A custom freeform transcript remains readable as written.
        sections.add(new Section(title,start,body.length()));
        return List.copyOf(sections);
    }
    public static boolean guided(String slug) {
        return slug != null && slug.matches("rosary_(joyful|sorrowful|glorious|luminous)_mysteries");
    }
    public static String digest(String body) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    public record Unit(String text, int start, int end, String heading, String bead) {}
    // Offsets are UTF-16 in the exact published body on Java, Swift/NSString and Kotlin.
    public record ReaderLine(int start, int end, Integer cue, Integer section, String title) {}
    private static final java.util.regex.Pattern BREAK = java.util.regex.Pattern.compile("\\r?\\n[\\t ]*\\r?\\n");
    private static final java.util.regex.Pattern PHRASE = java.util.regex.Pattern.compile("(?<=[.!?;:…])\\s+");
    public static List<Unit> units(String body,String lang,boolean phrases) {
        var paragraphs=new ArrayList<Unit>();
        String heading=sectionLabel(lang,true);
        int off=0;
        for(String raw:BREAK.split(body,-1)) {
            int start=body.indexOf(raw,off); // raw can be empty between adjacent paragraph separators
            var text=raw.strip();
            off=start+raw.length();
            if(references(text)) break;
            if(text.isEmpty()) continue;
            if(MYSTERY.matcher(text).matches()) heading=text;
            else if(closing(text)) heading=sectionLabel(lang,false);
            int pos=start+raw.indexOf(text);
            paragraphs.add(new Unit(text,pos,pos+text.length(),heading,""));
        }
        var result=new ArrayList<Unit>();
        for(int i=0;i<paragraphs.size();i++) {
            var p=paragraphs.get(i);
            String bead="", t=p.text();
            if(t.startsWith("Hail Mary,") || t.startsWith("Dios te salve, María,") || t.startsWith("Zdrowaś Maryjo,")) {
                int first=i,last=i;
                while(first>0 && paragraphs.get(first-1).text().equals(t)) first--;
                while(last+1<paragraphs.size() && paragraphs.get(last+1).text().equals(t)) last++;
                bead=(i-first+1)+" / "+(last-first+1);
            }
            int cursor=p.start();
            for(String part: phrases && !MYSTERY.matcher(t).matches() ? PHRASE.split(t) : new String[]{t}) {
                int start=body.indexOf(part,cursor); cursor=start+part.length();
                result.add(new Unit(part,start,cursor,p.heading(),bead));
            }
        }
        return result;
    }
    private static List<ReaderLine> lines(String body,List<Section> sections,List<Unit> units) {
        var result=new ArrayList<ReaderLine>(); int cue=0;
        var groups=sections.isEmpty()?List.of(new Section("",0,body.length())):sections;
        for(int i=0;i<groups.size();i++) {
            var s=groups.get(i);
            Integer headingCue=null;
            if(cue<units.size() && units.get(cue).end()<=s.start() && units.get(cue).text().equals(s.title())) headingCue=cue++;
            if(!s.title().isEmpty()) result.add(new ReaderLine(s.start(),s.start(),headingCue,i,s.title()));
            int pos=s.start();
            while(cue<units.size() && units.get(cue).start()<s.end()) {
                var u=units.get(cue);
                if(u.start()<pos || u.end()>s.end()) return List.of(); // custom section splits a cue
                if(!body.substring(pos,u.start()).isBlank()) result.add(new ReaderLine(pos,u.start(),null,null,null));
                result.add(new ReaderLine(u.start(),u.end(),cue++,null,null)); pos=u.end();
            }
            if(!body.substring(pos,s.end()).isBlank()) result.add(new ReaderLine(pos,s.end(),null,null,null));
        }
        return cue==units.size()?result:List.of();
    }
    public static RosaryNarration resolve(String base, String slug, String lang, String asset, String config, String body) {
        if (!guided(slug) || asset == null || config == null || body == null || body.isBlank()) return null;
        String[] parts = config.split("\\|", -1);
        if (!asset.equals(parts[0])) return null;
        String url=base.replaceAll("/$","")+"/content/prayers/"+slug+"/narration/"+lang+"/"+asset;
        var untimed=new RosaryNarration(url,lang,List.of(),List.of());
        if(parts.length!=3 || !digest(body).equals(parts[1])) return untimed;
        boolean phrases=parts[2].startsWith("p:");
        String[] times=(phrases?parts[2].substring(2):parts[2]).split(",",-1);
        var spoken=units(body,lang,phrases);
        if(times.length!=spoken.size()) return untimed;
        var cues=new ArrayList<Cue>(); long previous=-1;
        for(int i=0;i<times.length;i++) {
            long ms;
            try { ms=Long.parseLong(times[i]); } catch(NumberFormatException ex) {return untimed;}
            if(ms<=previous || ms>86_400_000) return untimed;
            previous=ms; var u=spoken.get(i);
            cues.add(new Cue(ms,u.text(),u.heading(),u.bead()));
        }
        var rows=lines(body,sections(slug,lang,body),spoken);
        // A custom free-form layout must not lose text when a heading intersects a timed phrase.
        if(rows.isEmpty()) rows=lines(body,List.of(),spoken);
        return new RosaryNarration(url,lang,cues,rows);
    }
}
