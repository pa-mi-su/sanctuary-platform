package app.sanctuary.api.content.shared;

import app.sanctuary.api.admin.AdminAuthService;
import app.sanctuary.api.auth.service.AuthFlowException;
import app.sanctuary.api.content.dto.RosaryNarration;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.transcribe.TranscribeClient;
import software.amazon.awssdk.services.transcribe.model.*;
import java.time.Duration;
import java.util.*;

@RestController
public class RosaryTimingController {
    private final SharedContentObjects objects;
    private final AdminAuthService auth;
    private final ObjectMapper json;
    private final String bucket;
    private final TranscribeClient speech;
    public RosaryTimingController(SharedContentObjects objects,AdminAuthService auth,ObjectMapper json,
        @Value("${sanctuary.shared-content.bucket:}") String bucket,@Value("${sanctuary.shared-content.region:us-east-1}") String region) {
        this.objects=objects; this.auth=auth; this.json=json; this.bucket=bucket;
        this.speech=bucket.isBlank()?null:TranscribeClient.builder().region(Region.of(region))
            .overrideConfiguration(c->c.apiCallTimeout(Duration.ofSeconds(20))).build();
    }
    @jakarta.annotation.PreDestroy void close(){ if(speech!=null)speech.close(); }
    public record Request(UUID audioId,String body,boolean start) {}
    public record LocalRequest(UUID audioId,String body,List<RosaryAlignment.Word> words) {}
    @PostMapping(value="/admin-api/rosary-editions/{slug}/{lang}/align",headers="X-Sanctuary-Admin=1")
    public Object local(@RequestHeader(value="Authorization",required=false) String token,@PathVariable String slug,@PathVariable String lang,@RequestBody LocalRequest r) {
        auth.authenticate(token);
        if(!RosaryNarration.guided(slug) || !Set.of("en","es","pl").contains(lang) || r.audioId()==null || !objects.rosaryActive()
           || !objects.mediaExists(r.audioId(),"rosary-audio") || r.body()==null || r.body().length()>100000 || r.body().isBlank() || r.words()==null || r.words().isEmpty() || r.words().size()>15000)
            throw new AuthFlowException(HttpStatus.BAD_REQUEST,"Invalid recording or word timings.");
        long prev=-1;
        for(var w:r.words()) {
            if(w==null || w.text()==null || w.text().length()>120 || w.ms()<prev || w.ms()<0 || w.ms()>86400000 || !Double.isFinite(w.confidence()) || w.confidence()<0 || w.confidence()>1)
                throw new AuthFlowException(HttpStatus.BAD_REQUEST,"Invalid word timing.");
            prev=w.ms();
        }
        try {return Map.of("state","ready","suggestions",RosaryAlignment.align(r.body(),lang,r.words()));}
        catch(IllegalArgumentException ex) {throw new AuthFlowException(HttpStatus.UNPROCESSABLE_ENTITY,ex.getMessage());}
    }
    @PostMapping(value="/admin-api/rosary-editions/{slug}/{lang}/timings",headers="X-Sanctuary-Admin=1")
    public Object timings(@RequestHeader(value="Authorization",required=false) String token,@PathVariable String slug,@PathVariable String lang,@RequestBody Request r) {
        auth.authenticate(token);
        var languages=Map.of("en","en-US","es","es-US","pl","pl-PL");
        if(!objects.rosaryActive() || !RosaryNarration.guided(slug) || !languages.containsKey(lang) || r.audioId()==null ||
           r.body()==null || r.body().isBlank() || r.body().length()>100000 || !objects.mediaExists(r.audioId(),"rosary-audio"))
            throw new AuthFlowException(HttpStatus.BAD_REQUEST,"Choose an uploaded recording and a transcript in its language.");
        String name="sanctuary-rosary-"+RosaryNarration.digest(bucket).substring(0,12)+"-"+r.audioId()+"-"+lang;
        String key="sleep/rosary/timings/"+name+".json";
        var data=objects.get(key);
        if(data!=null) {
            try {
                var items=json.readTree(data.bytes()).path("results").path("items");
                var words=new ArrayList<RosaryAlignment.Word>();
                for(var item:items) if(item.path("type").asText().equals("pronunciation")) {
                    var alt=item.path("alternatives").path(0);
                    words.add(new RosaryAlignment.Word(alt.path("content").asText(),Math.round(1000*item.path("start_time").asDouble()),alt.path("confidence").asDouble()));
                }
                if(words.isEmpty()) throw new IllegalArgumentException("No speech was recognized in this recording.");
                return Map.of("state","ready","suggestions",RosaryAlignment.align(r.body(),lang,words));
            } catch(java.io.IOException ex) {throw SharedContentObjects.unavailable();}
            catch(IllegalArgumentException ex){throw new AuthFlowException(HttpStatus.UNPROCESSABLE_ENTITY,ex.getMessage());}
        }
        try {
            if(r.start()) {
                try {
                    speech.startTranscriptionJob(b->b.transcriptionJobName(name).languageCode(languages.get(lang))
                        .media(m->m.mediaFileUri("s3://"+bucket+"/"+SharedContentObjects.mediaKey(r.audioId(),"rosary-audio")))
                        .outputBucketName(bucket).outputKey(key));
                } catch(ConflictException alreadyStarted) { /* The same recording/language is never submitted twice. */ }
            }
            var status=speech.getTranscriptionJob(b->b.transcriptionJobName(name)).transcriptionJob().transcriptionJobStatus();
            if(status==TranscriptionJobStatus.FAILED) throw new AuthFlowException(HttpStatus.UNPROCESSABLE_ENTITY,"Transcription failed. Check the audio format and language; you can still publish without timings.");
            return Map.of("state","processing");
        } catch(software.amazon.awssdk.core.exception.SdkException ex) {
            throw new AuthFlowException(HttpStatus.SERVICE_UNAVAILABLE,"Transcription is unavailable. Check the shared library’s Transcribe permissions or retry later.");
        }
    }
}
