package app.sanctuary.api.content.dto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

// Publication format: asset UUID alone, or UUID|SHA256(exact transcript)|ordered paragraph starts (ms).
public record RosaryNarration(String audioUrl, String language, List<Cue> cues) {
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
    public static RosaryNarration resolve(String base, String slug, String lang, String asset, String config, String body) {
        if (!guided(slug) || asset == null || config == null || body == null || body.isBlank()) return null;
        String[] parts = config.split("\\|", -1);
        if (!asset.equals(parts[0])) return null;
        String url = base.replaceAll("/$", "") + "/content/prayers/" + slug + "/narration/" + lang + "/" + asset;
        List<Cue> cues = List.of();
        if (parts.length == 3 && digest(body).equals(parts[1])) {
            List<String> spoken = Arrays.stream(body.replace("\r\n","\n").strip().split("\n[ \\t]*\n+"))
                .map(String::strip).filter(s -> !s.isEmpty())
                .takeWhile(s -> !references(s)).toList();
            String[] times = parts[2].split(",", -1);
            if (times.length == spoken.size()) {
                List<Cue> parsed = new ArrayList<>();
                long previous = -1;
                String heading = sectionLabel(lang,true);
                for (int i=0; i<times.length; i++) {
                    long ms;
                    try { ms = Long.parseLong(times[i]); } catch (NumberFormatException ex) { break; }
                    if (ms <= previous || ms > 86_400_000) break;
                    previous = ms;
                    String t = spoken.get(i);
                    if (MYSTERY.matcher(t).matches()) heading = t;
                    else if (closing(t)) heading = sectionLabel(lang,false);
                    String bead = "";
                    if (t.startsWith("Hail Mary,") || t.startsWith("Dios te salve, María,") || t.startsWith("Zdrowaś Maryjo,")) {
                        int first=i, last=i;
                        while(first>0 && spoken.get(first-1).equals(t)) first--;
                        while(last+1<spoken.size() && spoken.get(last+1).equals(t)) last++;
                        bead=(i-first+1)+" / "+(last-first+1);
                    }
                    parsed.add(new Cue(ms,t,heading,bead));
                }
                if (parsed.size()==spoken.size()) cues=List.copyOf(parsed);
            }
        }
        return new RosaryNarration(url,lang,cues);
    }
}
