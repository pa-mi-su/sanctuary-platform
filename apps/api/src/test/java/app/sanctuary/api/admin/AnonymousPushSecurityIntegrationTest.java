package app.sanctuary.api.admin;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"sanctuary.auth.enabled=true","sanctuary.admin.enabled=false","sanctuary.push.enabled=false"})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named="ADMIN_TEST_DB_URL",matches="jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/.*")
class AnonymousPushSecurityIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @MockitoBean JwtDecoder decoder;
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry){
        registry.add("spring.datasource.url",()->System.getenv("ADMIN_TEST_DB_URL"));
        registry.add("spring.datasource.username",()->"sanctuary_test");registry.add("spring.datasource.password",()->"sanctuary_test");
    }
    @Test void sleepLibraryAndTranscriptsRequireARegisteredSession() throws Exception {
        org.mockito.Mockito.when(decoder.decode("registered-test-token")).thenReturn(org.springframework.security.oauth2.jwt.Jwt.withTokenValue("registered-test-token").header("alg","none").subject("registered-test-member").issuedAt(java.time.Instant.now().minusSeconds(60)).expiresAt(java.time.Instant.now().plusSeconds(3600)).build());
        mvc.perform(get("/content/sleep-stories")).andExpect(status().isUnauthorized());
        mvc.perform(get("/content/sleep-stories?kind=scripture")).andExpect(status().isUnauthorized());
        mvc.perform(get("/content/sleep-stories/the-good-shepherd")).andExpect(status().isUnauthorized());
        mvc.perform(get("/sleep-media/unknown")).andExpect(status().isUnauthorized());
        mvc.perform(get("/content/sleep-stories").header("Authorization","Bearer registered-test-token"))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].availability").value("coming_soon"));
        mvc.perform(get("/content/sleep-stories/the-good-shepherd").header("Authorization","Bearer registered-test-token"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.transcript").isNotEmpty());
    }
    @Test void guestsCanDiscoverBothShelvesAndSummaryWithoutReceivingProtectedContent() throws Exception {
        for(String kind:List.of("story","scripture")) {
            mvc.perform(get("/content/sleep-previews").param("kind",kind))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].title").isNotEmpty()).andExpect(jsonPath("$[0].description").isNotEmpty())
                .andExpect(jsonPath("$[0].imageUrl").isNotEmpty()).andExpect(jsonPath("$[0].transcript").value(""))
                .andExpect(jsonPath("$[0].audioUrl").value(""));
        }
        mvc.perform(get("/content/sleep-previews/the-good-shepherd"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.scriptureReference").isNotEmpty())
            .andExpect(jsonPath("$.transcript").value("")).andExpect(jsonPath("$.audioUrl").value(""));
        mvc.perform(get("/content/sleep-previews/unknown" )).andExpect(status().isNotFound());
        mvc.perform(get("/content/sleep-previews").param("kind","invalid")).andExpect(status().isBadRequest());
    }
    @Test void onlyInstallationRegistrationIsPublicAndCannotAttachAnAccount()throws Exception {
        db.update("DELETE FROM push_registration_limits");
        UUID id=UUID.randomUUID();
        String body="{\"installationId\":\""+id+"\",\"token\":\"synthetic-public-token-"+id+"\",\"platform\":\"ios\",\"appVersion\":\"1.0.17\",\"enabled\":true,\"installationSecret\":\""+"E".repeat(64)+"\",\"revision\":1,\"user_id\":\"spoofed-owner\"}";
        mvc.perform(put("/push/installations").contentType("application/json").content(body)).andExpect(status().isOk()).andExpect(jsonPath("$.registered").value(true));
        assertNull(db.queryForObject("SELECT user_id FROM push_devices WHERE installation_id=?",UUID.class,id));
        mvc.perform(get("/me")).andExpect(status().isUnauthorized());
        mvc.perform(post("/me/announcements/guest").contentType("application/json").content("{\"readIds\":[],\"clearedIds\":[],\"clearedBefore\":0}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/push/installations")).andExpect(status().is4xxClientError());
        mvc.perform(get("/admin-api/messages")).andExpect(status().isForbidden());
        db.update("DELETE FROM push_devices WHERE installation_id=?",id);
    }
}
