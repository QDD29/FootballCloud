// 用途：编排门户请求校验、会话和业务转发。
package cloud.football.portal;

import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.naming.NamingException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet(urlPatterns = "/api/v1/*", loadOnStartup = 1)
@MultipartConfig(maxFileSize = 83886080, maxRequestSize = 85000000, fileSizeThreshold = 1048576)
public class ApiServlet extends HttpServlet {
    private final ObjectMapper json = new ObjectMapper();
    private FootballServiceConnection connection;
    private ServicePortalDirector portal;
    private UserProfileServiceFacade profiles;

    @Override
    public void init() {
        initialize(CloudServiceFactory.forApplication(getServletContext()));
    }

    void initialize(ICloud cloud) {
        connection = cloud.connection();
        connection.configure();
        portal = cloud.portal();
        profiles = new UserProfileServiceFacade(connection);
    }

    @Override
    protected void service(HttpServletRequest http, HttpServletResponse out) throws IOException {
        String requestId = ApiHttpResponse.start(out);
        String path = http.getPathInfo();
        if (path == null) {
            path = "/";
        }
        try {
            HttpSession session = http.getSession(false);
            if (!allowRequest(http, out, session, path, requestId)) {
                return;
            }
            ApiRequest request = ApiHttpRequest.read(http, session, path, requestId);
            if (request == null) {
                ApiHttpResponse.error(json, out, 400, "INVALID_INPUT", "重复查询参数", requestId);
                return;
            }
            if (ApiHttpRequest.isArtifactUpload(http, path)) {
                if (!canUpload(request)) {
                    ApiHttpResponse.error(json, out, 403, "FORBIDDEN", "需要数据维护权限", requestId);
                    return;
                }
                request.body = ApiHttpRequest.stageUpload(http, connection, json);
            } else {
                request.body = ApiHttpRequest.readBody(http);
            }

            if (path.equals("/navigation")) {
                ApiResponse info = profiles.readProfile(request);
                String role = json.readTree(info.json).path("data").path("role").asText();
                ObjectNode envelope = json.createObjectNode();
                envelope.set("data", json.valueToTree(portal.navigation(info.status == 200, role)));
                out.getWriter().write(envelope.toString());
                return;
            }

            ApiResponse response = profiles.handles(path) ? profiles.execute(request) : connection.execute(request);
            JsonNode envelope = json.readTree(response.json);
            profiles.updateSession(http, session, path, request, response, envelope);
            ApiHttpResponse.write(out, response.status, envelope);
            Logger.getLogger(getClass().getName()).info("requestId=" + requestId + " method=" + request.method
                + " path=" + path + " status=" + response.status);
        } catch (IllegalArgumentException e) {
            ApiHttpResponse.error(json, out, 400, "INVALID_INPUT", e.getMessage(), requestId);
        } catch (Exception e) {
            connection.invalidate();
            Logger.getLogger(getClass().getName()).log(Level.SEVERE, "requestId=" + requestId + " remote failure", e);
            ApiHttpResponse.error(json, out, 503, "SERVICE_UNAVAILABLE", "业务服务暂不可用，请稍后重试", requestId);
        }
    }

    private boolean allowRequest(HttpServletRequest http, HttpServletResponse out, HttpSession session,
                                 String path, String requestId) throws IOException {
        String method = http.getMethod();
        boolean write = !method.equals("GET") && !method.equals("HEAD");
        String origin = http.getHeader("Origin");
        if (write && !ApiHttpRequest.originMatches(http, origin)) {
            ApiHttpResponse.error(json, out, 403, "FORBIDDEN", "请求来源不匹配", requestId);
            return false;
        }
        boolean login = path.equals("/session") && method.equals("POST");
        boolean comparison = path.equals("/game/player-comparisons") && method.equals("POST");
        if (write && !login && !comparison && !ApiHttpRequest.hasCsrfToken(http, session)) {
            ApiHttpResponse.error(json, out, 403, "CSRF_MISMATCH", "CSRF校验失败，请刷新后重试", requestId);
            return false;
        }
        if (path.equals("/registration") && method.equals("POST")
                && !profiles.allowRegistration(http.getRemoteAddr(), System.currentTimeMillis())) {
            out.setHeader("Retry-After", "60");
            ApiHttpResponse.error(json, out, 429, "RATE_LIMITED", "注册尝试过于频繁，请一分钟后重试", requestId);
            return false;
        }
        return true;
    }

    private boolean canUpload(ApiRequest request) throws IOException, NamingException {
        ApiResponse auth = profiles.readProfile(request);
        JsonNode data = json.readTree(auth.json).path("data");
        return auth.status == 200
            && (data.path("role").asText().equals("ADMIN") || data.path("role").asText().equals("MAINTAINER"));
    }
}
