package app.sanctuary.api.content.shared;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** A DEV cutover must not discard edits made to the legacy source after its snapshot. */
@Component
public class SharedLibraryStartupGuard {
    private final SharedSleepLibrary library;
    private final JdbcTemplate db;
    private final boolean sourceEnvironment;
    public SharedLibraryStartupGuard(SharedSleepLibrary library,JdbcTemplate db,
            @Value("${sanctuary.shared-content.initialize-enabled:false}") boolean sourceEnvironment) {
        this.library=library;this.db=db;this.sourceEnvironment=sourceEnvironment;
    }
    @jakarta.annotation.PostConstruct
    void verify() {
        if(!library.active()||!sourceEnvironment)return;
        String expected=library.sourceFingerprint();
        if(expected==null||!expected.equals(fingerprint(db)))throw new IllegalStateException("DEV sleep content changed after the shared-library copy. Reconcile those edits before activating shared storage; the source database was preserved.");
    }
    static String fingerprint(JdbcTemplate db) {
        return db.queryForObject("SELECT md5(coalesce(string_agg((to_jsonb(s)-'created_at'-'updated_at')::text,'' ORDER BY id),'')) FROM sleep_stories s",String.class);
    }
}
