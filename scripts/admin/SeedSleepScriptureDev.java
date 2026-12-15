import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.sql.*;
import java.util.*;

/** Inserts only the seven approved DEV drafts; no updates, deletes, or production target. */
public class SeedSleepScriptureDev {
    private static final List<String> SLUGS = List.of("keeper-of-the-night", "at-night-in-the-house-of-the-lord",
        "known-and-held", "my-soul-rests-in-god", "lilies-of-the-field", "peace-i-leave-with-you", "remain-in-my-love");
    private static final String HOST = "sanctuary-dev-db.cwh6808ko1sb.us-east-1.rds.amazonaws.com";
    private static final String REASON = "User-authorized seed: seven Sleep Scripture drafts, 2026-12-02; recordings pending";
    private record Entry(String slug, Properties fields, byte[] cover, String transcript, UUID coverId) {}
    private static byte[] resource(String name) throws IOException {
        try (var in = SeedSleepScriptureDev.class.getResourceAsStream("/" + name)) {
            if (in == null) throw new IOException("Missing import resource: " + name);
            return in.readAllBytes();
        }
    }
    private static String sha(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
    private static long count(Connection db, String sql, Object... args) throws SQLException {
        try (var q = db.prepareStatement(sql)) {
            for (int i=0; i<args.length; i++) q.setObject(i+1,args[i]);
            try (var r=q.executeQuery()) { r.next(); return r.getLong(1); }
        }
    }
    private static void write(Connection db, String sql, Object... args) throws SQLException {
        try (var q=db.prepareStatement(sql)) {
            for (int i=0; i<args.length; i++) q.setObject(i+1,args[i]);
            require(q.executeUpdate()==1,"Expected exactly one inserted row");
        }
    }
    private static void verify(Connection db, Entry e) throws Exception {
        String sql="SELECT title_en,description_en,scripture_reference,bible_translation,transcript_en,kind,status,cover_key,audio_media_id FROM sleep_stories WHERE id=? AND slug=?";
        try (var q=db.prepareStatement(sql)) {
            q.setString(1,"scripture-"+e.slug);q.setString(2,e.slug);
            try (var r=q.executeQuery()) {
                require(r.next(),"Missing draft: "+e.slug);
                String[] expected={e.fields.getProperty("title"),e.fields.getProperty("description"),e.fields.getProperty("reference"),
                    e.fields.getProperty("translation"),e.transcript,"scripture","draft","asset:"+e.coverId};
                for (int i=0;i<expected.length;i++) require(expected[i].equals(r.getString(i+1)),"Draft verification failed: "+e.slug+" column "+(i+1));
                require(r.getObject(9)==null,"Refusing to alter an entry with audio: "+e.slug);
                require(!r.next(),"Duplicate draft");
            }
        }
        try (var q=db.prepareStatement("SELECT content_type,encode(sha256(data),'hex') FROM sleep_media_assets WHERE id=? AND kind='cover'")) {
            q.setObject(1,e.coverId);
            try(var r=q.executeQuery()) { require(r.next() && "image/jpeg".equals(r.getString(1)) && sha(e.cover).equals(r.getString(2)),"Cover verification failed: "+e.slug); }
        }
    }
    public static void main(String[] args) throws Exception {
        boolean apply="yes".equals(System.getenv("IMPORT_APPLY"));
        require("dev".equals(System.getenv("IMPORT_STAGE")),"DEV target required");
        URI uri=URI.create(System.getenv("SANCTUARY_DB_URL").substring(5));
        require(HOST.equals(uri.getHost()) && "/sanctuary".equals(uri.getPath()),"Unexpected database target");
        var entries=new ArrayList<Entry>();
        for(String slug:SLUGS) {
            var fields=new Properties();fields.load(new InputStreamReader(new ByteArrayInputStream(resource("records/"+slug+".properties")),StandardCharsets.UTF_8));
            byte[] cover=resource("covers/"+slug+".jpg");
            String transcript=new String(resource("transcripts/"+slug+".txt"),StandardCharsets.UTF_8).strip();
            require(cover.length>3 && cover.length<=5*1024*1024 && (cover[0]&255)==255 && (cover[1]&255)==216,"Invalid cover");
            require(sha(cover).equals(fields.getProperty("coverSha256")),"Cover hash mismatch");
            require(!transcript.isBlank() && sha(transcript.getBytes(StandardCharsets.UTF_8)).equals(fields.getProperty("transcriptSha256")),"Transcript hash mismatch");
            UUID id=UUID.nameUUIDFromBytes(("sanctuary:scripture:2026-12-02:"+slug+":cover").getBytes(StandardCharsets.UTF_8));
            entries.add(new Entry(slug,fields,cover,transcript,id));
        }
        var ca=Files.createTempFile("rds-root-", ".pem");Files.write(ca,resource("rds-ca.pem"));
        var props=new Properties();props.setProperty("user",System.getenv("SANCTUARY_DB_USERNAME"));props.setProperty("password",System.getenv("SANCTUARY_DB_PASSWORD"));
        props.setProperty("sslmode","verify-full");props.setProperty("sslrootcert",ca.toString());props.setProperty("connectTimeout","15");props.setProperty("socketTimeout","90");
        Class.forName("org.postgresql.Driver");
        String url="jdbc:postgresql://"+HOST+":5432/sanctuary";
        try(var db=DriverManager.getConnection(url,props)) {
            db.setAutoCommit(false);
            try {
                try(var q=db.createStatement()) { q.execute("SET LOCAL lock_timeout='5s'");q.execute("SET LOCAL statement_timeout='60s'"); }
                if(apply) try(var q=db.createStatement()) { q.execute("SELECT pg_advisory_xact_lock(12022026,7)"); }
                int present=0;
                for(var e:entries) {
                    long n=count(db,"SELECT count(*) FROM sleep_stories WHERE id=? OR slug=?","scripture-"+e.slug,e.slug);
                    require(n<=1,"Conflicting id/slug: "+e.slug);
                    if(n==1) { verify(db,e);present++; }
                    else require(count(db,"SELECT count(*) FROM sleep_media_assets WHERE id=?",e.coverId)==0,"Existing cover id collision");
                }
                require(present==0 || present==7,"Partial existing import; no records changed");
                long visibleBefore=count(db,"SELECT count(*) FROM sleep_stories WHERE status IN ('coming_soon','published')");
                if(apply && present==0) {
                    String actor=System.getenv("IMPORT_ACTOR");require(actor!=null && !actor.isBlank(),"Import actor required");
                    for(int i=0;i<entries.size();i++) {
                        var e=entries.get(i);var f=e.fields;
                        write(db,"INSERT INTO sleep_media_assets(id,kind,content_type,data,created_by) VALUES(?,'cover','image/jpeg',?,?)",e.coverId,e.cover,actor);
                        write(db,"INSERT INTO admin_content_audit(actor_sub,entity,record_id,reason,after_value) VALUES(?,'sleep-media',?,?,jsonb_build_object('kind','cover','bytes',?::int,'sha256',?::text))",actor,e.coverId.toString(),REASON,e.cover.length,sha(e.cover));
                        write(db,"INSERT INTO sleep_stories(id,slug,title_en,description_en,scripture_reference,bible_translation,transcript_en,kind,status,cover_key,sort_order,image_url,audio_url) VALUES(?,?,?,?,?,?,?,'scripture','draft',?,?, '', '')",
                            "scripture-"+e.slug,e.slug,f.getProperty("title"),f.getProperty("description"),f.getProperty("reference"),f.getProperty("translation"),e.transcript,"asset:"+e.coverId,100+i);
                        write(db,"INSERT INTO admin_content_audit(actor_sub,entity,record_id,reason,before_value,after_value) SELECT ?,'sleep-stories',id,?,NULL,jsonb_build_object('values',to_jsonb(s),'links','{}'::jsonb) FROM sleep_stories s WHERE id=?",actor,REASON,"scripture-"+e.slug);
                        verify(db,e);
                    }
                    require(visibleBefore==count(db,"SELECT count(*) FROM sleep_stories WHERE status IN ('coming_soon','published')"),"Public catalog changed unexpectedly");
                    db.commit();
                } else db.rollback();
                if(apply) for(var e:entries) verify(db,e);
                System.out.println("SANCTUARY_CONTENT_IMPORT_RESULT {\"stage\":\"dev\",\"mode\":\""+(apply?"apply":"validate")+"\",\"entries\":7,\"inserted\":"+(apply && present==0?7:0)+",\"covers\":7,\"status\":\"draft\",\"audio\":false,\"publicCatalogUnchanged\":true,\"verified\":true}");
                for(var e:entries) System.out.println("VERIFIED_DRAFT "+e.slug+" cover="+e.coverId+" sha256="+sha(e.cover));
            } catch(Exception exception) { db.rollback();throw exception; }
        } finally { Files.deleteIfExists(ca); }
    }
}
