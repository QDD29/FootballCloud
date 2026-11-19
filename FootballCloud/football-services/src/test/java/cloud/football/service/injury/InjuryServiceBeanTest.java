package cloud.football.service.injury;

import cloud.football.contracts.ApiRequest;
import cloud.football.persistence.catalog.CatalogEntry;
import cloud.football.persistence.catalog.CatalogRepository;
import cloud.football.persistence.real.RealRepository;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class InjuryServiceBeanTest {
    @Test
    public void teamAndProfileUseTheSameLoadAfterATransfer() throws Exception {
        InjuryServiceBean service = new InjuryServiceBean();
        RealRepository real = new RealRepository() {
            @Override public List<String> teamTimelinePlayerIds(String publication, String team, Integer gameweek) {
                assertEquals(Integer.valueOf(8), gameweek);
                return Collections.singletonList("player");
            }

            @Override public List<Object[]> playerTimelines(String publication, List<String> ids) {
                List<Object[]> combined = new ArrayList<>();
                for (Object[] sample : playerTimeline(publication, ids.get(0))) {
                    combined.add(new Object[]{ids.get(0), sample[0], sample[2], sample[4]});
                }
                return combined;
            }

            @Override public List<Object[]> playerTimeline(String publication, String player) {
                List<Object[]> matches = new ArrayList<>();
                for (int week = 9; week >= 1; week--) {
                    matches.add(new Object[]{week == 9 ? 0 : 90, null, "match-" + week,
                            week >= 8 ? "new-team" : "old-team", week});
                }
                return matches;
            }
        };
        CatalogRepository catalog = new CatalogRepository() {
            @Override public CatalogEntry entry(String publication, String id, String kind) {
                CatalogEntry item = new CatalogEntry();
                item.publicId = id;
                item.name = id;
                item.position = "DEF";
                return item;
            }
        };
        set(service, "real", real);
        set(service, "catalog", catalog);
        JsonNode team = get(service, "/injury/teams/new-team").path("players").get(0);
        JsonNode profile = get(service, "/injury/players/player").path("risk");
        assertEquals(180, profile.path("acuteMinutes").asInt());
        assertEquals(8, profile.path("anchorGameweek").asInt());
        assertEquals(profile.path("score"), team.path("score"));
        assertEquals(profile.path("level"), team.path("level"));
        assertEquals(profile.path("acuteMinutes"), team.path("acuteMinutes"));
    }

    private static void set(InjuryServiceBean target, String field, Object value) throws Exception {
        Field property = InjuryServiceBean.class.getDeclaredField(field);
        property.setAccessible(true);
        property.set(target, value);
    }

    private static JsonNode get(InjuryServiceBean service, String path) throws Exception {
        ApiRequest request = new ApiRequest();
        request.method = "GET";
        request.path = path;
        request.query.put("realPublicationId", "real-publication");
        request.query.put("gameweek", "8");
        return Json.MAPPER.readTree(service.handle(request, null).json).path("data");
    }
}
