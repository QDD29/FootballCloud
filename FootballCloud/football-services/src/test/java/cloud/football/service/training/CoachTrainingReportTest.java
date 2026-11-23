package cloud.football.service.training;

import cloud.football.contracts.*;
import cloud.football.domain.training.TrainingRules;
import cloud.football.persistence.agent.AgentSettings;
import cloud.football.service.agent.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class CoachTrainingReportTest {
    private final ObjectNode baseline=CoachTrainingReport.standard("球员甲","CM",TrainingRules.Direction.PASSING,
        Json.MAPPER.valueToTree(Json.map("shortpassing",Json.map("baselineKnown",true,"currentValue",75.00,"expectedValue",76.00))));

    @Test public void acceptsJsonNumberRoundTripButRejectsAlteredValuesAndDays() throws Exception {
        String normalized=baseline.toString().replace("75.0","75").replace("76.0","76");
        assertNotSame(baseline,CoachTrainingReport.parse(normalized,baseline));
        for(String broken:new String[]{"{}","null","[1]",normalized+" true",normalized.replace("周三","周六"),
            normalized.replace("75","99"),normalized.replace("低","HIGH"),normalized.replace("短传衔接","未知指标")})
            assertSame(baseline,CoachTrainingReport.parse(broken,baseline));
        assertTrue(baseline.path("metrics_projection").get(1).path("currentValue").isNull());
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
