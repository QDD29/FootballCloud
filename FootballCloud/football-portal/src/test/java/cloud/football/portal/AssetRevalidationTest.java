package cloud.football.portal;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.junit.Test;
import static org.junit.Assert.*;

public class AssetRevalidationTest {
    private Map<String, String> headers(String path) throws Exception {
        Map<String, String> headers = new HashMap<>();
        HttpServletRequest request = (HttpServletRequest) Proxy.newProxyInstance(
            getClass().getClassLoader(), new Class<?>[]{HttpServletRequest.class},
            (proxy, method, arguments) -> "getRequestURI".equals(method.getName()) ? path : null);
        HttpServletResponse response = (HttpServletResponse) Proxy.newProxyInstance(
            getClass().getClassLoader(), new Class<?>[]{HttpServletResponse.class},
            (proxy, method, arguments) -> {
                if ("setHeader".equals(method.getName())) {
                    headers.put((String) arguments[0], (String) arguments[1]);
                }
                return null;
            });
        new SecurityHeadersFilter().doFilter(request, response, (req, res) -> {});
        return headers;
    }

    @Test
    public void updatedPortalAndCodeAreRevalidatedBeforeReuse() throws Exception {
        for (String path : new String[]{"/football-portal/", "/football-portal/index.html",
                "/football-portal/assets/app.js", "/football-portal/assets/training.css"}) {
            assertEquals(path, "no-cache", headers(path).get("Cache-Control"));
        }
    }

    @Test
    public void mediaAndApiKeepTheirOwnCachingPolicy() throws Exception {
        assertNull(headers("/football-portal/assets/artwork/hero-pitch.png").get("Cache-Control"));
        assertNull(headers("/football-portal/api/v1/session").get("Cache-Control"));
    }
}
