package cloud.football.service.training;

import cloud.football.contracts.*;
import cloud.football.domain.training.TrainingRules;
import cloud.football.persistence.agent.AgentSettings;
import cloud.football.persistence.simulation.TrainingSession;
import cloud.football.service.agent.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class CoachTrainingReportTest {
    private final ObjectNode baseline=CoachTrainingReport.standard("球员甲","CM",TrainingRules.Direction.PASSING,3,
        Json.MAPPER.valueToTree(Json.map("shortpassing",Json.map("baselineKnown",true,"currentValue",75.00,"expectedValue",76.00))));

    @Test public void acceptsJsonNumberRoundTripButRejectsAlteredValuesAndDays() throws Exception {
        String normalized=baseline.toString().replace("75.0","75").replace("76.0","76");
        assertNotSame(baseline,CoachTrainingReport.parse(normalized,baseline));
        for(String broken:new String[]{"{}","null","[1]",normalized+" true",normalized.replace("第3天","第6天"),
            normalized.replace("75","99"),normalized.replace("低","HIGH"),normalized.replace("短传衔接","未知指标")})
            assertSame(baseline,CoachTrainingReport.parse(broken,baseline));
        assertTrue(baseline.path("metrics_projection").get(1).path("currentValue").isNull());
    }

    @Test public void adviceUsesDrillsAndOmitsUnknownsAndBoilerplate() {
        assertFalse(CoachTrainingReport.PROMPT.contains("区分计划预估与比赛实绩"));
        for (TrainingRules.Direction direction : TrainingRules.Direction.values()) {
            ObjectNode plan=CoachTrainingReport.standard("球员甲","UNKNOWN",direction,1,Json.MAPPER.createObjectNode());
            assertTrue(CoachTrainingReport.valid(plan,plan));
            assertFalse(plan.toString().matches(".*(UNKNOWN|位置不足|预估|实绩|队医).*"));
            assertTrue(plan.path("tactical_advice").asText().matches(".*(组|休息|对抗).*"));
        }
        ObjectNode archived=baseline.deepCopy().put("tactical_advice",
            "位置信息不足，不猜测具体位置。接球前先看两侧。临近比赛时减少对抗。以上为训练计划预估，不是比赛实绩。");
        String expected="接球前先看两侧。临近比赛时减少对抗。";
        assertEquals(expected,CoachTrainingReport.forDisplay(archived,baseline).path("tactical_advice").asText());
        assertTrue(archived.path("tactical_advice").asText().contains("不猜测"));
        assertEquals(expected,CoachTrainingReport.parse(archived.toString(),baseline).path("tactical_advice").asText());
        archived.put("tactical_advice","位置未知。仅供参考。");
        assertEquals(baseline,CoachTrainingReport.forDisplay(archived,baseline));
    }

    @Test public void plansMatchAnyPositiveDurationAndRequireEveryDayInOrder() {
        for (int n=1;n<=31;n++) {
            ObjectNode plan=CoachTrainingReport.standard("球员甲","",TrainingRules.Direction.SHOOTING,n,Json.MAPPER.createObjectNode());
            JsonNode lessons=plan.path("weekly_schedule");
            assertEquals(n,lessons.size());
            for (int i=0;i<n;i++) assertEquals("第"+(i+1)+"天",lessons.get(i).path("day").asText());
            if (n==1) assertTrue(lessons.toString().matches(".*热身.*射门.*放松.*"));
            assertTrue(CoachTrainingReport.valid(plan,plan));
            ObjectNode incomplete=plan.deepCopy();
            incomplete.withArray("weekly_schedule").remove(0);
            assertSame(plan,CoachTrainingReport.parse(incomplete.toString(),plan));
        }
    }

    @Test public void legacyReportKeepsItsEvidenceAndUsesTheSelectedDuration() {
        TrainingSession session=new TrainingSession();
        session.direction="PASSING";
        ObjectNode evidence=Json.MAPPER.createObjectNode();
        ObjectNode archived=CoachTrainingReport.standard("球员甲","",TrainingRules.Direction.PASSING,5,Json.MAPPER.createObjectNode());
        archived.put("summary","注意接应时机。");
        int i=0;
        for (JsonNode item:archived.path("weekly_schedule")) ((ObjectNode)item).put("day","周"+"一二三四五".charAt(i++));
        evidence.set("archivedReport",archived);
        for (TrainingRules.Tier tier:TrainingRules.Tier.values()) {
            session.tier=tier.name();
            JsonNode view=TrainingSessionView.report(session,evidence);
            assertEquals(TrainingRules.hours(tier)/24,view.path("weekly_schedule").size());
            assertEquals("第1天",view.path("weekly_schedule").get(0).path("day").asText());
            assertEquals("注意接应时机。",view.path("summary").asText());
            assertEquals("周一",archived.path("weekly_schedule").get(0).path("day").asText());
        }
    }

    @Test public void reportRouteReturnsSchemaCheckedModelOrEvidencePlan() throws Exception {
        for(String mode:new String[]{"normal","malformed","offline"}) {
            TrainingAssistant assistant=new TrainingAssistant();
            TrainingAssistantTest.set(assistant,"training",new TrainingServiceBean(){
                public ApiResponse handle(ApiRequest r,Actor actor) {
                    assertEquals("GET",r.method);
                    return Json.ok(r,Collections.singletonList(Json.map("id","lesson","report",baseline)));
                }});
            TrainingAssistantTest.set(assistant,"settings",new TrainingAssistantTest.Settings());
            TrainingAssistantTest.set(assistant,"identity",new TrainingAssistantTest.Identity());
            TrainingAssistantTest.set(assistant,"model",new AgentModelGateway(){
                public Reply complete(AgentSettings s,String system,ArrayNode msgs,ArrayNode tools) {
                    assertTrue(system.contains("负荷"));assertEquals(0,tools.size());
                    if ("offline".equals(mode))throw new javax.ejb.EJBException(
                        new AgentProviderFailure("AGENT_PROVIDER_TIMEOUT","timeout",0,0));
                    String content="normal".equals(mode)?baseline.deepCopy().put("summary","观察并改善有压接球质量").toString():"{}";
                    return new Reply(Json.MAPPER.createObjectNode().put("content",content),0,0);
                }});
            ApiRequest r=new ApiRequest();r.method="POST";r.path="/me/lineup-saves/example/training/assistant";
            r.body="{\"playerId\":\"player\",\"reportSessionId\":\"lesson\"}";r.sessionToken="session";
            ApiResponse response=assistant.handle(r,new Actor("owner","owner","USER",false));
            JsonNode report=Json.MAPPER.readTree(response.json).path("data").path("report");
            assertEquals(200,response.status);assertTrue(CoachTrainingReport.valid(report,baseline));
            assertEquals("normal".equals(mode),report.path("summary").asText().startsWith("观察"));
        }
    }
}
