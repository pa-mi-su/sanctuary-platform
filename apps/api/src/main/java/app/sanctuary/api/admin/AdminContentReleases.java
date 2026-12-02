package app.sanctuary.api.admin;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import app.sanctuary.api.auth.service.AuthFlowException;
import app.sanctuary.api.content.sleep.SleepMedia;

@Service
public class AdminContentReleases {
    static final long MAX_PACKAGE = 512L * 1024 * 1024;
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final AdminContentService content;
    public record Item(Map<String,Object> values) {}
    public record Asset(UUID id, String kind, String contentType, String sha256) {}
    public record Manifest(int format, String name, List<Item> items, List<Asset> media) {}
    public record Download(Path path, String name) {}
    public AdminContentReleases(JdbcTemplate db, ObjectMapper json, AdminContentService content) { this.db=db;this.json=json;this.content=content; }
    private String encode(Object value) { try { return json.writeValueAsString(value); } catch(IOException e) { throw new IllegalStateException(e); } }
    static String hash(byte[] bytes) { try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); } catch(NoSuchAlgorithmException e) { throw new IllegalStateException(e); } }
    @SuppressWarnings("unchecked") private Map<String,Object> values(Map<String,Object> detail) { return (Map<String,Object>) detail.get("values"); }
    private Map<String,Object> detail(String id) {
        if (db.queryForObject("SELECT count(*) FROM sleep_stories WHERE id=?",Integer.class,id)==0) return null;
        return content.detail("sleep-stories",id);
    }
    private static void reason(String reason) { if(reason==null || reason.strip().length()<3 || reason.length()>1000) throw AdminContentService.bad("Enter a release reason between 3 and 1,000 characters."); }
    private void lock() { db.execute("SET LOCAL lock_timeout='5s'"); db.queryForObject("SELECT pg_advisory_xact_lock(739145203)",Object.class); }
    private void audit(String actor, UUID id, String reason, Object before, Object after) {
        db.update("INSERT INTO admin_content_audit(actor_sub,entity,record_id,reason,before_value,after_value) VALUES(?,'content-release',?,?,?::jsonb,?::jsonb)",actor,id.toString(),reason,encode(before),encode(after));
    }
    public Map<String,Object> list() {
        return Map.of("items",db.queryForList("SELECT id,name,state,created_at,applied_at,rolled_back_at,jsonb_array_length(manifest->'items') AS entries FROM admin_content_releases ORDER BY created_at DESC LIMIT 50"));
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Download export(List<String> ids, String name) {
        if(ids==null || ids.isEmpty() || ids.size()>100 || new HashSet<>(ids).size()!=ids.size()) throw AdminContentService.bad("Select between 1 and 100 recordings.");
        if(name==null || name.isBlank() || name.length()>120) throw AdminContentService.bad("Name this content release (up to 120 characters).");
        Path file=null;
        try {
            file=Files.createTempFile("sanctuary-release-",".zip");
            List<Item> items=new ArrayList<>(); List<Asset> assets=new ArrayList<>(); Set<UUID> included=new HashSet<>(); long total=0;
            try(var zip=new ZipOutputStream(Files.newOutputStream(file))) {
                for(String id:ids) {
                    var detail=detail(id); if(detail==null) throw AdminContentService.bad("A selected recording no longer exists. Refresh the library.");
                    var row=new LinkedHashMap<>(values(detail));
                    String cover=Objects.toString(row.get("cover_key"),"");
                    if(!cover.isBlank()) {
                        UUID mediaId;
                        if(cover.startsWith("asset:")) mediaId=UUID.fromString(cover.substring(6));
                        else {
                            if(!SleepMedia.COVERS.contains(cover)) throw AdminContentService.bad("Unknown built-in cover.");
                            byte[] bytes;
                            try(var input=new ClassPathResource("sleep-covers/"+cover+".jpg").getInputStream()) {bytes=input.readAllBytes();}
                            mediaId=UUID.nameUUIDFromBytes(("sanctuary-cover:"+hash(bytes)).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                            if(included.add(mediaId)) { assets.add(new Asset(mediaId,"cover","image/jpeg",hash(bytes))); write(zip,"media/"+mediaId,bytes); total+=bytes.length; }
                        }
                        row.put("cover_key","asset:"+mediaId);
                        if(cover.startsWith("asset:") && included.add(mediaId)) total+=exportAsset(zip,mediaId,"cover",assets);
                    }
                    Object audio=row.get("audio_media_id");
                    if(audio!=null) { UUID mediaId=UUID.fromString(audio.toString()); if(included.add(mediaId)) total+=exportAsset(zip,mediaId,"audio",assets); }
                    if(total>MAX_PACKAGE) throw AdminContentService.bad("This release exceeds 512 MB. Export smaller groups of recordings.");
                    // Old public URLs are not portable private media and are deliberately excluded.
                    row.put("image_url",""); row.put("audio_url","");
                    items.add(new Item(row));
                }
                write(zip,"manifest.json",json.writeValueAsBytes(new Manifest(1,name.strip(),items,assets)));
            }
            return new Download(file,"sanctuary-content-release.zip");
        } catch(IOException e) { if(file!=null) try { Files.deleteIfExists(file); } catch(IOException ignored) {} throw AdminContentService.bad("Could not build the release package."); }
        catch(RuntimeException e) { if(file!=null) try { Files.deleteIfExists(file); } catch(IOException ignored) {} throw e; }
    }
    private long exportAsset(ZipOutputStream zip, UUID id, String kind, List<Asset> assets) throws IOException {
        var rows=db.queryForList("SELECT kind,content_type,data FROM sleep_media_assets WHERE id=?",id);
        if(rows.isEmpty() || !kind.equals(rows.getFirst().get("kind"))) throw AdminContentService.bad("A linked media file is missing.");
        var row=rows.getFirst(); byte[] bytes=(byte[])row.get("data");
        assets.add(new Asset(id,kind,row.get("content_type").toString(),hash(bytes)));write(zip,"media/"+id,bytes);return bytes.length;
    }
    private static void write(ZipOutputStream zip,String name,byte[] bytes) throws IOException { zip.putNextEntry(new ZipEntry(name));zip.write(bytes);zip.closeEntry(); }
    private byte[] read(ZipFile zip,String path,int limit) throws IOException {
        var entry=zip.getEntry(path); if(entry==null || entry.isDirectory()) throw AdminContentService.bad("Release package is missing "+path);
        try(var stream=zip.getInputStream(entry)) { byte[] bytes=stream.readNBytes(limit+1);if(bytes.length>limit) throw AdminContentService.bad("A release file exceeds its size limit.");return bytes; }
    }
    @Transactional
    public Map<String,Object> preview(String actor, MultipartFile upload) {
        if(upload.isEmpty() || upload.getSize()>MAX_PACKAGE) throw AdminContentService.bad("Choose a content-release ZIP up to 512 MB.");
        Path file=null;
        try {
            file=Files.createTempFile("sanctuary-release-review-",".zip");upload.transferTo(file);
            try(var zip=new ZipFile(file.toFile())) {
                Manifest manifest=json.readValue(read(zip,"manifest.json",4*1024*1024),Manifest.class);
                validate(manifest);
                Set<String> allowed=new HashSet<>(Set.of("manifest.json"));manifest.media().forEach(a->allowed.add("media/"+a.id()));
                var entries=zip.entries();Set<String> seen=new HashSet<>();
                while(entries.hasMoreElements()) { String path=entries.nextElement().getName(); if(!allowed.contains(path) || !seen.add(path)) throw AdminContentService.bad("Unexpected or duplicate file in release package."); }
                UUID release=UUID.randomUUID(); Map<String,Object> before=new LinkedHashMap<>();
                for(var item:manifest.items()) {
                    String id=item.values().get("id").toString();
                    if(db.queryForObject("SELECT count(*) FROM sleep_stories WHERE slug=? AND id<>?",Integer.class,item.values().get("slug"),id)>0) throw conflict("A different recording already uses this slug. Resolve the identifier conflict before importing.");
                    before.put(id,detail(id));
                }
                db.update("INSERT INTO admin_content_releases(id,name,state,manifest,before_snapshot,created_by) VALUES(?,?,'preview',?::jsonb,?::jsonb,?)",release,manifest.name(),encode(manifest),encode(before),actor);
                long total=0;
                for(var asset:manifest.media()) {
                    byte[] bytes=read(zip,"media/"+asset.id(),asset.kind().equals("cover")?5*1024*1024:64*1024*1024);
                    total+=bytes.length;if(total>MAX_PACKAGE || bytes.length==0 || !hash(bytes).equals(asset.sha256())) throw AdminContentService.bad("Media checksum mismatch or package too large.");
                    db.update("INSERT INTO admin_release_media(release_id,id,kind,content_type,sha256,data) VALUES(?,?,?,?,?,?)",release,asset.id(),asset.kind(),asset.contentType(),asset.sha256(),bytes);
                    checkAsset(asset,bytes);
                }
                audit(actor,release,"Review content release: "+manifest.name(),null,Map.of("name",manifest.name(),"entries",manifest.items().size(),"state","preview"));
                return review(release);
            }
        } catch(IOException | IllegalArgumentException e) { throw AdminContentService.bad("Invalid content-release package. Use a ZIP exported by Sanctuary Admin."); }
        finally { if(file!=null) try { Files.deleteIfExists(file); } catch(IOException ignored) {} }
    }
    private void validate(Manifest m) {
        if(m==null || m.format()!=1 || m.name()==null || m.name().isBlank() || m.name().length()>120 || m.items()==null || m.items().isEmpty() || m.items().size()>100 || m.media()==null || m.media().size()>200) throw AdminContentService.bad("Unsupported content-release manifest.");
        Set<String> fields=new HashSet<>();content.fields("sleep-stories").forEach(f->fields.add(f.name()));
        Set<String> ids=new HashSet<>(),slugs=new HashSet<>();Set<UUID> linked=new HashSet<>();Map<UUID,String> kinds=new HashMap<>();
        for(var a:m.media()) {
            if(a==null || a.id()==null || kinds.put(a.id(),a.kind())!=null || !Set.of("cover","audio").contains(Objects.toString(a.kind(),"")) || a.contentType()==null || !(a.kind().equals("cover")?Set.of("image/jpeg","image/png"):Set.of("audio/mpeg","audio/mp4")).contains(a.contentType()) || a.sha256()==null || !a.sha256().matches("[a-f0-9]{64}")) throw AdminContentService.bad("Invalid media manifest.");
        }
        for(var item:m.items()) {
            if(item==null) throw AdminContentService.bad("Invalid recording manifest.");
            var v=item.values();if(v==null || !fields.equals(v.keySet())) throw AdminContentService.bad("Release schema differs from this server. Deploy matching API versions first.");
            String id=Objects.toString(v.get("id"),""),slug=Objects.toString(v.get("slug"),"");
            if(!id.matches("[A-Za-z0-9_-]{1,200}") || !slug.matches("[A-Za-z0-9_-]{1,200}") || !ids.add(id) || !slugs.add(slug) || Objects.toString(v.get("title_en"),"").isBlank()) throw AdminContentService.bad("Invalid or duplicate recording identifiers.");
            if(!Set.of("draft","coming_soon","published","archived").contains(Objects.toString(v.get("status"),"")) || !Set.of("story","scripture").contains(Objects.toString(v.get("kind"),""))) throw AdminContentService.bad("Invalid recording kind or availability.");
            String cover=Objects.toString(v.get("cover_key"),"");
            if(!cover.isBlank()) { if(!cover.startsWith("asset:")) throw AdminContentService.bad("Release covers must be included in the package.");UUID a=UUID.fromString(cover.substring(6));if(!"cover".equals(kinds.get(a))) throw AdminContentService.bad("Missing cover asset.");linked.add(a); }
            if(v.get("audio_media_id")!=null) {UUID a=UUID.fromString(v.get("audio_media_id").toString());if(!"audio".equals(kinds.get(a))) throw AdminContentService.bad("Missing audio asset.");linked.add(a);}
            if(!Objects.toString(v.get("image_url"),"").isEmpty() || !Objects.toString(v.get("audio_url"),"").isEmpty()) throw AdminContentService.bad("External media URLs are not supported in content releases.");
        }
        if(!linked.equals(kinds.keySet())) throw AdminContentService.bad("Release contains unrelated media.");
    }
    private void checkAsset(Asset asset,byte[] bytes) {
        var existing=db.queryForList("SELECT kind,content_type,data FROM sleep_media_assets WHERE id=?",asset.id());
        if(!existing.isEmpty()) {var row=existing.getFirst();if(!asset.kind().equals(row.get("kind")) || !asset.contentType().equals(row.get("content_type")) || !hash((byte[])row.get("data")).equals(hash(bytes))) throw conflict("A media ID already exists with different contents. Export a fresh release.");}
    }
    private Map<String,Object> release(UUID id,boolean locked) {
        var rows=db.queryForList("SELECT id,name,state,manifest::text,before_snapshot::text,after_versions::text FROM admin_content_releases WHERE id=?"+(locked?" FOR UPDATE":""),id);
        if(rows.isEmpty()) throw AdminContentService.bad("Content release not found.");return rows.getFirst();
    }
    private <T> T decode(Object raw,Class<T> type) {try {return json.readValue(raw.toString(),type);} catch(IOException e) {throw new IllegalStateException(e);} }
    private Map<String,Object> map(Object raw) {try {return json.readValue(raw.toString(),new TypeReference<LinkedHashMap<String,Object>>(){});} catch(IOException e) {throw new IllegalStateException(e);} }
    private Map<String,Object> target(Item item,Map<String,Object> before) {
        var values=new LinkedHashMap<>(item.values());values.put("status",before==null?"draft":values(before).get("status"));return values;
    }
    public Map<String,Object> review(UUID id) {
        var release=release(id,false);var manifest=decode(release.get("manifest"),Manifest.class);var before=map(release.get("before_snapshot"));List<Object> rows=new ArrayList<>();
        for(var item:manifest.items()) {
            String key=item.values().get("id").toString();@SuppressWarnings("unchecked") var previous=(Map<String,Object>)before.get(key);var target=target(item,previous);List<Object> changes=new ArrayList<>();
            for(var field:target.keySet()) {Object old=previous==null?null:values(previous).get(field);if(!Objects.equals(encode(old),encode(target.get(field)))) changes.add(Map.of("field",field,"before",Objects.toString(old,""),"after",Objects.toString(target.get(field),"")));}
            rows.add(Map.of("id",key,"title",item.values().get("title_en"),"action",previous==null?"Create draft":changes.isEmpty()?"Unchanged":"Update","sourceStatus",item.values().get("status"),"targetStatus",target.get("status"),"changes",changes,"hasAudio",item.values().get("audio_media_id")!=null));
        }
        return Map.of("id",id,"name",manifest.name(),"state",release.get("state"),"items",rows,"mediaCount",manifest.media().size());
    }
    @Transactional
    public Map<String,Object> apply(String actor,UUID id,String reason) {
        reason(reason);lock();var release=release(id,true);if(!"preview".equals(release.get("state"))) throw conflict("This release has already been applied.");
        var manifest=decode(release.get("manifest"),Manifest.class);var before=map(release.get("before_snapshot"));
        for(var item:manifest.items()) {String key=item.values().get("id").toString();var now=detail(key);@SuppressWarnings("unchecked") var old=(Map<String,Object>)before.get(key);if(old==null?now!=null:now==null || !Objects.equals(old.get("version"),now.get("version"))) throw conflict("Content changed after preview. Upload the package again to review fresh differences.");}
        for(var asset:manifest.media()) {byte[] bytes=db.queryForObject("SELECT data FROM admin_release_media WHERE release_id=? AND id=?",byte[].class,id,asset.id());checkAsset(asset,bytes);db.update("INSERT INTO sleep_media_assets(id,kind,content_type,data,created_by) VALUES(?,?,?,?,?) ON CONFLICT(id) DO NOTHING",asset.id(),asset.kind(),asset.contentType(),bytes,actor);checkAsset(asset,bytes);}
        Map<String,Object> versions=new LinkedHashMap<>();
        for(var item:manifest.items()) {String key=item.values().get("id").toString();@SuppressWarnings("unchecked") var old=(Map<String,Object>)before.get(key);var saved=content.save(actor,"sleep-stories",old==null?"":key,new AdminContentService.Save(target(item,old),old==null?"":old.get("version").toString(),recordReason("Release",id,reason),Map.of()),old==null);versions.put(key,saved.get("version"));}
        db.update("UPDATE admin_content_releases SET state='applied',after_versions=?::jsonb,applied_at=now() WHERE id=?",encode(versions),id);
        db.update("DELETE FROM admin_release_media WHERE release_id=?",id);
        audit(actor,id,reason,Map.of("state","preview"),Map.of("name",manifest.name(),"state","applied"));return review(id);
    }
    @Transactional
    public Map<String,Object> discard(String actor,UUID id) {
        lock();var release=release(id,true);if(!"preview".equals(release.get("state"))) throw conflict("Only an unapplied preview can be discarded.");
        db.update("DELETE FROM admin_release_media WHERE release_id=?",id);
        db.update("UPDATE admin_content_releases SET state='discarded' WHERE id=?",id);
        audit(actor,id,"Discard unapplied content release",Map.of("state","preview"),Map.of("state","discarded"));return review(id);
    }
    @Transactional
    public Map<String,Object> rollback(String actor,UUID id,String reason) {
        reason(reason);lock();var release=release(id,true);if(!"applied".equals(release.get("state"))) throw conflict("Only an applied release can be rolled back.");
        var versions=map(release.get("after_versions"));var before=map(release.get("before_snapshot"));
        for(var key:versions.keySet()) {var now=detail(key);if(now==null || !Objects.equals(now.get("version"),versions.get(key))) throw conflict("A recording changed after this release. Rollback stopped to preserve that edit.");}
        for(var key:versions.keySet()) {@SuppressWarnings("unchecked") var old=(Map<String,Object>)before.get(key);var now=detail(key);var restored=new LinkedHashMap<>(values(old==null?now:old));if(old==null) restored.put("status","archived");content.save(actor,"sleep-stories",key,new AdminContentService.Save(restored,versions.get(key).toString(),recordReason("Rollback",id,reason),Map.of()),false);}
        db.update("UPDATE admin_content_releases SET state='rolled_back',rolled_back_at=now() WHERE id=?",id);audit(actor,id,reason,Map.of("state","applied"),Map.of("state","rolled_back"));return review(id);
    }
    private static String recordReason(String action, UUID id, String reason) {
        String prefix=action+" "+id+": ";
        return prefix+reason.substring(0,Math.min(reason.length(),1000-prefix.length()));
    }
    private static AuthFlowException conflict(String message) {return new AuthFlowException(HttpStatus.CONFLICT,message);}
}
