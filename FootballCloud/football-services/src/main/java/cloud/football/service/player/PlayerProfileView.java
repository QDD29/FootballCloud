// 用途：组装球员目录的分页、来源和球队筛选选项。
package cloud.football.service.player;

import cloud.football.service.support.Json;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class PlayerProfileView {
    private PlayerProfileView() {}

    static Map<String, Object> list(PlayerProfileLoader.Data data, PlayerProfileQuery.Page page) {
        return Json.map("items", page.items, "total", page.total, "page", page.page, "pageSize", page.pageSize,
            "sources", data.sources, "availability", data.availability, "errors", data.errors, "teams", teams(data),
            "seasons", data.seasons, "metricDefinitions", data.metricDefinitions,
            "attributeDefinitions", data.attributeDefinitions);
    }

    private static List<Map<String, Object>> teams(PlayerProfileLoader.Data data) {
        Map<String, Map<String, Object>> teams = new TreeMap<>();
        for (Map<String, Object> row : data.realRows) {
            List<?> ids = listOrEmpty(row.get("realTeamIds"));
            List<?> names = listOrEmpty(row.get("realTeamNames"));
            for (int index = 0; index < ids.size(); index++) {
                Object id = ids.get(index);
                Object name = index < names.size() ? names.get(index) : id;
                teams.put("REAL:" + id, Json.map("id", id, "name", name, "source", "REAL"));
            }
        }
        for (Map<String, Object> row : data.gameRows) {
            Object id = row.get("gameTeamId");
            if (id != null) {
                teams.put("GAME:" + id, Json.map("id", id, "name", row.get("gameTeamName"), "source", "GAME"));
            }
        }
        return new ArrayList<>(teams.values());
    }

    private static List<?> listOrEmpty(Object value) {
        return value instanceof List ? (List<?>) value : Collections.emptyList();
    }
}
