// 用途：组装公开负荷风险、计算模型和来源说明。
package cloud.football.service.injury;

import cloud.football.domain.health.InjuryRiskRules;
import cloud.football.service.support.Json;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class InjuryRiskView {
    private InjuryRiskView() {}

    static Map<String, Object> model() {
        Map<String, Object> weights = Json.map(
                "loadSpike", 0.50, "matchVolume", 0.35, "consecutiveAppearances", 0.15);
        return Json.map(
                "ruleVersion", InjuryRiskRules.VERSION,
                "anchor", "该球员最近一场比赛；窗口全部按场次与轮次计数",
                "windows", Json.map("acuteMatches", InjuryRiskRules.ACUTE_MATCHES,
                        "chronicMatches", InjuryRiskRules.CHRONIC_MATCHES),
                "thresholds", Json.map("high", InjuryRiskRules.HIGH_THRESHOLD, "medium", InjuryRiskRules.MEDIUM_THRESHOLD, "loadRatioFrom", 1.0,
                        "appearanceMinutes", InjuryRiskRules.APPEARANCE_MINUTES,
                        "consecutiveFloor", InjuryRiskRules.CONSECUTIVE_FLOOR,
                        "consecutiveFull", InjuryRiskRules.CONSECUTIVE_FULL),
                "weights", weights,
                "positionMultipliers", Json.map("GK", InjuryRiskRules.positionMultiplier("GK"), "DEF", InjuryRiskRules.positionMultiplier("DEF"),
                        "MID", InjuryRiskRules.positionMultiplier("MID"), "FWD", InjuryRiskRules.positionMultiplier("FWD")),
                "reliability", Json.map("minMinutes", InjuryRiskRules.MIN_RELIABLE_MINUTES,
                        "minAppearances", InjuryRiskRules.MIN_RELIABLE_APPEARANCES,
                        "minComparableChronicPerMatch", InjuryRiskRules.MIN_COMPARABLE_CHRONIC_PER_MATCH),
                "limits", "仅基于公开逐场出场分钟；不是医学诊断；不预测具体伤病部位或复出时间");
    }

    static Map<String, Object> score(InjuryRiskRules.Risk risk) {
        return Json.map(
                "score", risk.score,
                "level", risk.level,
                "reliable", risk.reliable,
                "acuteMinutes", risk.acuteMinutes,
                "acuteMatches", risk.acuteMatches,
                "chronicMinutes", risk.chronicMinutes,
                "chronicPerMatch", risk.chronicPerMatch,
                "loadRatio", risk.loadRatio,
                "consecutiveAppearances", risk.consecutiveAppearances,
                "loadComparable", risk.loadComparable,
                "appearances", risk.appearances,
                "totalMinutes", risk.totalMinutes,
                "anchorGameweek", risk.anchorGameweek,
                "anchorMatchId", risk.anchorMatchId);
    }

    static List<Map<String, Object>> factors(InjuryRiskRules.Risk risk) {
        List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
        for (InjuryRiskRules.Factor factor : risk.factors) {
            list.add(Json.map("code", factor.code, "label", factor.label, "weight", factor.weight,
                    "value", factor.value, "describe", factor.describe()));
        }
        return list;
    }

    static Map<String, Object> coverage(InjuryRiskRules.Risk risk) {
        return Json.map("appearances", risk.appearances, "totalMinutes", risk.totalMinutes,
                "reliable", risk.reliable);
    }

    static Map<String, Object> meta(String pub, Integer gameweek) {
        return Json.map("ruleVersion", InjuryRiskRules.VERSION,
                "realPublicationId", pub,
                "asOfGameweek", gameweek,
                "disclaimer", "负荷风险提示，不是医学诊断");
    }

    static List<String> notices(InjuryRiskRules.Risk risk) {
        List<String> list = new ArrayList<String>();
        list.add("窗口按场次计算：近 " + InjuryRiskRules.ACUTE_MATCHES + " 场与近 "
                + InjuryRiskRules.CHRONIC_MATCHES + " 场，锚点为该球员最近一场比赛");
        list.add("风险分只基于公开逐场出场分钟，不代表医学结论");
        if (risk != null && !risk.reliable) list.add("样本不足（不足 450 分钟或不足 6 次出场），分数仅供参考");
        if (risk != null && !risk.loadComparable) list.add("近 8 场场均分钟过低，负荷突增指标不参与评分");
        return list;
    }
}
