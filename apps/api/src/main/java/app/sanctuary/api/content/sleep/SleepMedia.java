package app.sanctuary.api.content.sleep;

import java.io.*;
import java.security.*;
import java.time.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SleepMedia {
    public static final Set<String> COVERS = Set.of("garden-v1","galilee-v1","bethlehem-v1","shepherd-v1","evening-trust-v1","rest-christ-v1");
    private final JdbcTemplate db;
    private final String base;
    private final app.sanctuary.api.content.shared.SharedContentObjects shared;
    public SleepMedia(JdbcTemplate db,String base) {this(db,base,null);}
    @org.springframework.beans.factory.annotation.Autowired
    public SleepMedia(JdbcTemplate db, @Value("${sanctuary.media.public-base-url:https://api.mydailysanctuary.com}") String base, app.sanctuary.api.content.shared.SharedContentObjects shared) { this.db=db; this.base=base.replaceAll("/$", "");this.shared=shared; }
    private String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8))); }
        catch(NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    public boolean audioExists(UUID id) {
        if (shared != null && shared.active()) return shared.mediaExists(id, "audio");
        return Boolean.TRUE.equals(db.queryForObject(
            "SELECT EXISTS(SELECT 1 FROM sleep_media_assets WHERE id=? AND kind='audio')", Boolean.class, id));
    }

    public String url(String key, String subject) {
        if(key==null || key.isBlank()) return "";
        if(shared!=null && shared.active()) {
            if(key.startsWith("cover:asset:"))return base+"/content/sleep-covers/"+UUID.fromString(key.substring(12));
            if(key.startsWith("audio:"))return shared.audioUrl(UUID.fromString(key.substring(6)));
            throw bad("Shared content must reference uploaded media.");
        }
        byte[] random=new byte[32]; new SecureRandom().nextBytes(random);
        String token=Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        db.update("DELETE FROM sleep_media_tickets WHERE expires_at<now()");
        db.update("INSERT INTO sleep_media_tickets(token_hash,media_key,subject,expires_at) VALUES(?,?,?,now()+interval '2 hours')",hash(token),key,subject);
        return base+"/sleep-media/"+token;
    }
    @Transactional
    public Map<String,Object> upload(String actor,String kind,MultipartFile file) {
        return upload(actor,kind,file,false);
    }
    @Transactional
    public Map<String,Object> uploadRosary(String actor,MultipartFile file) {
        if(shared==null || !shared.rosaryActive()) throw bad("Shared Rosary storage is not enabled.");
        return upload(actor,"audio",file,true);
    }
    private Map<String,Object> upload(String actor,String kind,MultipartFile file,boolean sharedRosary) {
        long max=kind.equals("cover")?5L*1024*1024:64L*1024*1024;
        if(!Set.of("cover","audio").contains(kind) || file.isEmpty() || file.getSize()>max) throw bad("Choose a cover up to 5 MB or MP3/M4A audio up to 64 MB.");
        try {
            byte[] bytes=file.getBytes(); String type;
            if(kind.equals("cover")) {
                try(var stream=ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
                    var readers=ImageIO.getImageReaders(stream); if(!readers.hasNext()) throw bad("Choose a JPEG or PNG cover.");
                    var reader=readers.next();
                    try {
                        reader.setInput(stream,true,true); String format=reader.getFormatName().toLowerCase(Locale.ROOT);
                        int w=reader.getWidth(0),h=reader.getHeight(0);
                        if(!Set.of("jpeg","jpg","png").contains(format) || w<1 || h<1 || w>4096 || h>4096 || (long)w*h>16000000) throw bad("Choose a JPEG or PNG up to 4096 pixels and 16 megapixels.");
                        var out=new ByteArrayOutputStream(); String output=format.equals("png")?"png":"jpeg"; if(!ImageIO.write(reader.read(0),output,out)) throw bad("Could not encode the cover."); bytes=out.toByteArray();type="image/"+output;
                    } finally { reader.dispose(); }
                }
                if(bytes.length>max) throw bad("Processed cover exceeds 5 MB.");
            } else {
                boolean mp3=bytes.length>3 && ((bytes[0]=='I' && bytes[1]=='D' && bytes[2]=='3') || ((bytes[0]&255)==255 && (bytes[1]&224)==224));
                boolean m4a=bytes.length>12 && new String(bytes,4,4,java.nio.charset.StandardCharsets.US_ASCII).equals("ftyp");
                if(!mp3 && !m4a) throw bad("Choose an MP3 or M4A recording; the file contents must match the format.");
                type=mp3?"audio/mpeg":"audio/mp4";
            }
            UUID id=UUID.randomUUID();
            if(sharedRosary || (shared!=null && shared.active())) {
                shared.put(app.sanctuary.api.content.shared.SharedContentObjects.mediaKey(id,sharedRosary?"rosary-audio":kind),bytes,type,null);
                return Map.of("id",id.toString(),"coverKey",kind.equals("cover")?"asset:"+id:"");
            }
            db.update("INSERT INTO sleep_media_assets(id,kind,content_type,data,created_by) VALUES(?,?,?,?,?)",id,kind,type,bytes,actor);
            db.update("INSERT INTO admin_content_audit(actor_sub,entity,record_id,reason,after_value) VALUES(?,'sleep-media',?,'Upload private sleep media',jsonb_build_object('kind',?::text,'bytes',?::int))",actor,id.toString(),kind,bytes.length);
            return Map.of("id",id.toString(),"coverKey",kind.equals("cover")?"asset:"+id:"");
        } catch(IOException e) { throw bad("The media file could not be read."); }
    }
    public ResponseEntity<byte[]> read(String token,String range) {
        if(token==null || !token.matches("[A-Za-z0-9_-]{43}")) throw denied();
        var keys=db.queryForList("SELECT media_key FROM sleep_media_tickets WHERE token_hash=? AND expires_at>now()",String.class,hash(token));
        if(keys.isEmpty()) throw denied();
        String key=keys.getFirst();
        if(key.startsWith("cover:")) {
            String cover=key.substring(6);
            if(COVERS.contains(cover)) {
                try(var stream=new ClassPathResource("sleep-covers/"+cover+".jpg").getInputStream()) { return response(stream.readAllBytes(),"image/jpeg",null); }
                catch(IOException e) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
            }
            if(!cover.startsWith("asset:")) throw denied();
            return asset(UUID.fromString(cover.substring(6)),"cover",range);
        }
        if(key.startsWith("audio:")) return asset(UUID.fromString(key.substring(6)),"audio",range);
        throw denied();
    }
    public ResponseEntity<org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody> stream(String token,String range) {
        if(token==null || !token.matches("[A-Za-z0-9_-]{43}")) throw denied();
        var keys=db.queryForList("SELECT media_key FROM sleep_media_tickets WHERE token_hash=? AND expires_at>now()",String.class,hash(token));
        if(keys.isEmpty()) throw denied();
        return streamKey(keys.getFirst(),range);
    }

    /** Caller must first resolve a published Rosary attachment for the requested locale. */
    public ResponseEntity<org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody> publishedRosaryAudio(UUID asset, String range) {
        if (shared != null && shared.active())
            return ResponseEntity.status(HttpStatus.TEMPORARY_REDIRECT).cacheControl(CacheControl.noStore())
                .location(java.net.URI.create(shared.audioUrl(asset))).build();
        return streamKey("audio:"+asset,range);
    }

    private ResponseEntity<org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody> streamKey(String key,String range) {
        ClassPathResource resource=null; UUID assetId=null; String kind; String type; int size;
        if(key.startsWith("cover:") && COVERS.contains(key.substring(6))) {
            resource=new ClassPathResource("sleep-covers/"+key.substring(6)+".jpg");
            try { size=Math.toIntExact(resource.contentLength()); } catch(IOException e) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
            kind="cover";type="image/jpeg";
        } else {
            if(key.startsWith("audio:")) { kind="audio";assetId=UUID.fromString(key.substring(6)); }
            else if(key.startsWith("cover:asset:")) { kind="cover";assetId=UUID.fromString(key.substring(12)); }
            else throw denied();
            var rows=db.queryForList("SELECT content_type,octet_length(data) AS size FROM sleep_media_assets WHERE id=? AND kind=?",assetId,kind);
            if(rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            type=(String)rows.getFirst().get("content_type");size=((Number)rows.getFirst().get("size")).intValue();
        }
        int start=0,end=size-1;boolean partial=range!=null && !range.isBlank();
        if(partial) {
            if(!range.matches("bytes=[0-9]*-[0-9]*") || range.equals("bytes=-")) return ResponseEntity.status(416).header("Content-Range","bytes */"+size).build();
            String[] parts=range.substring(6).split("-",-1);
            try {
                if(parts[0].isEmpty()) { long suffix=Long.parseLong(parts[1]); if(suffix<=0) throw new NumberFormatException(); start=(int)Math.max(0,size-suffix); }
                else { long first=Long.parseLong(parts[0]);if(first>=size) throw new NumberFormatException();start=(int)first;if(!parts[1].isEmpty()) end=(int)Math.min(size-1,Long.parseLong(parts[1])); }
                if(end<start) throw new NumberFormatException();
            } catch(NumberFormatException e) { return ResponseEntity.status(416).header("Content-Range","bytes */"+size).build(); }
        }
        final int first=start,last=end;final UUID id=assetId;final String assetKind=kind;final ClassPathResource file=resource;
        org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody body=output -> {
            if(file!=null) {
                try(var input=file.getInputStream()) {
                    input.skipNBytes(first);int left=last-first+1;byte[] buffer=new byte[Math.min(262144,left)];
                    while(left>0) { int read=input.read(buffer,0,Math.min(left,buffer.length));if(read<0) throw new EOFException();output.write(buffer,0,read);left-=read; }
                }
            } else {
                // Bound each database read to 256 KiB rather than buffering a full recording per listener.
                for(int offset=first;offset<=last;) {
                    int length=Math.min(262144,last-offset+1);
                    byte[] bytes=db.queryForObject("SELECT substring(data FROM ? FOR ?) FROM sleep_media_assets WHERE id=? AND kind=?",byte[].class,offset+1,length,id,assetKind);
                    output.write(bytes);offset+=length;
                }
            }
        };
        var builder=ResponseEntity.status(partial?206:200).contentType(MediaType.parseMediaType(type)).contentLength(last-first+1)
            .cacheControl(CacheControl.noStore()).header("Accept-Ranges","bytes").header("X-Content-Type-Options","nosniff").header("Referrer-Policy","no-referrer");
        if(partial) builder.header("Content-Range","bytes "+first+"-"+last+"/"+size);
        return builder.body(body);
    }
    private ResponseEntity<byte[]> asset(UUID id,String kind,String range) {
        var rows=db.queryForList("SELECT content_type,octet_length(data) AS size FROM sleep_media_assets WHERE id=? AND kind=?",id,kind);
        if(rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        int size=((Number)rows.getFirst().get("size")).intValue(); int start=0,end=size-1;
        if(range!=null && !range.isBlank()) {
            if(!range.matches("bytes=[0-9]*-[0-9]*") || range.equals("bytes=-")) return ResponseEntity.status(416).header("Content-Range","bytes */"+size).build();
            String[] parts=range.substring(6).split("-",-1);
            try {
                if(parts[0].isEmpty()) { long suffix=Long.parseLong(parts[1]);if(suffix<=0) throw new NumberFormatException(); start=(int)Math.max(0,size-suffix); }
                else { long first=Long.parseLong(parts[0]);if(first>=size) throw new NumberFormatException(); start=(int)first;if(!parts[1].isEmpty()) end=(int)Math.min(size-1,Long.parseLong(parts[1])); }
                if(end<start) throw new NumberFormatException();
            } catch(NumberFormatException e) { return ResponseEntity.status(416).header("Content-Range","bytes */"+size).build(); }
        }
        byte[] data=db.queryForObject("SELECT substring(data FROM ? FOR ?) FROM sleep_media_assets WHERE id=? AND kind=?",byte[].class,start+1,end-start+1,id,kind);
        return response(data,(String)rows.getFirst().get("content_type"),range==null || range.isBlank()?null:"bytes "+start+"-"+end+"/"+size);
    }
    private ResponseEntity<byte[]> response(byte[] data,String type,String range) {
        var builder=ResponseEntity.status(range==null?200:206).contentType(MediaType.parseMediaType(type)).cacheControl(CacheControl.noStore())
            .header("Accept-Ranges","bytes").header("X-Content-Type-Options","nosniff").header("Referrer-Policy","no-referrer");
        if(range!=null) builder.header("Content-Range",range);
        return builder.contentLength(data.length).body(data);
    }
    private static ResponseStatusException denied() { return new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Media access expired. Sign in and reopen the recording."); }
    private static ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST,message); }
}
