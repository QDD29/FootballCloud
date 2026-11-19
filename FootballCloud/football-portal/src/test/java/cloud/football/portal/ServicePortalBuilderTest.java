package cloud.football.portal;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.servlet.ServletContext;
import org.junit.Test;
import static org.junit.Assert.*;

public class ServicePortalBuilderTest {
    @Test
    public void sharedApplicationUsesFootballDomainAndLocalPortal() {
        Map<String, Object> attributes = new HashMap<>();
        ServletContext context = (ServletContext) Proxy.newProxyInstance(
            getClass().getClassLoader(), new Class<?>[]{ServletContext.class}, (proxy, method, arguments) -> {
                if ("getAttribute".equals(method.getName())) {
                    return attributes.get(arguments[0]);
                }
                if ("setAttribute".equals(method.getName())) {
                    attributes.put((String) arguments[0], arguments[1]);
                }
                return null;
            });
        ICloud cloud = CloudServiceFactory.forApplication(context);
        assertTrue(cloud instanceof FootballCloudEnvironment);
        assertSame(cloud, CloudServiceFactory.forApplication(context));
        assertNotNull(cloud.portal());
        assertNotNull(cloud.connection());
    }

    @Test(expected = IllegalArgumentException.class)
    public void unsupportedDomainCannotReturnAnUnrelatedEnvironment() {
        CloudServiceFactory.produce("unsupported");
    }

    @Test
    public void assembledPortalPreservesTemplateMarkupAndMarksRoleMenu() throws Exception {
        String template = new String(Files.readAllBytes(Paths.get("src/main/webapp/index.html")), StandardCharsets.UTF_8);
        String assembled = CloudServiceFactory.produce("football").portal().assemble(template);
        assertTrue(assembled.contains("data-nav=\"admin\" data-portal-roles=\"ADMIN MAINTAINER\" hidden"));
        assertTrue(assembled.contains("data-nav=\"users\" data-portal-roles=\"ADMIN\" hidden"));
        assertEquals(template.replaceAll("(?m)^<!-- portal:[a-z-]+ -->\\r?\\n", ""),
            assembled.replaceAll(" data-portal-roles=\"[A-Z ]+\"", ""));
    }

    @Test
    public void existingNavigationOrderAndRoleVisibilityArePreserved() {
        ServicePortalDirector portal = CloudServiceFactory.produce("football").portal();
        assertEquals(Arrays.asList("real", "game"), ids(portal.navigation(false, "")));
        assertEquals(Arrays.asList("real", "game", "personal", "simulation"), ids(portal.navigation(true, "USER")));
        assertEquals(Arrays.asList("real", "game", "personal", "simulation", "admin"),
            ids(portal.navigation(true, "MAINTAINER")));
        assertEquals(Arrays.asList("real", "game", "personal", "simulation", "admin", "users"),
            ids(portal.navigation(true, "ADMIN")));
    }

    private static List<String> ids(List<Map<String, String>> links) {
        return links.stream().map(link -> link.get("id")).collect(Collectors.toList());
    }
}
