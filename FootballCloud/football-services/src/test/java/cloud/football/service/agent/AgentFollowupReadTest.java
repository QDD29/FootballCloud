package cloud.football.service.agent;
import cloud.football.contracts.Actor;
import cloud.football.domain.DomainException;
import cloud.football.persistence.agent.AgentRun;
import cloud.football.persistence.simulation.*;
import cloud.football.service.simulation.SimulationAccess;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class AgentFollowupReadTest {
 static class Repo extends SimulationRepository {
  List<LoanAgreement> history=new ArrayList<LoanAgreement>();List<TradeObligation> rows=new ArrayList<TradeObligation>();Transfer transfer=new Transfer();SimulationPlayer player=new SimulationPlayer();
  Repo(){transfer.id="transfer";transfer.scenarioId="scene";transfer.playerId="player";player.id="player";player.scenarioId="scene";player.displayName="Alice";for(int i=0;i<25;i++){TradeObligation o=new TradeObligation();o.id=String.format("ob-%02d",i);o.scenarioId="scene";o.clubId="club";o.transferId="transfer";o.type="INSTALLMENT";o.status="PENDING";o.amount=new java.math.BigDecimal("10.00");o.sequenceNumber=i+1;rows.add(o);}TradeObligation foreign=new TradeObligation();foreign.id="foreign";foreign.scenarioId="other";foreign.clubId="club";foreign.amount=java.math.BigDecimal.TEN;rows.add(foreign);}
  public List<Transfer> transfers(String id){return Arrays.asList(transfer);}public List<TradeObligation> obligations(String scenario,String club){return rows;}public List<LoanAgreement> loans(String id){return Collections.emptyList();}public List<LoanAgreement> loanHistory(String id){return history;}public List<TradeClause> clauses(String id){return Collections.emptyList();}public SimulationPlayer player(String id){return player;}public Registration registration(String id){return null;}public PlayerContract contract(String id){return null;}
 }
 static class Fixture {
  Repo repo=new Repo();AgentRun run=new AgentRun();Actor actor=new Actor("owner","user","USER",false);AgentTradeTools tool=new AgentTradeTools(){public JsonNode read(AgentRun r,Actor a,JsonNode args){return AgentModelGateway.parse("{\"finance\":{\"initialized\":true,\"cashBalance\":\"1000\",\"reservedObligations\":\"250\",\"availableBudget\":\"750\",\"entries\":[]}}");}};
  Fixture()throws Exception{run.lineupId="save";run.scenarioId="scene";run.clubId="club";run.lastUserSequence=5;inject("repo",repo);inject("access",new SimulationAccess(){public Scenario scenario(String id,Actor a,boolean lock){Scenario s=new Scenario();s.id="scene";return s;}public void manager(Scenario s,String club,Actor a){if(!"owner".equals(a.id))throw new DomainException("FORBIDDEN","Denied");}});}
  void inject(String name,Object value)throws Exception{java.lang.reflect.Field f=AgentTradeTools.class.getDeclaredField(name);f.setAccessible(true);f.set(tool,value);}
  JsonNode explain(String args){return tool.explain(run,actor,AgentModelGateway.parse(args));}
 }
 @Test public void paginationStatesItsRealScopeAndExcludesForeignRows()throws Exception{Fixture f=new Fixture();JsonNode r=f.explain("{\"mode\":\"FOLLOWUPS\",\"targetKind\":\"OBLIGATION\",\"page\":2}").path("basis").path("followups");assertEquals(25,r.path("total").asInt());assertEquals(5,r.path("items").size());assertEquals(25,r.path("pendingObligations").asInt());assertEquals("250.00",r.path("pendingAmountGBP").asText());assertEquals("ob-20",r.path("items").get(0).path("id").asText());}
 @Test public void explicitMissingOrWrongKindTargetNeverFallsBackToAllData()throws Exception{Fixture f=new Fixture();for(String args:new String[]{"{\"mode\":\"FOLLOWUPS\",\"targetKind\":\"OBLIGATION\",\"targetId\":\"foreign\"}","{\"mode\":\"FOLLOWUPS\",\"targetKind\":\"LOAN\",\"targetId\":\"ob-00\"}"})try{f.explain(args);fail();}catch(DomainException expected){assertEquals("NOT_FOUND",expected.code);}}
 @Test public void stateIsRereadAfterManualPayment()throws Exception{Fixture f=new Fixture();String args="{\"mode\":\"FOLLOWUPS\",\"targetKind\":\"OBLIGATION\",\"targetId\":\"ob-00\"}";assertEquals(1,f.explain(args).path("basis").path("followups").path("items").get(0).path("nextActions").size());f.repo.rows.get(0).status="SETTLED";JsonNode r=f.explain(args).path("basis").path("followups");assertEquals("SETTLED",r.path("items").get(0).path("status").asText());assertEquals(0,r.path("items").get(0).path("nextActions").size());assertEquals(24,r.path("pendingObligations").asInt());}
 @Test public void permissionAndParameterBoundariesRemainEnforced()throws Exception{Fixture f=new Fixture();for(String args:new String[]{"{\"mode\":\"CONTEXT\",\"targetKind\":\"ALL\"}","{\"mode\":\"FOLLOWUPS\",\"page\":0}","{\"mode\":\"FOLLOWUPS\",\"targetId\":\"ob-00\"}","{\"mode\":\"FOLLOWUPS\",\"targetKind\":\"OBLIGATION\",\"targetId\":\"ob-00\",\"page\":2}"})try{f.explain(args);fail();}catch(DomainException expected){assertEquals("INVALID_INPUT",expected.code);}f.actor=new Actor("other","user","ADMIN",false);try{f.explain("{\"mode\":\"FOLLOWUPS\"}");fail();}catch(DomainException expected){assertEquals("FORBIDDEN",expected.code);}}
 @Test public void historicalLoanTerminalStatesAreVisibleAndManualCompletionCannotReplay()throws Exception{Fixture f=new Fixture();LoanAgreement l=new LoanAgreement();l.id="loan";l.scenarioId="scene";l.transferId="transfer";l.playerId="player";l.borrowerClub="club";l.ownerClub="other";l.status="BOUGHT_OUT";f.repo.history.add(l);JsonNode report=f.explain("{\"mode\":\"FOLLOWUPS\",\"targetKind\":\"LOAN\",\"targetId\":\"loan\"}");assertEquals("BOUGHT_OUT",report.path("basis").path("followups").path("items").get(0).path("status").asText());assertEquals(0,report.path("basis").path("followups").path("items").get(0).path("nextActions").size());assertEquals("COMPLETED",f.tool.recoveryStatus(f.run,f.actor,"buyout","loan"));l.status="RETURNED";assertEquals("COMPLETED",f.tool.recoveryStatus(f.run,f.actor,"return","loan"));assertEquals("CHANGED",f.tool.recoveryStatus(f.run,f.actor,"buyout","loan"));assertEquals("RETURNED",f.explain("{\"mode\":\"FOLLOWUPS\",\"targetKind\":\"LOAN\",\"targetId\":\"loan\"}").path("basis").path("followups").path("items").get(0).path("status").asText());}

}
