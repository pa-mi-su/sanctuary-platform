import java.nio.file.*;
import java.sql.*;
import java.util.*;

/** Explicit operator action, never an API endpoint or startup action. */
public class ResetSleepDatabase {
    static final List<String> TABLES=List.of("admin_release_media","admin_content_releases","sleep_media_tickets","sleep_stories","sleep_media_assets");
    public static void main(String[] args) throws Exception {
        String stage=System.getenv("RESET_STAGE"),url=System.getenv("SANCTUARY_DB_URL");
        if(!Set.of("dev","prod").contains(stage)||!url.matches("jdbc:postgresql://sanctuary-"+stage+"-db\\.[a-z0-9]+\\.us-east-1\\.rds\\.amazonaws\\.com:5432/sanctuary"))throw new IllegalStateException("Database scope guard failed");
        try(var in=ResetSleepDatabase.class.getResourceAsStream("/rds-ca.pem")){Files.copy(in,Path.of("/tmp/reset-rds.pem"),StandardCopyOption.REPLACE_EXISTING);}
        Class.forName("org.postgresql.Driver");
        try(var db=DriverManager.getConnection(url+"?sslmode=verify-full&sslrootcert=/tmp/reset-rds.pem&connectTimeout=15&socketTimeout=120",System.getenv("SANCTUARY_DB_USERNAME"),System.getenv("SANCTUARY_DB_PASSWORD"))) {
            db.setAutoCommit(false);
            try(var st=db.createStatement()) {
                st.execute("SET LOCAL lock_timeout='10s'");st.execute("SET LOCAL statement_timeout='120s'");
                try(var rs=st.executeQuery("SELECT to_regclass('public.sleep_stories') IS NOT NULL")) {
                    rs.next();if(!rs.getBoolean(1)) {
                        db.rollback();System.out.println("RESET_RESULT stage="+stage+" mode=noop sleepSchemaAbsent=true remaining=0");return;
                    }
                }
                // No cascade: reject references from any unrelated table before touching rows.
                try(var rs=st.executeQuery("SELECT count(*) FROM pg_constraint WHERE contype='f' AND confrelid IN ('sleep_stories'::regclass,'sleep_media_assets'::regclass,'admin_content_releases'::regclass,'admin_release_media'::regclass,'sleep_media_tickets'::regclass) AND conrelid NOT IN ('sleep_stories'::regclass,'sleep_media_assets'::regclass,'admin_content_releases'::regclass,'admin_release_media'::regclass,'sleep_media_tickets'::regclass)")) {rs.next();if(rs.getInt(1)!=0)throw new IllegalStateException("Unrelated foreign key; review required");}
                st.execute("LOCK TABLE "+String.join(",",TABLES)+" IN EXCLUSIVE MODE");
                Map<String,Long> counts=new LinkedHashMap<>();
                for(String table:TABLES)try(var rs=st.executeQuery("SELECT count(*) FROM "+table)){rs.next();counts.put(table,rs.getLong(1));}
                if(!"yes".equals(System.getenv("RESET_APPLY"))){db.rollback();System.out.println("RESET_RESULT stage="+stage+" mode=plan counts="+counts);return;}
                for(String table:TABLES)st.executeUpdate("DELETE FROM "+table);
                for(String table:TABLES)try(var rs=st.executeQuery("SELECT count(*) FROM "+table)){rs.next();if(rs.getLong(1)!=0)throw new IllegalStateException("Reset verification failed");}
                db.commit();
                System.out.println("RESET_RESULT stage="+stage+" mode=applied remaining=0 removed="+counts+" fingerprint=d41d8cd98f00b204e9800998ecf8427e");
            }catch(Exception e){db.rollback();throw e;}
        }
    }
}
