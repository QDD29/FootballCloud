// 用途：读取门户请求参数、正文和上传文件。
package cloud.football.portal;

import cloud.football.contracts.ApiRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.Map;
import java.util.UUID;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import javax.servlet.http.Part;

final class ApiHttpRequest {
    private static final int MAX_JSON_BYTES = 1048576;

    private ApiHttpRequest() {}

    static boolean originMatches(HttpServletRequest http, String origin) {
        if (origin == null) {
            return true;
        }
        String scheme = http.getScheme();
        String host = http.getServerName();
        int port = http.getServerPort();
        return origin.equals(scheme + "://" + host + (port == 80 || port == 443 ? "" : ":" + port));
    }

    static boolean hasCsrfToken(HttpServletRequest http, HttpSession session) {
        if (session == null || session.getAttribute("csrf") == null) {
            return false;
        }
        byte[] expected = String.valueOf(session.getAttribute("csrf")).getBytes(StandardCharsets.UTF_8);
        byte[] supplied = String.valueOf(http.getHeader("X-CSRF-Token")).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, supplied);
    }

    /** Returns null when a parameter has multiple values. */
    static ApiRequest read(HttpServletRequest http, HttpSession session, String path, String requestId) {
        ApiRequest request = new ApiRequest();
        request.method = http.getMethod();
        request.path = path;
        request.requestId = requestId;
        request.expectedActorId = http.getHeader("X-Actor-Id");
        if (session != null) {
            request.sessionToken = (String) session.getAttribute("token");
        }
        for (Map.Entry<String, String[]> parameter : http.getParameterMap().entrySet()) {
            if (parameter.getValue().length != 1) {
                return null;
            }
            request.query.put(parameter.getKey(), parameter.getValue()[0]);
        }
        return request;
    }

    static boolean isArtifactUpload(HttpServletRequest http, String path) {
        return path.equals("/admin/artifacts") && http.getContentType() != null
            && http.getContentType().startsWith("multipart/form-data");
    }

    static String stageUpload(HttpServletRequest http, FootballServiceConnection connection, ObjectMapper json)
            throws IOException, ServletException {
        Part file = http.getPart("file");
        if (file == null || file.getSize() == 0) {
            throw new IllegalArgumentException("请选择ZIP文件");
        }
        String upload = UUID.randomUUID().toString();
        Path target = Paths.get(connection.uploadDirectory()).resolve(upload + ".zip");
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target);
        }
        ObjectNode body = json.createObjectNode();
        body.put("uploadId", upload);
        body.put("type", http.getParameter("type"));
        return body.toString();
    }

    static String readBody(HttpServletRequest http) throws IOException {
        try (InputStream in = http.getInputStream(); ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
            byte[] bytes = new byte[8192];
            int count;
            while ((count = in.read(bytes)) != -1) {
                if (buffer.size() + count > MAX_JSON_BYTES) {
                    throw new IllegalArgumentException("JSON请求超过1MB限制");
                }
                buffer.write(bytes, 0, count);
            }
            return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
