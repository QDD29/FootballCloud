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
        return Json.map("id", session.id, "saveId", session.lineupId, "playerId", session.playerId,
            "direction", session.direction, "tier", session.tier, "status", session.status,
            "ready", "ACTIVE".equals(session.status) && SystemTime.now() >= session.finishesAt,
            "startedAt", session.startedAt, "finishesAt", session.finishesAt, "completedAt", session.completedAt,
            "version", session.version, "planned", read(session.plannedJson), "actual", read(session.actualJson),
            "source", "SIMULATED");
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
