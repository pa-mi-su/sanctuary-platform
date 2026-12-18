package app.sanctuary.api.content.shared;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.time.Instant;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import app.sanctuary.api.auth.service.AuthFlowException;

/** The index points to immutable revisions; a draft never replaces the live pointer. */
@Service
public class SharedSleepLibrary {
    public static final String INDEX="sleep/catalog.json";
    public record Entry(String id,String slug,String title,String kind,int order,String draft,String live,String version,String updatedAt) {}
    public record Event(String id,String title,String action,String reason,String actor,String revision,String at) {}
    public record Catalog(int format,List<Entry> entries,List<Event> history,String sourceFingerprint) {}
    private record Snapshot(Catalog catalog,String etag) {}
    private final SharedContentObjects objects;
    private final ObjectMapper json;
    private final Map<String,Map<String,Object>> revisions=new ConcurrentHashMap<>();
    private static final Set<String> FIELDS=Set.of("id","slug","title_en","title_es","title_pl","image_url","audio_url","status","sort_order","kind","scripture_reference","bible_translation","transcript_en","transcript_es","transcript_pl","cover_key","audio_media_id","description_en","description_es","description_pl");
    public SharedSleepLibrary(SharedContentObjects objects,ObjectMapper json) {this.objects=objects;this.json=json;}
    @jakarta.annotation.PostConstruct
    void verifyActiveStorage() {if(active())snapshot(true);}
    public boolean active() {return objects.active();}
    public boolean configured() {return objects.configured();}
    private byte[] encode(Object value) {try{return json.writeValueAsBytes(value);}catch(Exception e){throw new IllegalStateException(e);}}
    private Snapshot snapshot(boolean required) {
        var data=objects.get(INDEX);
        if(data==null) {if(required)throw SharedContentObjects.unavailable();return null;}
        try {var catalog=json.readValue(data.bytes(),Catalog.class);if(catalog.format()!=1)throw SharedContentObjects.unavailable();return new Snapshot(catalog,data.etag());}
        catch(java.io.IOException e) {throw SharedContentObjects.unavailable();}
    }
    private Map<String,Object> revision(String key) {
        if(key==null)return null;
        return new LinkedHashMap<>(revisions.computeIfAbsent(key,k->{
            var data=objects.get(k);if(data==null)throw SharedContentObjects.unavailable();
            try {if(revisions.size()>500)revisions.clear();return json.readValue(data.bytes(),new TypeReference<LinkedHashMap<String,Object>>(){});}
            catch(java.io.IOException e){throw SharedContentObjects.unavailable();}
        }));
    }
    public List<Map<String,Object>> live() {
        return snapshot(true).catalog().entries().stream().filter(e->e.live()!=null)
            .map(e->revision(e.live())).sorted(Comparator.<Map<String,Object>>comparingInt(v->((Number)v.get("sort_order")).intValue()).thenComparing(v->v.get("id").toString())).toList();
    }
    public Map<String,Object> list(String query,int page) {return list(query,page,"all");}
    public Map<String,Object> list(String query,int page,String filter) {
        if(!Set.of("all","draft","published","coming_soon","archived","audio_needed").contains(filter))throw bad("Unknown library filter.");
        String match=query.toLowerCase(Locale.ROOT);
        var matched=snapshot(true).catalog().entries().stream().filter(e->(e.title()+" "+e.id()).toLowerCase(Locale.ROOT).contains(match))
            .sorted(Comparator.comparing(Entry::title).thenComparing(Entry::id)).map(e->{
                var row=revision(e.draft());var live=revision(e.live());
                row.put("title",row.get("title_en"));row.put("has_published_version",live!=null);
                row.put("live_status",live==null?"":live.get("status"));
                row.put("pending_changes",e.live()!=null&&!e.draft().equals(e.live())&&row.get("status").equals("draft"));
                return row;
            }).toList();
        var counts=new LinkedHashMap<String,Long>();
        for(String key:List.of("all","draft","published","coming_soon","archived","audio_needed"))counts.put(key,matched.stream().filter(row->matchesFilter(row,key)).count());
        var selected=matched.stream().filter(row->matchesFilter(row,filter)).skip(page*20L).limit(21).toList();
        return Map.of("items",selected.stream().limit(20).toList(),"hasMore",selected.size()>20,"shared",true,"counts",counts);
    }
    private boolean matchesFilter(Map<String,Object> row,String filter) {
        return switch(filter) {
            case "all" -> true;
            case "published","coming_soon" -> filter.equals(row.get("live_status"));
            case "audio_needed" -> row.get("audio_media_id")==null&&!row.get("status").equals("archived");
            default -> filter.equals(row.get("status"));
        };
    }
    public Map<String,Object> detail(String id) {
        var entry=snapshot(true).catalog().entries().stream().filter(e->e.id().equals(id)).findFirst().orElseThrow(()->new AuthFlowException(HttpStatus.NOT_FOUND,"Content not found."));
        var values=revision(entry.draft());
        // Opening approved content starts an edit as a draft; only an explicit publish changes live content.
        if(Set.of("published","coming_soon").contains(values.get("status")))values.put("status","draft");
        return Map.of("values",values,"version",entry.version(),"links",Map.of(),"related",Map.of(),"hasPublishedVersion",entry.live()!=null,"shared",true);
    }
    public Map<String,Object> save(String actor,String id,Map<String,Object> input,String expected,String reason,boolean create) {
        if(reason==null || reason.strip().length()<3 || reason.length()>1000)throw bad("Enter a change reason between 3 and 1,000 characters.");
        var values=validate(input);
        String savedId=Objects.toString(values.get("id"));
        if(!create && !savedId.equals(id))throw bad("Recording IDs cannot change.");
        String slug=values.get("slug").toString(),state=values.get("status").toString();
        String version=UUID.randomUUID().toString(),path="sleep/revisions/"+savedId+"/"+version+".json",now=Instant.now().toString();
        objects.put(path,encode(values),"application/json",null);
        for(int attempt=0;attempt<4;attempt++) {
            var before=snapshot(true);var entries=new ArrayList<>(before.catalog().entries());
            var old=entries.stream().filter(e->e.id().equals(savedId)).findFirst().orElse(null);
            if(create?old!=null:old==null || !old.version().equals(expected))throw conflict("This recording changed. Reopen it before saving.");
            if(entries.stream().anyMatch(e->e.slug().equals(slug) && !e.id().equals(savedId)))throw conflict("A recording already uses this address.");
            if(old!=null && !old.slug().equals(slug))throw bad("Published recording addresses cannot change.");
            String live=state.equals("archived")?null:Set.of("published","coming_soon").contains(state)?path:old==null?null:old.live();
            entries.removeIf(e->e.id().equals(savedId));
            entries.add(new Entry(savedId,slug,values.get("title_en").toString(),values.get("kind").toString(),((Number)values.get("sort_order")).intValue(),path,live,version,now));
            var events=new ArrayList<>(before.catalog().history());events.add(0,new Event(savedId,values.get("title_en").toString(),state.equals("draft")?"Saved draft":state.equals("archived")?"Archived":"Published",reason.strip(),actor,path,now));
            try {objects.put(INDEX,encode(new Catalog(1,entries,events.stream().limit(500).toList(),before.catalog().sourceFingerprint())),"application/json",before.etag());var result=new LinkedHashMap<>(detail(savedId));result.put("message",state.equals("draft")?"Draft saved. The published version is unchanged.":state.equals("archived")?"Recording archived in the shared library.":"Published to the shared library for DEV and production.");return result;}
            catch(SharedContentObjects.Conflict e) { /* A different entry may have changed: merge against the latest index. */ }
        }
        throw conflict("The library is busy. Reopen this recording and try again.");
    }
    public Map<String,Object> status() {
        if(!configured())return Map.of("configured",false,"active",false,"ready",false);
        var current=snapshot(false);
        return Map.of("configured",true,"active",active(),"ready",current!=null,"entries",current==null?0:current.catalog().entries().size(),"history",current==null?List.of():current.catalog().history().stream().limit(20).toList());
    }
    public String sourceFingerprint() {return snapshot(true).catalog().sourceFingerprint();}
    public void initialize(List<Map<String,Object>> source,String actor) {initialize(source,actor,null);}
    public void initialize(List<Map<String,Object>> source,String actor,String sourceFingerprint) {
        if(snapshot(false)!=null)throw conflict("The shared library already exists. Initialization cannot overwrite it.");
        if(source.isEmpty())throw bad("No existing recordings were found.");
        var entries=new ArrayList<Entry>();var history=new ArrayList<Event>();Set<String> ids=new HashSet<>(),slugs=new HashSet<>();
        for(var row:source) {
            var values=validate(row);String id=values.get("id").toString(),slug=values.get("slug").toString();
            if(!ids.add(id)||!slugs.add(slug))throw bad("Duplicate content IDs or addresses.");
            String version=UUID.randomUUID().toString(),path="sleep/revisions/"+id+"/"+version+".json",now=Instant.now().toString(),state=values.get("status").toString();
            objects.put(path,encode(values),"application/json",null);
            entries.add(new Entry(id,slug,values.get("title_en").toString(),values.get("kind").toString(),((Number)values.get("sort_order")).intValue(),path,Set.of("published","coming_soon").contains(state)?path:null,version,now));
            history.add(new Event(id,values.get("title_en").toString(),"Migrated","Preserve existing content in shared S3 library",actor,path,now));
        }
        try {objects.put(INDEX,encode(new Catalog(1,entries,history,sourceFingerprint)),"application/json",null);}catch(SharedContentObjects.Conflict e){throw conflict("Another initialization completed first. The shared library was preserved.");}
    }
    private LinkedHashMap<String,Object> validate(Map<String,Object> input) {
        if(input==null || !FIELDS.containsAll(input.keySet()))throw bad("Unknown sleep content field.");
        var v=new LinkedHashMap<String,Object>();
        for(String f:FIELDS) {
            Object raw=input.get(f);if(f.equals("audio_media_id")) {if(raw!=null && !raw.toString().isBlank()) {try {raw=UUID.fromString(raw.toString()).toString();}catch(IllegalArgumentException e){throw bad("Invalid audio reference.");}}else raw=null;}
            else if(f.equals("sort_order")) {try {raw=Integer.valueOf(Objects.toString(raw,"0"));if((int)raw<0)throw new NumberFormatException();}catch(NumberFormatException e){throw bad("Sort order must be a nonnegative whole number.");}}
            else {if(raw!=null && !(raw instanceof String))throw bad("Enter text for "+f);raw=Objects.toString(raw,"");if(raw.toString().length()>100000)throw bad("Text exceeds 100,000 characters.");}
            v.put(f,raw);
        }
        for(String f:List.of("id","slug"))if(!v.get(f).toString().matches("[A-Za-z0-9_-]{1,200}"))throw bad("Invalid recording ID or address.");
        if(v.get("title_en").toString().length()>500)throw bad("Keep titles under 500 characters.");
        if(v.get("title_en").toString().isBlank())throw bad("An English title is required.");
        String state=v.get("status").toString();if(!Set.of("draft","published","coming_soon","archived").contains(state)||!Set.of("story","scripture").contains(v.get("kind")))throw bad("Choose a valid recording kind and availability.");
        String cover=v.get("cover_key").toString();
        if(!cover.isBlank()) {try {if(!cover.startsWith("asset:")||!objects.mediaExists(UUID.fromString(cover.substring(6)),"cover"))throw bad("Upload a cover first.");}catch(IllegalArgumentException e){throw bad("Invalid cover reference.");}}
        if(v.get("audio_media_id")!=null && !objects.mediaExists(UUID.fromString(v.get("audio_media_id").toString()),"audio"))throw bad("Upload the recording first.");
        if(Set.of("published","coming_soon").contains(state)) {
            if(cover.isBlank()||v.get("transcript_en").toString().isBlank())throw bad("A cover and English transcript are required before publishing.");
            if(v.get("kind").equals("scripture") && (v.get("scripture_reference").toString().isBlank()||v.get("bible_translation").toString().isBlank()))throw bad("Add the Bible reference and translation before publishing.");
        }
        if(state.equals("published")&&v.get("audio_media_id")==null)throw bad("Upload audio before publishing.");
        v.put("image_url","");v.put("audio_url","");return v;
    }
    private static AuthFlowException bad(String message){return new AuthFlowException(HttpStatus.BAD_REQUEST,message);}
    private static AuthFlowException conflict(String message){return new AuthFlowException(HttpStatus.CONFLICT,message);}
}
