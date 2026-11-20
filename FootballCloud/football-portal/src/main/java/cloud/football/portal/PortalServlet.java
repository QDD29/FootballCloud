package cloud.football.portal;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet(urlPatterns = "/index.html", loadOnStartup = 2)
public final class PortalServlet extends HttpServlet {
    private byte[] page;
    private long lastModified;
    private String etag;

    @Override
    public void init() throws ServletException {
        try {
            URL resource = getServletContext().getResource("/index.html");
            if (resource == null) {
                throw new IOException("Missing portal template");
            }
            URLConnection source = resource.openConnection();
            try (InputStream input = source.getInputStream(); ByteArrayOutputStream data = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    data.write(buffer, 0, count);
                }
                ICloud cloud = CloudServiceFactory.forApplication(getServletContext());
                String template = new String(data.toByteArray(), StandardCharsets.UTF_8);
                page = cloud.portal().assemble(template).getBytes(StandardCharsets.UTF_8);
            }
            lastModified = source.getLastModified();
            etag = "W/\"" + page.length + "-" + lastModified + "\"";
        } catch (IOException | IllegalArgumentException failure) {
            throw new ServletException("Cannot assemble the football portal", failure);
        }
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setHeader("ETag", etag);
        if (lastModified > 0) {
            response.setDateHeader("Last-Modified", lastModified);
        }
        if (isUnchanged(request)) {
            response.setStatus(HttpServletResponse.SC_NOT_MODIFIED);
            return;
        }
        response.setContentType("text/html");
        response.setContentLength(page.length);
        response.getOutputStream().write(page);
    }

    private boolean isUnchanged(HttpServletRequest request) {
        String validators = request.getHeader("If-None-Match");
        if (validators != null) {
            for (String validator : validators.split(",")) {
                String value = validator.trim();
                if ("*".equals(value) || etag.equals(value) || etag.substring(2).equals(value)) {
                    return true;
                }
            }
            return false;
        }
        try {
            return lastModified > 0 && request.getDateHeader("If-Modified-Since") >= lastModified / 1000 * 1000;
        } catch (IllegalArgumentException malformedDate) {
            return false;
        }
    }
}
