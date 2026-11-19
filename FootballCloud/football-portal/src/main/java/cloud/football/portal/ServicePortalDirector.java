package cloud.football.portal;

import java.util.List;
import java.util.Map;
import cloud.football.portal.ServicePortalBuilder.Part;

final class ServicePortalDirector {
    private final ServicePortalBuilder builder;

    ServicePortalDirector(ServicePortalBuilder builder) {
        this.builder = builder;
    }

    String assemble(String template) {
        StringBuilder page = new StringBuilder(template.length());
        Part current = Part.HEAD;
        int start = 0;
        for (Part next : Part.values()) {
            if (next == Part.HEAD) {
                continue;
            }
            int end = template.indexOf(next.marker);
            if (end < start || template.indexOf(next.marker, end + next.marker.length()) >= 0) {
                throw new IllegalArgumentException("Missing, repeated or out-of-order portal part: " + next);
            }
            page.append(builder.buildPart(current, template.substring(start, end)));
            current = next;
            start = end + next.marker.length();
            if (template.startsWith("\r\n", start)) {
                start += 2;
            } else if (template.startsWith("\n", start)) {
                start += 1;
            }
        }
        return page.append(builder.buildPart(current, template.substring(start))).toString();
    }

    List<Map<String, String>> navigation(boolean signedIn, String role) {
        return builder.navigation(signedIn, role);
    }
}
