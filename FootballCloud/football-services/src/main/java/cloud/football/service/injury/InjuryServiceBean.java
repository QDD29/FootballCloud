// 用途：从已发布逐场分钟计算公开负荷风险。
package cloud.football.service.injury;

import cloud.football.contracts.Actor;
import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import cloud.football.domain.DomainException;
import cloud.football.domain.health.InjuryRiskRules;
import cloud.football.persistence.catalog.CatalogEntry;
import cloud.football.persistence.catalog.CatalogRepository;
import cloud.football.persistence.real.RealRepository;
import cloud.football.service.support.DomainEndpoint;
import cloud.football.service.support.Json;
import cloud.football.service.support.Requests;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;

/**
 * Read-only workload-risk endpoints. Scores are computed from published REAL per-match minutes on every request,
 * counted in matches (recent 2 / recent 8), never in days, so no season clock, timer or background task is involved.
 * Nothing here writes data or touches simulation tables.
 */
@Stateless @LocalBean
public class InjuryServiceBean implements DomainEndpoint {
    private static final String PLAYER_PREFIX = "/injury/players/";
    private static final String TEAM_PREFIX = "/injury/teams/";
    @EJB private RealRepository real;
    @EJB private CatalogRepository catalog;

    public ApiResponse handle(ApiRequest request, Actor actor) {
        Requests.method(request, "GET");
        String pub = request.parameter("realPublicationId");
        String catalogPub = request.parameter("catalogPublicationId");
        if (pub == null) throw new DomainException("NOT_FOUND", "现实数据尚未发布，无法计算负荷风险");
        if (catalogPub == null) catalogPub = pub;
        Integer gameweek = gameweek(request);
        String path = request.path;
        if ("/injury/model".equals(path)) return Json.ok(request, InjuryRiskView.model(), InjuryRiskView.meta(pub, null), InjuryRiskView.notices(null));
        if (path.startsWith(PLAYER_PREFIX)) return player(request, pub, catalogPub, path.substring(PLAYER_PREFIX.length()), gameweek);
        if (path.startsWith(TEAM_PREFIX)) return team(request, pub, catalogPub, path.substring(TEAM_PREFIX.length()), gameweek);
        throw new DomainException("NOT_FOUND", "伤病风险接口不存在");
    }

    /** Optional read-only as-of filter: keep only matches up to the given gameweek. Never advances any state. */
    private static Integer gameweek(ApiRequest r) {
        String value = r.parameter("gameweek");
        if (value == null || value.trim().isEmpty()) return null;
        try {
            int n = Integer.parseInt(value.trim());
            if (n < 1 || n > 100) throw new NumberFormatException();
            return n;
        } catch (NumberFormatException e) {
            throw new DomainException("INVALID_INPUT", "gameweek范围无效");
        }
    }

    private static boolean visible(Object rowGameweek, Integer limit) {
        if (limit == null) return true;
        return rowGameweek != null && rowGameweek instanceof Integer
                && ((Integer) rowGameweek).intValue() <= limit.intValue();
    }

    private ApiResponse player(ApiRequest r, String pub, String catalogPub, String playerId, Integer gameweek) {
        if (playerId == null || playerId.trim().isEmpty()) throw new DomainException("INVALID_INPUT", "playerId必填");
        CatalogEntry entry = catalog.entry(catalogPub, playerId, "PLAYER");
        if (entry == null) throw new DomainException("NOT_FOUND", "球员不存在");
        List<InjuryRiskRules.Sample> samples = new ArrayList<InjuryRiskRules.Sample>();
        List<Map<String, Object>> timeline = new ArrayList<Map<String, Object>>();
        String teamId = null;
        for (Object[] row : real.playerTimeline(pub, playerId)) {
            if (!visible(row[4], gameweek)) continue;
            if (teamId == null && row[3] != null) teamId = (String) row[3];
            int minutes = row[0] == null ? 0 : ((Integer) row[0]).intValue();
            Integer round = row[4] instanceof Integer ? (Integer) row[4] : null;
            samples.add(new InjuryRiskRules.Sample((String) row[2], round, minutes));
            if (timeline.size() < 12) timeline.add(Json.map("matchId", row[2], "gameweek", round, "minutes", minutes));
        }
        InjuryRiskRules.Risk risk = InjuryRiskRules.evaluate(samples, entry.position);
        Map<String, Object> data = Json.map(
                "playerId", entry.publicId,
                "name", entry.name,
                "position", entry.position,
                "positionGroup", risk.position,
                "teamId", teamId,
                "teamName", teamName(catalogPub, teamId),
                "risk", InjuryRiskView.score(risk),
                "factors", InjuryRiskView.factors(risk),
                "timeline", timeline,
                "dataCoverage", InjuryRiskView.coverage(risk));
        return Json.ok(r, data, InjuryRiskView.meta(pub, gameweek), InjuryRiskView.notices(risk));
    }

    private ApiResponse team(ApiRequest r, String pub, String catalogPub, String teamId, Integer gameweek) {
        if (teamId == null || teamId.trim().isEmpty()) throw new DomainException("INVALID_INPUT", "teamId必填");
        CatalogEntry teamEntry = catalog.entry(catalogPub, teamId, "TEAM");
        if (teamEntry == null) throw new DomainException("NOT_FOUND", "球队不存在");
        Map<String, List<InjuryRiskRules.Sample>> byPlayer = new LinkedHashMap<String, List<InjuryRiskRules.Sample>>();
        List<String> playerIds = real.teamTimelinePlayerIds(pub, teamId, gameweek);
        for (String playerId : playerIds) byPlayer.put(playerId, new ArrayList<InjuryRiskRules.Sample>());
        for (Object[] row : real.playerTimelines(pub, playerIds)) {
            if (!visible(row[3], gameweek)) continue;
            int minutes = row[1] == null ? 0 : ((Integer) row[1]).intValue();
            String playerId = (String) row[0];
            Integer round = row[3] instanceof Integer ? (Integer) row[3] : null;
            byPlayer.get(playerId).add(new InjuryRiskRules.Sample((String) row[2], round, minutes));
        }
        List<Map<String, Object>> players = new ArrayList<Map<String, Object>>();
        int low = 0, medium = 0, high = 0, unknown = 0, reliable = 0;
        double healthSum = 0.0;
        for (String playerId : byPlayer.keySet()) {
            CatalogEntry entry = catalog.entry(catalogPub, playerId, "PLAYER");
            InjuryRiskRules.Risk risk = InjuryRiskRules.evaluate(byPlayer.get(playerId), entry == null ? null : entry.position);
            if (risk.score == null) unknown++;
            else {
                if (InjuryRiskRules.LEVEL_HIGH.equals(risk.level)) high++;
                else if (InjuryRiskRules.LEVEL_MEDIUM.equals(risk.level)) medium++;
                else low++;
                if (risk.reliable) healthSum += (100 - risk.score) / 100.0;
            }
            if (risk.reliable) reliable++;
            players.add(Json.map(
                    "playerId", playerId,
                    "name", entry == null ? playerId : entry.name,
                    "position", entry == null ? null : entry.position,
                    "positionGroup", risk.position,
                    "score", risk.score,
                    "level", risk.level,
                    "reliable", risk.reliable,
                    "loadRatio", risk.loadRatio,
                    "chronicPerMatch", risk.chronicPerMatch,
                    "consecutiveAppearances", risk.consecutiveAppearances,
                    "loadComparable", risk.loadComparable,
                    "acuteMatches", risk.acuteMatches,
                    "acuteMinutes", risk.acuteMinutes));
        }
        Collections.sort(players, new Comparator<Map<String, Object>>() {
            @Override public int compare(Map<String, Object> a, Map<String, Object> b) {
                Boolean ra = (Boolean) a.get("reliable"), rb = (Boolean) b.get("reliable");
                if (ra != null && rb != null && ra.booleanValue() != rb.booleanValue()) return ra.booleanValue() ? -1 : 1;
                Integer sa = (Integer) a.get("score"), sb = (Integer) b.get("score");
                if (sa == null) return sb == null ? 0 : 1;
                if (sb == null) return -1;
                return sb.compareTo(sa);
            }
        });
        int scored = low + medium + high;
        BigDecimal healthIndex = reliable == 0 ? null
                : BigDecimal.valueOf(healthSum / reliable).setScale(3, RoundingMode.HALF_UP);
        Map<String, Object> data = Json.map(
                "teamId", teamEntry.publicId,
                "teamName", teamEntry.name,
                "healthIndex", healthIndex,
                "levelCounts", Json.map("low", low, "medium", medium, "high", high, "unknown", unknown),
                "scoredPlayers", scored,
                "reliablePlayers", reliable,
                "players", players);
        List<String> warnings = new ArrayList<String>(InjuryRiskView.notices(null));
        if (reliable < scored) warnings.add("有 " + (scored - reliable) + " 名球员样本不足，分数仅供参考");
        return Json.ok(r, data, InjuryRiskView.meta(pub, gameweek), warnings);
    }

    private String teamName(String catalogPub, String teamId) {
        if (teamId == null) return null;
        CatalogEntry entry = catalog.entry(catalogPub, teamId, "TEAM");
        return entry == null ? teamId : entry.name;
    }
}
