package app.sanctuary.api.admin;

import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import app.sanctuary.api.auth.service.AuthFlowException;

@Service
public class AdminContentService {
    // SQL identifiers come exclusively from these server-owned names and database metadata.
    static final Map<String, String> TABLES = Map.ofEntries(
        Map.entry("prayers", "prayers"), Map.entry("saints", "saints"), Map.entry("novenas", "novenas"),
        Map.entry("novena-days", "novena_days"), Map.entry("intentions", "content_intentions"),
        Map.entry("patronages", "content_patronages"), Map.entry("sleep-stories", "sleep_stories"));
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final AdminRelations relations;
    @org.springframework.beans.factory.annotation.Autowired
    private app.sanctuary.api.content.shared.SharedRosaryLibrary rosaries;
    private boolean sharedRosary(Object slug) {
        return rosaries!=null && rosaries.active() && app.sanctuary.api.content.dto.RosaryNarration.guided(Objects.toString(slug,""));
    }
    private static boolean editionField(String name) {
        return name.matches("(body|audio_media_id|playback)_(en|es|pl)");
    }
    private final app.sanctuary.api.content.sleep.SleepMedia media;
    private final app.sanctuary.api.content.shared.SharedSleepLibrary shared;
    public record Field(String name, String type, boolean required, boolean generated) {}
    public record Save(Map<String, Object> values, String version, String reason, Map<String, List<String>> links, List<Map<String, Object>> days) {
        public Save(Map<String, Object> values, String version, String reason) { this(values, version, reason, null, null); }
        public Save(Map<String, Object> values, String version, String reason, Map<String, List<String>> links) { this(values, version, reason, links, null); }
    }
    public AdminContentService(JdbcTemplate db, ObjectMapper json) { this(db,json,null); }
    public AdminContentService(JdbcTemplate db, ObjectMapper json, app.sanctuary.api.content.shared.SharedSleepLibrary shared) {
        this(db, json, shared, new app.sanctuary.api.content.sleep.SleepMedia(db, ""));
    }
    @org.springframework.beans.factory.annotation.Autowired
    public AdminContentService(JdbcTemplate db, ObjectMapper json, app.sanctuary.api.content.shared.SharedSleepLibrary shared,
                               app.sanctuary.api.content.sleep.SleepMedia media) {
        this.db = db; this.json = json; this.relations = new AdminRelations(db); this.shared = shared; this.media = media;
    }
    String table(String entity) {
        String table = TABLES.get(entity);
        if (table == null) throw new AuthFlowException(HttpStatus.NOT_FOUND, "Unknown content collection.");
        return table;
    }
    public Map<String, Object> relationOptions(String entity) { table(entity); return relations.options(entity); }
    public List<Field> fields(String entity) {
        return db.query("SELECT column_name, data_type, is_nullable, column_default FROM information_schema.columns WHERE table_schema = 'public' AND table_name = ? AND column_name NOT IN ('created_at', 'updated_at') ORDER BY ordinal_position",
            (rs, row) -> new Field(rs.getString(1), rs.getString(2), "NO".equals(rs.getString(3)), rs.getString(4) != null), table(entity));
    }
    public Map<String, Object> list(String entity, String query, int page) {return list(entity,query,page,"all");}
    public Map<String, Object> list(String entity, String query, int page, String filter) {
        if(entity.equals("sleep-stories") && shared!=null && shared.active())return shared.list(query,page,filter);
        if(!"all".equals(filter))throw bad("Filters require the shared sleep library.");
        String table = table(entity);
        String label = switch (entity) { case "saints" -> "name_en"; case "intentions", "patronages" -> "label_en"; default -> "title_en"; };
        String match = "%" + query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        String extra = switch (entity) {
            case "saints" -> ", image_url, feast_month, feast_day";
            case "prayers" -> ", image_url, category";
            case "sleep-stories" -> ", image_url, audio_url, status, sort_order, kind, scripture_reference, bible_translation, cover_key, audio_media_id";
            case "novenas" -> ", image_url, duration_days";
            case "novena-days" -> ", novena_id, day_number, (SELECT title_en FROM novenas WHERE id = novena_days.novena_id) AS parent_title, (SELECT image_url FROM novenas WHERE id = novena_days.novena_id) AS image_url";
            default -> "";
        };
        String conditions = label + " ILIKE ? OR id::text ILIKE ?";
        List<Object> parameters = new ArrayList<>(List.of(match, match));
        if (entity.equals("prayers")) { conditions += " OR slug ILIKE ? OR category ILIKE ?"; parameters.add(match); parameters.add(match); }
        if (entity.equals("novena-days")) { conditions += " OR novena_id ILIKE ?"; parameters.add(match); }
        if (entity.equals("intentions") || entity.equals("patronages")) {
            String singular = entity.equals("intentions") ? "intention" : "patronage";
            extra += ", (SELECT count(*) FROM saint_" + singular + "_links WHERE " + singular + "_id = " + table + ".id) AS saint_count";
            extra += ", (SELECT count(*) FROM novena_" + singular + "_links WHERE " + singular + "_id = " + table + ".id) AS novena_count";
            conditions += " OR label_es ILIKE ? OR label_pl ILIKE ?"; parameters.add(match); parameters.add(match);
        }
        parameters.add(page * 20);
        var rows = db.queryForList("SELECT id::text AS id, " + label + " AS title" + extra + " FROM " + table + " WHERE " + conditions + " ORDER BY " + label + ", id LIMIT 21 OFFSET ?", parameters.toArray());
        return Map.of("items", rows.stream().limit(20).toList(), "hasMore", rows.size() > 20);
    }
    public Map<String, Object> novenaDays(String id) {
        detail("novenas", id); // Reject missing parents rather than returning an ambiguous empty list.
        return Map.of("items", db.queryForList("SELECT id::text AS id, day_number, title_en AS title FROM novena_days WHERE novena_id = ? ORDER BY day_number, id", id));
    }
    public Map<String, Object> detail(String entity, String id) {
        if(entity.equals("sleep-stories") && shared!=null && shared.active())return shared.detail(id);
        var rows = db.queryForList("SELECT * FROM " + table(entity) + " WHERE id::text = ?", id);
        if (rows.isEmpty()) throw new AuthFlowException(HttpStatus.NOT_FOUND, "Content not found.");
        Map<String, Object> row = new LinkedHashMap<>(rows.getFirst());
        var links = relations.read(entity, id);
        String version = AdminCrypto.hash(serialize(Map.of("values", row, "links", links)));
        row.remove("created_at"); row.remove("updated_at");
        Map<String,Object> result=new LinkedHashMap<>(Map.of("values",row,"version",version,"links",links,"related",relations.selected(entity,id)));
        if(entity.equals("prayers") && sharedRosary(row.get("slug"))) {
            var editions=new LinkedHashMap<String,Object>();
            for(String lang:List.of("en","es","pl")) editions.put(lang,rosaries.editor(row.get("slug").toString(),lang));
            result.put("rosaryEditions",editions);
            var drafts=db.queryForList("SELECT version::text, patch::text FROM admin_rosary_card_drafts WHERE prayer_id=?",id);
            if(!drafts.isEmpty()) {
                var draft=drafts.getFirst();
                try { result.put("rosaryCardDraft",json.readTree((String)draft.get("patch"))); }
                catch(java.io.IOException e) { throw new IllegalStateException("Invalid Rosary card draft",e); }
                result.put("rosaryCardVersion",draft.get("version"));
            }
        }
        return result;
    }
    public record CardEdit(String version,String draftVersion,Map<String,Object> values,List<String> tags) {}
    public record CardResult(String version,String draftVersion) {}

    /** Called inside the edition-save transaction. Stage private card changes locally; never write
     * transcripts or audio into the environment's public prayer row. Lock before either store changes. */
    @Transactional
    @SuppressWarnings("unchecked")
    public CardResult prepareRosaryCard(String actor,String slug,CardEdit card,String status,String reason) {
        if(!sharedRosary(slug) || card==null || card.values()==null || card.tags()==null) throw bad("Missing Rosary card.");
        var rows=db.queryForList("SELECT id FROM prayers WHERE slug=? AND category='rosary' FOR UPDATE",slug);
        if(rows.size()!=1) throw bad("Guided Rosary not found.");
        String id=rows.getFirst().get("id").toString();
        var current=detail("prayers",id);
        String version=current.get("version").toString(), draftVersion=Objects.toString(current.get("rosaryCardVersion"),"");
        if(!version.equals(card.version()) || !draftVersion.equals(card.draftVersion()))
            throw new AuthFlowException(HttpStatus.CONFLICT,"The Rosary card changed. Reopen it before saving.");
        var live=new LinkedHashMap<>((Map<String,Object>)current.get("values"));
        live.keySet().removeIf(AdminContentService::editionField);
        var changes=new LinkedHashMap<String,Object>();
        for(var entry:card.values().entrySet()) {
            String key=entry.getKey(); Object value=entry.getValue();
            if(!live.containsKey(key) || !key.matches("image_url|source_title|source_type|(title|alternate_title|note)_(en|es|pl)")) throw bad("Unexpected Rosary card field.");
            if(value==null ? !key.equals("image_url") : !(value instanceof String text) || text.length()>100000) throw bad("Invalid card field: "+key);
            if(!Objects.equals(live.get(key),value)) changes.put(key,value);
        }
        var tags=card.tags();
        if(tags.size()>200 || tags.stream().anyMatch(t->t==null || t.isBlank() || t.length()>200) || new HashSet<>(tags).size()!=tags.size()) throw bad("Invalid or duplicate tags.");
        var oldTags=((Map<String,List<String>>)current.get("links")).get("tags");
        boolean tagsChanged=!new HashSet<>(oldTags).equals(new HashSet<>(tags));
        boolean makeLive="published".equals(status) || "coming_soon".equals(status);
        if(makeLive && (!changes.isEmpty() || tagsChanged)) {
            live.putAll(changes);
            var saved=save(actor,"prayers",id,new Save(live,version,reason,Map.of("tags",tags)),false);
            version=saved.get("version").toString();
        }
        if(makeLive || (changes.isEmpty() && !tagsChanged)) {
            if(!draftVersion.isEmpty()) db.update("DELETE FROM admin_rosary_card_drafts WHERE prayer_id=?",id);
            return new CardResult(version,"");
        }
        var patch=new LinkedHashMap<String,Object>(); patch.put("values",changes);
        if(tagsChanged) patch.put("tags",tags);
        var next=UUID.randomUUID();
        db.update("INSERT INTO admin_rosary_card_drafts(prayer_id,version,patch) VALUES(?,?,?::jsonb) ON CONFLICT(prayer_id) DO UPDATE SET version=excluded.version,patch=excluded.patch",id,next,serialize(patch));
        return new CardResult(version,next.toString());
    }
    @Transactional
    public Map<String, Object> save(String actor, String entity, String id, Save request, boolean create) {
        if(entity.equals("sleep-stories") && shared!=null && shared.active()) {
            if(request.days()!=null || (request.links()!=null && !request.links().isEmpty()))throw bad("Sleep recordings do not accept linked collections.");
            return shared.save(actor,id,request.values(),request.version(),request.reason(),create);
        }
        String table = table(entity);
        if (request.values() == null || request.reason() == null || request.reason().strip().length() < 3 || request.reason().length() > 1000)
            throw bad("Enter a change reason between 3 and 1,000 characters.");
        if (create && entity.equals("novenas") && (request.days() == null || request.days().size() != 9 || request.days().stream().anyMatch(Objects::isNull))) throw bad("A new novena requires all nine days before publishing.");
        if (request.days() != null && !(create && entity.equals("novenas"))) throw bad("Day bundles are only accepted when creating a novena.");
        if (entity.equals("intentions") || entity.equals("patronages")) {
            Object raw = request.values().get("label_en");
            if (!(raw instanceof String label) || label.isBlank()) throw bad("An English name is required.");
            String normalized = label.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
            db.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", Object.class, entity + ":" + normalized);
            Integer duplicates = db.queryForObject("SELECT count(*) FROM " + table + " WHERE lower(regexp_replace(btrim(label_en), '\\s+', ' ', 'g')) = ? AND id::text <> ?", Integer.class, normalized, create ? "" : id);
            if (duplicates != null && duplicates > 0) throw new AuthFlowException(HttpStatus.CONFLICT, "A shared term with this name already exists. Search for it and select it instead.");
        }
        List<Field> schema = fields(entity);
        Map<String, Field> allowed = new LinkedHashMap<>(); schema.forEach(field -> allowed.put(field.name(), field));
        if (!allowed.keySet().containsAll(request.values().keySet())) throw bad("Unknown content field.");
        LinkedHashMap<String, Object> values = new LinkedHashMap<>();
        for (Field field : schema) {
            Object value = request.values().get(field.name());
            if (create && field.generated() && value == null) continue;
            if (!create && field.name().equals("id")) continue;
            // An older editor must not silently detach recordings it doesn't know about.
            if (!create && entity.equals("prayers") && (field.name().startsWith("audio_media_id_") || field.name().startsWith("playback_"))
                && !request.values().containsKey(field.name())) continue;
            if (!create && entity.equals("prayers") && sharedRosary(request.values().get("slug")) && editionField(field.name())
                && !request.values().containsKey(field.name())) continue;
            if (value == null && field.required()) throw bad("Required: " + field.name());
            if (value != null && field.type().equals("text") && !(value instanceof String)) throw bad("Enter text: " + field.name());
            if (value instanceof String text) {
                if (Set.of("id", "slug", "name_en", "title_en", "label_en", "novena_id", "category").contains(field.name()) && !(entity.equals("novena-days") && field.name().equals("title_en")) && text.isBlank()) throw bad("Required: " + field.name());
                if (text.length() > 100000) throw bad("Field is too long: " + field.name());
                if ((field.name().equals("slug") || field.name().equals("id") || field.name().equals("novena_id")) && !text.matches("[a-zA-Z0-9_-]{1,200}")) throw bad("Use letters, numbers, hyphens or underscores for identifiers.");
                if ((field.name().equals("image_url") || field.name().equals("audio_url")) && !text.isBlank() && !text.matches("https://[^\\s]+")) throw bad("Media URLs must use HTTPS.");
            }
            if (value != null && field.type().equals("uuid")) {
                try { value = value.toString().isBlank() ? null : UUID.fromString(value.toString()); }
                catch (IllegalArgumentException exception) { throw bad("Invalid media identifier."); }
            }
            if (value != null && (field.type().equals("integer") || field.type().equals("bigint"))) {
                try { value = Long.parseLong(value.toString()); } catch (NumberFormatException e) { throw bad("Enter a whole number: " + field.name()); }
            }
            values.put(field.name(), value);
        }
        if (entity.equals("prayers")) {
            for (String lang : List.of("en", "es", "pl")) {
                Object asset = values.get("audio_media_id_" + lang);
                String config = Objects.toString(values.get("playback_" + lang), "");
                if (!config.isBlank()) {
                    var track = app.sanctuary.api.content.dto.RosaryNarration.resolve("", Objects.toString(values.get("slug"), ""), lang,
                        Objects.toString(asset,null),config,Objects.toString(values.get("body_"+lang), ""));
                    if (track == null) throw bad("Review the recording before publishing " + lang + ".");
                    if (!config.equals(asset.toString()) && track.cues().isEmpty()) {
                        // A text edit invalidates timing; it must never highlight the wrong prayer.
                        values.put("playback_" + lang,asset.toString());
                    }
                }
                if (asset == null) continue;
                if (!"rosary".equals(values.get("category")) || !Objects.toString(values.get("slug"), "")
                    .matches("rosary_(joyful|sorrowful|glorious|luminous)_mysteries"))
                    throw bad("Narration is available for the four guided Rosaries.");
                if (Objects.toString(values.get("body_" + lang), "").isBlank()) throw bad("Add the transcript for " + lang + " first.");
                if (!media.audioExists((UUID) asset)) throw bad("Choose an uploaded audio recording for " + lang + ".");
            }
        }
        if (entity.equals("sleep-stories")) {
            Object audio = values.get("audio_media_id");
            if (audio != null && db.queryForObject("SELECT count(*) FROM sleep_media_assets WHERE id=? AND kind='audio'", Integer.class, audio) != 1) throw bad("Choose an uploaded audio recording.");
            String cover = Objects.toString(values.get("cover_key"), "");
            if (cover.startsWith("asset:")) {
                UUID asset;
                try { asset = UUID.fromString(cover.substring(6)); } catch (IllegalArgumentException exception) { throw bad("Choose a valid cover."); }
                if (db.queryForObject("SELECT count(*) FROM sleep_media_assets WHERE id=? AND kind='cover'", Integer.class, asset) != 1) throw bad("Choose an uploaded cover.");
            }
        }
        if (create && entity.equals("novenas") && !Objects.equals(values.get("duration_days"), 9L)) throw bad("Sanctuary novenas must contain nine days.");
        if (entity.equals("novena-days")) {
            long day = ((Number) values.get("day_number")).longValue();
            var duration = db.queryForList("SELECT duration_days FROM novenas WHERE id = ?", values.get("novena_id"));
            if (duration.isEmpty()) throw bad("Choose an existing novena.");
            if (day < 1 || day > ((Number) duration.getFirst().get("duration_days")).longValue()) throw bad("The day number must fit within this novena’s duration.");
        }
        if (entity.equals("saints")) {
            try { java.time.LocalDate.of(2000, ((Number) values.get("feast_month")).intValue(), ((Number) values.get("feast_day")).intValue()); }
            catch (java.time.DateTimeException exception) { throw bad("Enter a valid feast month and day."); }
        }
        Map<String, Object> before = null;
        String savedId = id;
        if (create) {
            String columns = String.join(",", values.keySet());
            savedId = db.queryForObject("INSERT INTO " + table + " (" + columns + ") VALUES (" + String.join(",", Collections.nCopies(values.size(), "?")) + ") RETURNING id::text", String.class, values.values().toArray());
        } else {
            var locked = db.queryForList("SELECT * FROM " + table + " WHERE id::text = ? FOR UPDATE", id);
            if (locked.isEmpty()) throw new AuthFlowException(HttpStatus.NOT_FOUND, "Content not found.");
            before = locked.getFirst();
            if (!AdminCrypto.hash(serialize(Map.of("values", before, "links", relations.read(entity, id)))).equals(request.version())) throw new AuthFlowException(HttpStatus.CONFLICT, "This content changed. Reload before editing again.");
            if (entity.equals("novenas") && !Objects.equals(((Number) before.get("duration_days")).longValue(), values.get("duration_days"))) throw bad("An existing novena’s duration cannot be changed.");
            if (values.containsKey("slug") && !Objects.equals(before.get("slug"), values.get("slug"))) throw bad("Existing share-link slugs cannot be changed.");
            if (entity.equals("novena-days") && (!Objects.equals(before.get("novena_id"), values.get("novena_id")) || !Objects.equals(((Number) before.get("day_number")).longValue(), values.get("day_number")))) throw bad("An existing novena day cannot be moved or renumbered.");
            if(entity.equals("prayers") && sharedRosary(before.get("slug"))) {
                for(String name:values.keySet().stream().filter(AdminContentService::editionField).toList()) {
                    if(!Objects.equals(values.get(name),before.get(name))) throw bad("Use the shared Rosary editor for transcripts and recordings.");
                    values.remove(name);
                }
            }
            String assignments = String.join(",", values.keySet().stream().map(key -> key + " = ?").toList());
            List<Object> parameters = new ArrayList<>(values.values()); parameters.add(id);
            db.update("UPDATE " + table + " SET " + assignments + ", updated_at = now() WHERE id::text = ?", parameters.toArray());
        }
        if (create && entity.equals("novenas")) {
            for (int day = 1; day <= 9; day++) {
                Map<String, Object> dayValues = new LinkedHashMap<>(request.days().get(day - 1));
                if (!(dayValues.get("prayer_en") instanceof String prayer) || prayer.isBlank()) throw bad("An English prayer is required for every novena day.");
                dayValues.put("novena_id", savedId); dayValues.put("day_number", day);
                save(actor, "novena-days", "", new Save(dayValues, "", request.reason()), true);
            }
        }
        if (entity.equals("sleep-stories")) {
            String status = String.valueOf(values.get("status"));
            if (Set.of("draft", "archived").contains(status) && before != null) {
                db.update("DELETE FROM sleep_media_tickets WHERE media_key IN (?, ?)", "cover:" + before.get("cover_key"), "audio:" + before.get("audio_media_id"));
            }
        }
        var beforeLinks = create ? Map.of() : relations.read(entity, savedId);
        relations.save(entity, savedId, request.links());
        Map<String, Object> after = detail(entity, savedId);
        db.update("INSERT INTO admin_content_audit(actor_sub, entity, record_id, reason, before_value, after_value) VALUES (?, ?, ?, ?, ?::jsonb, ?::jsonb)",
            actor, entity, savedId, request.reason().strip(), before == null ? null : serialize(Map.of("values", before, "links", beforeLinks)), serialize(Map.of("values", after.get("values"), "links", after.get("links"))));
        return after;
    }
    @Transactional
    public Map<String, Object> createTerm(String actor, String kind, Map<String, String> labels, String reason) {
        if (!Set.of("intentions", "patronages").contains(kind)) throw bad("Unknown term type.");
        String name = labels.getOrDefault("label_en", "").strip();
        String slug = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
            .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (slug.isBlank()) slug = "term";
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("slug", slug.substring(0, Math.min(slug.length(), 100)) + "-" + UUID.randomUUID().toString().substring(0, 8));
        values.put("label_en", name); values.put("label_es", labels.getOrDefault("label_es", "")); values.put("label_pl", labels.getOrDefault("label_pl", ""));
        return save(actor, kind, "", new Save(values, "", reason, Map.of()), true);
    }
    public Map<String, Object> audit(int page) { return audit(page, "", ""); }
    public Map<String, Object> audit(int page, String query, String entity) {
        var rows = db.queryForList("""
            WITH changes AS (
            SELECT a.id,a.entity,a.record_id,a.reason,a.actor_sub,a.created_at,
              CASE WHEN a.before_value IS NULL OR a.before_value='null'::jsonb THEN 'Created' ELSE 'Updated' END AS action,
              coalesce(s.title_en,p.title_en,n.title_en,sa.name_en,r.name,
                a.after_value->'values'->>'title_en',a.after_value->'values'->>'name_en',
                a.after_value->'values'->>'label_en',a.after_value->>'name',
                CASE WHEN a.entity='sleep-media' THEN (SELECT string_agg(x.title_en, ', ' ORDER BY x.title_en) FROM sleep_stories x WHERE x.cover_key='asset:'||a.record_id OR x.audio_media_id::text=a.record_id) END,
                a.record_id) AS title,
              CASE WHEN a.entity='sleep-media' THEN coalesce(a.after_value->>'kind','media') ELSE '' END AS media_kind
            FROM admin_content_audit a
            LEFT JOIN sleep_stories s ON a.entity='sleep-stories' AND s.id=a.record_id
            LEFT JOIN prayers p ON a.entity='prayers' AND p.id=a.record_id
            LEFT JOIN novenas n ON a.entity='novenas' AND n.id=a.record_id
            LEFT JOIN saints sa ON a.entity='saints' AND sa.id=a.record_id
            LEFT JOIN admin_content_releases r ON a.entity='content-release' AND r.id::text=a.record_id
            ) SELECT * FROM changes WHERE (?='' OR entity=?) AND (?='' OR position(lower(?) in lower(title || ' ' || reason || ' ' || record_id))>0)
            ORDER BY id DESC LIMIT 21 OFFSET ?
            """, entity, entity, query, query, page * 20);
        return Map.of("items", rows.stream().limit(20).toList(), "hasMore", rows.size() > 20);
    }
    public Map<String, Object> auditDetail(long id) {
        var rows = db.queryForList("SELECT id, entity, record_id, reason, actor_sub, created_at, before_value::text, after_value::text FROM admin_content_audit WHERE id = ?", id);
        if (rows.isEmpty()) throw new AuthFlowException(HttpStatus.NOT_FOUND, "Change not found.");
        return rows.getFirst();
    }
    private String serialize(Object value) {
        try { return json.writer().with(com.fasterxml.jackson.databind.SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).writeValueAsString(value); } catch (Exception e) { throw new IllegalStateException("Unable to serialize content"); }
    }
    static AuthFlowException bad(String message) { return new AuthFlowException(HttpStatus.BAD_REQUEST, message); }
}
