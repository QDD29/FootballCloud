// 用途：组装现实赛程和逐场统计的响应数据。
package cloud.football.service.real;

import cloud.football.domain.DomainException;
import cloud.football.persistence.real.RealMatch;
import cloud.football.persistence.real.RealPlayerMatch;
import cloud.football.persistence.real.RealTeamMatch;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

final class RealMatchView {
    private static final String[] TEAM_METRICS = {"possessionPercentage", "totalScoringAtt", "ontargetScoringAtt",
        "totalPass", "accuratePass", "totalTackle", "expectedGoals", "totalYelCard", "totalRedCard", "saves"};

    private RealMatchView() {}

    static Map<String, Object> fixture(RealMatch match) {
        return Json.map("id", match.publicId, "seasonId", match.seasonId, "stageId", match.stageId,
            "homeTeamId", match.homeTeamId, "awayTeamId", match.awayTeamId, "kickoffUtc", match.kickoffUtc,
            "sourceGameweek", match.gameweek, "finished", match.finished, "homeGoals", match.homeGoals,
            "awayGoals", match.awayGoals, "rawFields", rawFields(match.rawJson), "sourcePath", match.sourcePath,
            "logicalRow", match.logicalRow, "packageHash", match.packageHash);
    }

    static Map<String, Object> player(RealPlayerMatch player) {
        return Json.map("playerId", player.playerId, "matchId", player.matchId,
            "sourceGroupingTeamId", player.sourceGroupingTeamId, "matchTeamId", player.matchTeamId,
            "attributionQuality", player.attributionQuality, "minutes", player.minutes, "starts", player.starts,
            "goals", player.goals, "fplAssists", player.fplAssists, "ownGoals", player.ownGoals,
            "yellowCards", player.yellowCards, "redCards", player.redCards, "saves", player.saves,
            "fplCleanSheets", player.fplCleanSheets, "fplElement", player.fplElement,
            "rawFields", rawFields(player.rawJson), "sourcePath", player.sourcePath, "logicalRow", player.logicalRow);
    }

    static Map<String, Object> team(RealTeamMatch team) {
        return Json.map("teamId", team.teamId, "venue", team.venue, "metrics", teamMetrics(team),
            "rawFields", rawFields(team.rawJson), "sourcePath", team.sourcePath, "logicalRow", team.logicalRow);
    }

    static JsonNode rawFields(String raw) {
        try {
            return Json.MAPPER.readTree(raw);
        } catch (Exception e) {
            throw new DomainException("DATASET_INVALID", "存储的来源记录无法解析");
        }
    }

    private static Map<String, Object> teamMetrics(RealTeamMatch team) {
        JsonNode raw = rawFields(team.rawJson);
        Map<String, Object> metrics = new LinkedHashMap<>();
        for (String code : TEAM_METRICS) {
            String value = raw.has(code) ? raw.path(code).asText() : null;
            BigDecimal number = null;
            if (value != null && !value.trim().isEmpty()) {
                try {
                    number = new BigDecimal(value);
                } catch (NumberFormatException e) {
                    throw new DomainException("DATASET_INVALID", "球队统计数值无效: " + code);
                }
            }
            metrics.put(code, Json.map("value", number, "raw", value, "quality", number == null ? "UNKNOWN" : "AVAILABLE",
                "sourceDefinition", "PL_R3", "definitionVersion", team.definitionVersion));
        }
        return metrics;
    }
}
