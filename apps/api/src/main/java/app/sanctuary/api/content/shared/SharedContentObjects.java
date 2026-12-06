package app.sanctuary.api.content.shared;

import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import app.sanctuary.api.auth.service.AuthFlowException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

/** One private bucket, independent of the API environment and its user database. */
@Service
public class SharedContentObjects {
    public record ObjectData(byte[] bytes, String etag, String type) {}
    private final String bucket;
    private final boolean enabled;
    private final S3Client s3;
    private final S3Presigner signer;
    public SharedContentObjects(@Value("${sanctuary.shared-content.bucket:}") String bucket,
            @Value("${sanctuary.shared-content.enabled:false}") boolean enabled,
            @Value("${sanctuary.shared-content.region:us-east-1}") String region) {
        this.bucket=bucket;this.enabled=enabled;
        s3=bucket.isBlank()?null:S3Client.builder().region(Region.of(region)).overrideConfiguration(c->c.apiCallTimeout(Duration.ofSeconds(30)).apiCallAttemptTimeout(Duration.ofSeconds(15))).build();
        signer=bucket.isBlank()?null:S3Presigner.builder().region(Region.of(region)).build();
        if(enabled && bucket.isBlank()) throw new IllegalStateException("Shared content enabled without its bucket.");
    }
    @jakarta.annotation.PreDestroy
    void close() {if(s3!=null)s3.close();if(signer!=null)signer.close();}
    public boolean configured() {return !bucket.isBlank();}
    public boolean active() {return enabled;}
    @Value("${sanctuary.shared-rosary.enabled:${sanctuary.shared-content.enabled:false}}")
    private boolean rosaryEnabled;
    public boolean rosaryActive() { if(rosaryEnabled) requireConfigured(); return rosaryEnabled; }
    public ObjectData get(String key) {
        requireConfigured();
        try {
            var response=s3.getObjectAsBytes(GetObjectRequest.builder().bucket(bucket).key(key).build());
            return new ObjectData(response.asByteArray(),response.response().eTag(),response.response().contentType());
        } catch(S3Exception e) {if(e.statusCode()==404)return null;throw unavailable();}
        catch(software.amazon.awssdk.core.exception.SdkException e) {throw unavailable();}
    }
    /** expected=null means create only; an ETag means replace only that exact version. */
    public void put(String key,byte[] bytes,String type,String expected) {
        requireConfigured();
        try {
            var request=PutObjectRequest.builder().bucket(bucket).key(key).contentType(type)
                .serverSideEncryption(ServerSideEncryption.AES256)
                .overrideConfiguration(c->c.putHeader(expected==null?"If-None-Match":"If-Match",expected==null?"*":expected)).build();
            s3.putObject(request,RequestBody.fromBytes(bytes));
        } catch(S3Exception e) {if(e.statusCode()==412 || e.statusCode()==409)throw new Conflict();throw unavailable();}
        catch(software.amazon.awssdk.core.exception.SdkException e) {throw unavailable();}
    }
    public boolean mediaExists(UUID id,String kind) {
        requireConfigured();
        try {return s3.headObject(HeadObjectRequest.builder().bucket(bucket).key(mediaKey(id,kind)).build()).contentLength()>0;}
        catch(S3Exception e) {if(e.statusCode()==404)return false;throw unavailable();}
        catch(software.amazon.awssdk.core.exception.SdkException e) {throw unavailable();}
    }
    public String audioUrl(UUID id) {
        return signedAudio(id,"audio");
    }
    public String signedAudio(UUID id,String kind) {
        requireConfigured();
        if(!Set.of("audio","rosary-audio").contains(kind) || !mediaExists(id,kind)) throw new AuthFlowException(HttpStatus.NOT_FOUND,"Recording unavailable.");
        return signer.presignGetObject(GetObjectPresignRequest.builder().signatureDuration(Duration.ofHours(2))
            .getObjectRequest(GetObjectRequest.builder().bucket(bucket).key(mediaKey(id,kind)).responseCacheControl("private, no-store").build()).build()).url().toExternalForm();
    }
    public static String mediaKey(UUID id,String kind) {
        if("rosary-audio".equals(kind)) return "sleep/rosary/media/"+id;
        if(!Set.of("cover","audio").contains(kind))throw new IllegalArgumentException("Invalid media kind");
        return "sleep/media/"+kind+"/"+id;
    }
    private void requireConfigured() {if(!configured())throw unavailable();}
    public static AuthFlowException unavailable() {return new AuthFlowException(HttpStatus.SERVICE_UNAVAILABLE,"The shared content library is unavailable. Try again; no local copy will be substituted.");}
    public static class Conflict extends RuntimeException {}
}
