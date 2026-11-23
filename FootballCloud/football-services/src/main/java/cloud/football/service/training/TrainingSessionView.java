// 用途：组装训练状态与计划、实际结果的响应字段。
package cloud.football.service.training;

import cloud.football.domain.DomainException;
import cloud.football.persistence.simulation.TrainingSession;
import cloud.football.service.support.Json;
import cloud.football.service.support.SystemTime;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;

final class TrainingSessionView {
    private TrainingSessionView() {}

    static Map<String, Object> session(TrainingSession session) {
        JsonNode evidence = read(session.evidenceJson);
        if (evidence == null) evidence = Json.MAPPER.createObjectNode();
        return Json.map("report",report(session,evidence),"reportArchived",evidence.has("archivedReport"),"id", session.id, "saveId", session.lineupId, "playerId", session.playerId,
            "direction", session.direction, "tier", session.tier, "status", session.status,
            "ready", "ACTIVE".equals(session.status) && SystemTime.now() >= session.finishesAt,
            "startedAt", session.startedAt, "finishesAt", session.finishesAt, "completedAt", session.completedAt,
            "version", session.version, "planned", read(session.plannedJson), "actual", read(session.actualJson),
            "source", "SIMULATED");
    }

    static JsonNode report(TrainingSession session, JsonNode evidence) {
        JsonNode planned=read(session.plannedJson);
        JsonNode standard=CoachTrainingReport.standard(evidence.path("playerName").asText("该球员"),
            evidence.path("position").asText(),cloud.football.domain.training.TrainingRules.Direction.valueOf(session.direction),
            planned == null ? Json.MAPPER.createObjectNode() : planned);
        JsonNode archived=evidence.get("archivedReport");
        return CoachTrainingReport.valid(archived,standard) ? archived : standard;
    }

    static JsonNode read(String json) {
        if (json == null) {
            return null;
        }
        try {
            return Json.MAPPER.readTree(json);
        } catch (Exception e) {
            throw new DomainException("DATASET_INVALID", "训练历史数据格式错误");
        }
    }
}
