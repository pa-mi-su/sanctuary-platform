import java.io.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.security.*;
import java.sql.*;
import java.util.*;

/** Operator-run DEV-only copy/readback. Uses the deployed application's S3 library classes. */
public class CopySharedLibraryDev {
    static final String BUCKET="sanctuary-shared-content-160885294528-use1";
    static final String DB="jdbc:postgresql://sanctuary-dev-db.cwh6808ko1sb.us-east-1.rds.amazonaws.com:5432/sanctuary";
    static Object objects,library,json;
    static int mediaFiles;
    static long mediaBytes;
    static String mode;
    static Object invoke(Object target,String name,Class<?>[] types,Object... args) throws Exception {
        return target.getClass().getMethod(name,types).invoke(target,args);
    }
    static String hash(byte[] bytes) throws Exception {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}
    static Object get(String key) throws Exception {return invoke(objects,"get",new Class[]{String.class},key);}
    static byte[] data(Object object) throws Exception {return (byte[])invoke(object,"bytes",new Class[]{});}
    static void copy(UUID id,String kind,String type,byte[] bytes) throws Exception {
        String key="sleep/media/"+kind+"/"+id;
        Object existing=get(key);
        if(existing==null && mode.equals("copy"))invoke(objects,"put",new Class[]{String.class,byte[].class,String.class,String.class},key,bytes,type,null);
        var verified=get(key);
        if(verified==null || !type.equals(invoke(verified,"type",new Class[]{})) || !Arrays.equals(bytes,data(verified)))throw new IllegalStateException("Media byte verification failed");
        mediaFiles++;mediaBytes+=bytes.length;
        System.out.println("VERIFIED_SHARED_MEDIA "+kind+" "+id+" bytes="+bytes.length+" sha256="+hash(bytes));
    }
    static void asset(Connection db,UUID id,String kind) throws Exception {
        try(var stmt=db.prepareStatement("SELECT content_type,data FROM sleep_media_assets WHERE id=? AND kind=?")) {
            stmt.setObject(1,id);stmt.setString(2,kind);
            try(var rs=stmt.executeQuery()) {if(!rs.next())throw new IllegalStateException("Missing source media");copy(id,kind,rs.getString(1),rs.getBytes(2));}
        }
    }
    public static void main(String[] args) {
        try {run();}catch(Throwable failure) {
            while(failure instanceof InvocationTargetException && failure.getCause()!=null)failure=failure.getCause();
            System.err.println("SHARED_COPY_FAILED "+failure.getClass().getSimpleName());System.exit(1);
        }
    }
    @SuppressWarnings("unchecked") static void run() throws Exception {
        mode=System.getenv("SHARED_COPY_MODE");
        if(!Set.of("copy","verify").contains(mode) || !"dev".equals(System.getenv("SHARED_COPY_STAGE")) || !BUCKET.equals(System.getenv("SANCTUARY_SHARED_CONTENT_BUCKET")) || !DB.equals(System.getenv("SANCTUARY_DB_URL")))throw new IllegalStateException("DEV-only guard failed");
        ClassLoader loader=CopySharedLibraryDev.class.getClassLoader();
        try(var ca=loader.getResourceAsStream("rds-ca.pem")){Files.copy(ca,Path.of("/tmp/shared-copy-rds.pem"),StandardCopyOption.REPLACE_EXISTING);}
        Class.forName("org.postgresql.Driver");
        Class<?> objectClass=loader.loadClass("app.sanctuary.api.content.shared.SharedContentObjects"),jsonClass=loader.loadClass("com.fasterxml.jackson.databind.ObjectMapper");
        objects=objectClass.getConstructor(String.class,boolean.class,String.class).newInstance(BUCKET,false,"us-east-1");json=jsonClass.getConstructor().newInstance();
        library=loader.loadClass("app.sanctuary.api.content.shared.SharedSleepLibrary").getConstructor(objectClass,jsonClass).newInstance(objects,json);
        try(var db=DriverManager.getConnection(DB+"?sslmode=verify-full&sslrootcert=/tmp/shared-copy-rds.pem&connectTimeout=15&socketTimeout=120",System.getenv("SANCTUARY_DB_USERNAME"),System.getenv("SANCTUARY_DB_PASSWORD"))) {
            db.setReadOnly(true);db.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);db.setAutoCommit(false);
            String fingerprint;
            try(var stmt=db.createStatement();var rs=stmt.executeQuery("SELECT md5(coalesce(string_agg((to_jsonb(s)-'created_at'-'updated_at')::text,'' ORDER BY id),'')) FROM sleep_stories s")){rs.next();fingerprint=rs.getString(1);}
            var rows=new ArrayList<Map<String,Object>>();
            try(var stmt=db.createStatement();var rs=stmt.executeQuery("SELECT * FROM sleep_stories ORDER BY sort_order,id")) {
                while(rs.next()) {var row=new LinkedHashMap<String,Object>();var meta=rs.getMetaData();for(int i=1;i<=meta.getColumnCount();i++){String name=meta.getColumnName(i);if(!Set.of("created_at","updated_at").contains(name))row.put(name,rs.getObject(i));}rows.add(row);}
            }
            if(rows.size()<13)throw new IllegalStateException("Incomplete source collection");
            var ready=(Map<String,Object>)invoke(library,"status",new Class[]{});
            if(mode.equals("copy") && Boolean.TRUE.equals(ready.get("ready")))throw new IllegalStateException("Shared catalog already exists; no overwrite allowed");
            Set<UUID> copied=new HashSet<>();
            for(var row:rows) {
                String cover=Objects.toString(row.get("cover_key"),"");
                if(!cover.isBlank()) {
                    if(cover.startsWith("asset:")){UUID id=UUID.fromString(cover.substring(6));if(copied.add(id))asset(db,id,"cover");}
                    else {try(var in=loader.getResourceAsStream("sleep-covers/"+cover+".jpg")){if(in==null)throw new IllegalStateException("Missing built-in cover");byte[] bytes=in.readAllBytes();UUID id=UUID.nameUUIDFromBytes(MessageDigest.getInstance("SHA-256").digest(bytes));if(copied.add(id))copy(id,"cover","image/jpeg",bytes);row.put("cover_key","asset:"+id);}}
                }
                Object audio=row.get("audio_media_id");if(audio!=null){UUID id=UUID.fromString(audio.toString());if(copied.add(id))asset(db,id,"audio");row.put("audio_media_id",id.toString());}
                if((!Objects.toString(row.get("audio_url"),"").isBlank()&&audio==null)||(cover.isBlank()&&!Objects.toString(row.get("image_url"),"").isBlank()))throw new IllegalStateException("External media requires review");
                row.put("image_url","");row.put("audio_url","");
            }
            if(mode.equals("copy"))invoke(library,"initialize",new Class[]{List.class,String.class,String.class},rows,System.getenv("SHARED_COPY_ACTOR"),fingerprint);
            var catalogObject=get("sleep/catalog.json");
            Map<String,Object> catalog=(Map<String,Object>)invoke(json,"readValue",new Class[]{byte[].class,Class.class},data(catalogObject),Map.class);
            if(!fingerprint.equals(catalog.get("sourceFingerprint")))throw new IllegalStateException("Source fingerprint mismatch");
            var entries=(List<Map<String,Object>>)catalog.get("entries");if(entries.size()!=rows.size())throw new IllegalStateException("Catalog count mismatch");
            int scripture=0,stories=0,audioCount=0,published=0,drafts=0;
            for(var expected:rows) {
                var entry=entries.stream().filter(e->e.get("id").equals(expected.get("id"))).findFirst().orElseThrow();
                var actual=(Map<String,Object>)invoke(json,"readValue",new Class[]{byte[].class,Class.class},data(get(entry.get("draft").toString())),Map.class);
                for(var field:expected.keySet())if(!Objects.equals(expected.get(field),actual.get(field)))throw new IllegalStateException("Content field mismatch: "+field);
                if(expected.get("kind").equals("scripture"))scripture++;else stories++;
                if(expected.get("audio_media_id")!=null)audioCount++;
                String status=expected.get("status").toString();if(status.equals("published"))published++;if(status.equals("draft"))drafts++;
                boolean visible=Set.of("published","coming_soon").contains(status);
                if(visible!=(entry.get("live")!=null))throw new IllegalStateException("Availability mismatch");
            }
            db.rollback();
            String after;
            try(var stmt=db.createStatement();var rs=stmt.executeQuery("SELECT md5(coalesce(string_agg((to_jsonb(s)-'created_at'-'updated_at')::text,'' ORDER BY id),'')) FROM sleep_stories s")){rs.next();after=rs.getString(1);}
            if(!fingerprint.equals(after))throw new IllegalStateException("Source changed during copy; activation prohibited");
            var result=new LinkedHashMap<String,Object>();result.put("mode",mode);result.put("entries",rows.size());result.put("scripture",scripture);result.put("stories",stories);result.put("recordings",audioCount);result.put("published",published);result.put("drafts",drafts);result.put("mediaFiles",mediaFiles);result.put("mediaBytes",mediaBytes);result.put("sourceFingerprint",fingerprint);result.put("catalogSha256",hash(data(catalogObject)));result.put("verified",true);result.put("sourceUnchanged",true);
            System.out.println("SHARED_COPY_RESULT "+invoke(json,"writeValueAsString",new Class[]{Object.class},result));
        } finally {var close=objectClass.getDeclaredMethod("close");close.setAccessible(true);close.invoke(objects);}
    }
}
