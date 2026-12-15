package app.sanctuary.api.content.sleep;

import app.sanctuary.api.admin.AdminAuthService;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class SleepMediaController {
    private final SleepMedia media; private final AdminAuthService auth;
    public SleepMediaController(SleepMedia media,AdminAuthService auth) { this.media=media;this.auth=auth; }
    @GetMapping("/sleep-media/{ticket}")
    public org.springframework.http.ResponseEntity<org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody> read(@PathVariable String ticket,@RequestHeader(value="Range",required=false) String range) { return media.stream(ticket,range); }
    @PostMapping(value="/admin-api/sleep-media/{kind}",headers="X-Sanctuary-Admin=1",consumes="multipart/form-data")
    public Object upload(@PathVariable String kind,@RequestHeader(value="Authorization",required=false) String token,@RequestParam("file") MultipartFile file) { return media.upload(auth.authenticate(token),kind,file); }
    @PostMapping(value="/admin-api/sleep-media/preview",headers="X-Sanctuary-Admin=1",consumes="application/json")
    public Object preview(@RequestHeader(value="Authorization",required=false) String token,@RequestBody Map<String,String> body) {
        String actor=auth.authenticate(token); String cover=body.getOrDefault("coverKey","");String audio=body.getOrDefault("audioId","");
        if(!cover.isEmpty() && !SleepMedia.COVERS.contains(cover) && !cover.matches("asset:[0-9a-f-]{36}")) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST);
        if(!audio.isEmpty()) { try { UUID.fromString(audio); } catch(IllegalArgumentException e) { throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST); } }
        return Map.of("imageUrl",cover.isEmpty()?"":media.url("cover:"+cover,"admin:"+actor),"audioUrl",audio.isEmpty()?"":media.url("audio:"+audio,"admin:"+actor));
    }
    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public org.springframework.http.ResponseEntity<?> invalid(org.springframework.web.server.ResponseStatusException e) {
        return org.springframework.http.ResponseEntity.status(e.getStatusCode()).body(Map.of("message",Objects.toString(e.getReason(),"This media is unavailable.")));
    }
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public org.springframework.http.ResponseEntity<?> tooLarge() { return org.springframework.http.ResponseEntity.status(413).body(Map.of("message","Choose a JPEG/PNG cover up to 5 MB or MP3/M4A audio up to 64 MB.")); }
}
