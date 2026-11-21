// 用途：设置门户响应头并输出统一的 JSON 响应。
package cloud.football.portal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.util.UUID;
import javax.servlet.http.HttpServletResponse;

final class ApiHttpResponse {
    private ApiHttpResponse() {}

    static String start(HttpServletResponse response) {
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        String requestId = UUID.randomUUID().toString();
        response.setHeader("X-Request-ID", requestId);
        return requestId;
    }

    static void write(HttpServletResponse response, int status, JsonNode envelope) throws IOException {
        response.setStatus(status);
        response.getWriter().write(envelope.toString());
    }

    static void error(ObjectMapper json, HttpServletResponse response, int status, String code, String message,
                      String requestId) throws IOException {
        response.setStatus(status);
        ObjectNode root = json.createObjectNode();
        root.putObject("error").put("code", code).put("message", message);
        root.putObject("meta").put("requestId", requestId);
        response.getWriter().write(root.toString());
    }
}
