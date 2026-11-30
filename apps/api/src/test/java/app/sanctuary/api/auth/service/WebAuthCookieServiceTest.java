package app.sanctuary.api.auth.service;

import static org.junit.jupiter.api.Assertions.*;

import app.sanctuary.api.auth.dto.AuthSessionResponse;
import app.sanctuary.api.config.AuthProperties;
import java.net.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

class WebAuthCookieServiceTest {
  private final WebAuthCookieService service = new WebAuthCookieService(new AuthProperties());
  private static final URI LOGIN = URI.create("https://api.sanctuary.invalid/auth/web/login");

  private CookieManager signedInBrowser() throws Exception {
    var response = new MockHttpServletResponse();
    service.setSessionCookies(response,
        new AuthSessionResponse("access-fixture", "id-fixture", "refresh-fixture", "Bearer", 3600,
            "fixture@example.invalid", "Fixture"));
    var browser = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
    browser.put(LOGIN, Map.of("Set-Cookie", response.getHeaders("Set-Cookie")));
    for (var header : response.getHeaders("Set-Cookie")) {
      assertTrue(header.contains("HttpOnly"));
      assertTrue(header.contains("Secure"));
      assertTrue(header.contains("SameSite=None"));
    }
    return browser;
  }

  private String cookies(CookieManager browser, String path) throws Exception {
    return String.join(";", browser.get(LOGIN.resolve(path), Map.of()).getOrDefault("Cookie", List.of()));
  }

  @Test
  void browserSendsIdentityToBothPrivateLearningContentAndProgress() throws Exception {
    var browser = signedInBrowser();
    for (var path : List.of("/me", "/me/learn/profile", "/content/learn/daily?audience=family",
        "/content/learn/lessons/example", "/content/learn/cards?audience=family")) {
      assertTrue(cookies(browser, path).contains("id-fixture"), path);
      assertFalse(cookies(browser, path).contains("refresh-fixture"), path);
    }
  }

  @Test
  void publicContentAndAdminNeverReceiveTheMemberIdentityCookie() throws Exception {
    var browser = signedInBrowser();
    for (var path : List.of("/content/prayers", "/content/saints", "/calendar/day/2026-11-30",
        "/admin-api/learning/lessons", "/health")) {
      assertFalse(cookies(browser, path).contains("id-fixture"), path);
    }
    assertTrue(cookies(browser, "/auth/web/refresh").contains("refresh-fixture"));
    assertFalse(cookies(browser, "/auth/web/refresh").contains("id-fixture"));
  }

  @Test
  void logoutClearsEveryIssuedCookiePath() throws Exception {
    var browser = signedInBrowser();
    var response = new MockHttpServletResponse();
    service.clearSessionCookies(response);
    browser.put(LOGIN, Map.of("Set-Cookie", response.getHeaders("Set-Cookie")));
    for (var path : List.of("/me/learn/profile", "/content/learn/daily", "/auth/web/refresh")) {
      assertFalse(cookies(browser, path).contains("fixture"), path);
    }
  }
}
