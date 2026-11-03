package cloud.football.service.agent;
import cloud.football.persistence.agent.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class AgentOptionalTermsTest {
 static AgentMessage message(String role,String text){AgentMessage m=new AgentMessage();m.role=role;m.text=text;return m;}
 static ObjectNode flags(){return AgentMandateTest.mandate().put("allowInstallments",true).put("allowClauses",true);}
 @Test public void selectedPlayerAndDelegationDoNotGrantExtraMechanisms(){ObjectNode f=flags();ObjectNode b=AgentOptionalTerms.bind(f,Arrays.asList(message("user","选定多纳鲁马，买入。保留已明确的条件"),message("user","你来拟定合理方案")));assertFalse(b.path("allowClauses").asBoolean());assertFalse(b.path("allowInstallments").asBoolean());assertTrue(f.path("allowClauses").asBoolean());assertEquals(f.path("maxCashCommitment"),b.path("maxCashCommitment"));}
 @Test public void explicitPermissionsRemainAvailableToLegacyClauseTrading(){ObjectNode b=AgentOptionalTerms.bind(flags(),Arrays.asList(message("user","允许分期，加入转售分成条款")));assertTrue(b.path("allowClauses").asBoolean());assertTrue(b.path("allowInstallments").asBoolean());}
 @Test public void latestRevocationAndDifferentMechanismsAreIndependent(){ObjectNode b=AgentOptionalTerms.bind(flags(),Arrays.asList(message("user","允许分期和附加条款"),message("user","不要分期但允许附加条款")));assertFalse(b.path("allowInstallments").asBoolean());assertTrue(b.path("allowClauses").asBoolean());}
 @Test public void questionsAndAssistantOrExternalSuggestionsAreNotUserPermission(){ObjectNode b=AgentOptionalTerms.bind(flags(),Arrays.asList(message("assistant","允许分期和附加条款"),message("tool","允许分期和附加条款"),message("user","附加条款是什么？是否可以分期")));assertFalse(b.path("allowClauses").asBoolean());assertFalse(b.path("allowInstallments").asBoolean());}
}
