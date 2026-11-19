package cloud.football.portal;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Builds the current portal fragments and its role-dependent navigation. */
final class ServicePortalBuilder {
    private static final List<String> MAINTENANCE = Arrays.asList("ADMIN", "MAINTAINER");
    private static final List<String> USERS = Collections.singletonList("ADMIN");

    enum Part {
        HEAD(null), HEADER("header"), SERVICE_PORTFOLIO("service-portfolio"),
        CONTENT_NAV("content-nav"), WORK_PLACE("work-place"), FOOTER("footer");

        final String marker;

        Part(String name) {
            marker = name == null ? "" : "<!-- portal:" + name + " -->";
        }
    }

    String buildPart(Part part, String markup) {
        if (part == Part.SERVICE_PORTFOLIO) {
            return markAudience(markAudience(markup, "admin", MAINTENANCE), "users", USERS);
        }
        return markup;
    }

    List<Map<String, String>> navigation(boolean signedIn, String role) {
        List<Map<String, String>> items = new ArrayList<>();
        add(items, "real", "英超赛事", "REAL");
        add(items, "game", "FC 26 能力中心", "GAME");
        if (signedIn) {
            add(items, "personal", "我的空间", "PERSONAL");
            add(items, "simulation", "模拟转会", "SIMULATION");
        }
        if (MAINTENANCE.contains(role)) {
            add(items, "admin", "数据管理", "PLATFORM");
        }
        if (USERS.contains(role)) {
            add(items, "users", "账号管理", "PLATFORM");
        }
        return items;
    }

    private static String markAudience(String markup, String entry, List<String> roles) {
        String link = "data-nav=\"" + entry + "\"";
        int start = markup.indexOf(link);
        if (start == -1 || markup.indexOf(link, start + link.length()) != -1) {
            throw new IllegalArgumentException("Portal role entry must occur once: " + entry);
        }
        return markup.replace(link, link + " data-portal-roles=\"" + String.join(" ", roles) + "\"");
    }

    private static void add(List<Map<String, String>> links, String id, String title, String context) {
        Map<String, String> item = new LinkedHashMap<>();
        item.put("id", id);
        item.put("title", title);
        item.put("context", context);
        links.add(item);
    }
}
