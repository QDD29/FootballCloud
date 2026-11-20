package cloud.football.portal;

import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.security.SecureRandom;
import java.util.Base64;
import javax.naming.NamingException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

/** One portal-side entry for subscription, security and profile operations. */
final class UserProfileServiceFacade {
    private final FootballServiceConnection connection;
    private final RegistrationThrottle registrationThrottle = new RegistrationThrottle();

    UserProfileServiceFacade(FootballServiceConnection connection) {
        this.connection = connection;
    }

    boolean handles(String path) {
        return "/registration".equals(path) || "/session".equals(path)
            || "/me".equals(path) || "/me/password".equals(path);
    }

    boolean allowRegistration(String client, long time) {
        return registrationThrottle.allow(client, time);
    }

    ApiResponse execute(ApiRequest request) throws Exception {
        return connection.execute(request);
    }

    ApiResponse readProfile(ApiRequest request) throws NamingException {
        ApiRequest profile = new ApiRequest();
        profile.method = "GET";
        profile.path = "/me";
        profile.requestId = request.requestId;
        profile.sessionToken = request.sessionToken;
        return connection.executeDirect(profile);
    }

    void updateSession(HttpServletRequest http, HttpSession session, String path, ApiRequest request,
                       ApiResponse response, JsonNode envelope) throws NamingException {
        if (response.status != 200) {
            return;
        }
        if ("/session".equals(path) && "POST".equals(request.method)) {
            if (session != null) {
                ApiRequest revoke = new ApiRequest();
                revoke.method = "DELETE";
                revoke.path = "/session";
                revoke.sessionToken = (String) session.getAttribute("token");
                revoke.requestId = request.requestId;
                connection.executeDirect(revoke);
                session.invalidate();
            }
            session = http.getSession(true);
            String token = envelope.path("data").path("sessionToken").asText();
            session.setAttribute("token", token);
            String csrf = issueCsrf(session);
            ObjectNode data = (ObjectNode) envelope.get("data");
            data.remove("sessionToken");
            data.put("csrfToken", csrf);
        }
        if ("/me".equals(path) && session != null) {
            ((ObjectNode) envelope.get("data")).put("csrfToken", (String) session.getAttribute("csrf"));
        }
        if (session != null && ("/session".equals(path) && "DELETE".equals(request.method) || "/me/password".equals(path))) {
            session.invalidate();
        }
        if ("/data-status".equals(path) || "/registration".equals(path) && "GET".equals(request.method)) {
            if (session == null) {
                session = http.getSession(true);
            }
            String csrf = (String) session.getAttribute("csrf");
            ((ObjectNode) envelope.path("meta")).put("csrfToken", csrf == null ? issueCsrf(session) : csrf);
        }
    }

    private static String issueCsrf(HttpSession session) {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String csrf = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        session.setAttribute("csrf", csrf);
        return csrf;
    }
}
