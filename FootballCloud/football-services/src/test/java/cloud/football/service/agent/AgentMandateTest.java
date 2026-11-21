package cloud.football.service.agent;
import cloud.football.domain.DomainException;
import cloud.football.persistence.agent.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class AgentMandateTest {
 static ObjectNode mandate(){return (ObjectNode)Json.MAPPER.valueToTree(Json.map("summary","买一名中场","latestUserSequence",1,"sourceQuotes",Arrays.asList("买一名中场"),"operation","BUY","maxCashCommitment","100","maxAnnualSalary","20","minIncome","0","maxContractYears",3,"allowSelection",true,"selectionCriteria","中场","allowInstallments",true,"allowClauses",false,"allowedPlayerIds",Collections.emptyList(),"allowedOutgoingPlayerIds",Arrays.asList("outgoing"),"protectedPlayerIds",Arrays.asList("protected"),"unresolved",Collections.emptyList()));}
 static ObjectNode offer(){return (ObjectNode)Json.MAPPER.valueToTree(Json.map("type","PERMANENT","playerId","target","fromClub","other","toClub","mine","fee","80","terms",Json.map("cashPayerClub","mine","annualSalary","20","contractYears",3,"signingFee","10","agentFee","10","installments",Arrays.asList(Json.map("amount","40")),"exchangeAssets",Collections.emptyList(),"clauses",Collections.emptyList())));}
 interface Run{void go();}static void denied(Run r){try{r.go();fail("Expected authorization rejection");}catch(DomainException e){assertEquals("AGENT_CLARIFICATION_REQUIRED",e.code);}}
 @Test public void cashIncludesDeferredFeeSigningAndAgentFee(){ObjectNode m=mandate(),o=offer();AgentMandate.offer(m,"mine",o);((ObjectNode)o.get("terms")).put("agentFee","11");denied(()->AgentMandate.offer(m,"mine",o));}
 @Test public void buybackIsFutureIncomeForCurrentBuyerNotAdditionalCashOutlay(){ObjectNode m=mandate(),o=offer();m.put("allowClauses",true);((ObjectNode)o.get("terms")).putArray("clauses").addObject().put("type","BUYBACK").put("amount","1000");AgentMandate.offer(m,"mine",o);}
 @Test public void allThreeBonusesCountTowardTotalCashCap(){ObjectNode m=mandate(),o=offer();m.put("allowClauses",true).put("maxCashCommitment","106.03");ArrayNode a=((ObjectNode)o.get("terms")).putArray("clauses");for(String condition:Arrays.asList("GOALS","ASSISTS","HONOUR"))a.addObject().put("type","BONUS").put("conditionType",condition).put("threshold","1").put("amount","2.01");AgentMandate.offer(m,"mine",o);m.put("maxCashCommitment","106.02");denied(()->AgentMandate.offer(m,"mine",o));}
 @Test public void fractionalContractLimitCannotBecomeAnIntegerSilently(){ObjectNode m=mandate();m.put("maxContractYears",2.5);AgentRun r=new AgentRun();r.lastUserSequence=1;AgentMessage u=new AgentMessage();u.role="user";u.text="买一名中场";denied(()->AgentMandate.validate(m,r,Arrays.asList(u)));}
 @Test public void followupCannotSwitchToAnotherPlayersClauseOrInstallment(){ObjectNode m=mandate();m.put("allowSelection",false);m.withArray("allowedPlayerIds").add("target");AgentMandate.followupPlayer(m,"target");denied(()->AgentMandate.followupPlayer(m,"other-player"));m.put("allowSelection",true);AgentMandate.followupPlayer(m,"other-player");}
 @Test public void salaryAndYearsCannotExceedMandate(){ObjectNode m=mandate(),o=offer();((ObjectNode)o.get("terms")).put("annualSalary","21");denied(()->AgentMandate.offer(m,"mine",o));((ObjectNode)o.get("terms")).put("annualSalary","20").put("contractYears",4);denied(()->AgentMandate.offer(m,"mine",o));}
 @Test public void exchangeOpeningSalaryCannotReplaceTheExplicitCeiling(){
  AgentRun run=new AgentRun();run.lastUserSequence=1;
  for(String text:Arrays.asList("转入球员完整年薪上限500万英镑，年薪先报300万英镑。",
      "转入球员年薪先报300万英镑，完整年薪上限500万英镑。",
      "转入球员完整年薪上限500万英镑，先报300万英镑年薪。")){
   AgentMessage user=new AgentMessage();user.role="user";user.text=text;
   ObjectNode terms=mandate().put("operation","SWAP").put("maxAnnualSalary","5000000");
   terms.putArray("sourceQuotes").add(text);
   AgentMandate.validate(terms,run,Arrays.asList(user));
   terms.put("maxAnnualSalary","6000000");
   denied(()->AgentMandate.validate(terms,run,Arrays.asList(user)));
  }
 }
 @Test public void arbitraryTargetRequiresSelectionAuthority(){ObjectNode m=mandate();m.put("allowSelection",false);denied(()->AgentMandate.offer(m,"mine",offer()));m.withArray("allowedPlayerIds").add("target");AgentMandate.offer(m,"mine",offer());}
 @Test public void reversingTheCashPayerCannotBypassMinimumIncome(){ObjectNode m=mandate(),o=offer();m.put("operation","SELL").put("minIncome","10");o.put("fromClub","mine").put("toClub","other").put("playerId","outgoing");((ObjectNode)o.get("terms")).put("cashPayerClub","mine");denied(()->AgentMandate.offer(m,"mine",o));}
 @Test public void sellDirectionAndOutgoingProtectionAreEnforced(){ObjectNode m=mandate(),o=offer();m.put("operation","SELL").put("minIncome","81");o.put("fromClub","mine").put("toClub","other").put("playerId","outgoing");((ObjectNode)o.get("terms")).put("cashPayerClub","other");denied(()->AgentMandate.offer(m,"mine",o));m.put("minIncome","80");AgentMandate.offer(m,"mine",o);o.put("playerId","protected");denied(()->AgentMandate.offer(m,"mine",o));}
 @Test public void loanDatesAndSalaryShareMustMatch(){ObjectNode m=mandate(),o=offer();m.put("operation","LOAN_IN").put("loanEndAt","2030-01-01T00:00:00Z").put("borrowerSalarySharePercent","50");o.put("type","LOAN").put("loanEndAt","2030-01-01T00:00:00Z");((ObjectNode)o.get("terms")).put("borrowerSalarySharePercent","50");AgentMandate.offer(m,"mine",o);o.put("loanEndAt","2031-01-01T00:00:00Z");denied(()->AgentMandate.offer(m,"mine",o));}
 @Test public void noImplicitInstallmentOrClauseAuthority(){ObjectNode m=mandate(),o=offer();m.put("allowInstallments",false);denied(()->AgentMandate.offer(m,"mine",o));m.put("allowInstallments",true);((ObjectNode)o.get("terms")).putArray("clauses").addObject().put("type","BONUS").put("amount","1");denied(()->AgentMandate.offer(m,"mine",o));m.put("allowClauses",true);denied(()->AgentMandate.offer(m,"mine",o));}
 @Test public void exchangeCannotIncludeAnUnapprovedPlayer(){ObjectNode m=mandate(),o=offer();m.put("operation","SWAP");((ObjectNode)o.get("terms")).putArray("exchangeAssets").addObject().put("playerId","not-authorized");denied(()->AgentMandate.offer(m,"mine",o));}
 @Test public void onlyUserQuotesCanAuthorizeAndLatestMessageMustMatch(){AgentRun r=new AgentRun();r.lastUserSequence=1;AgentMessage a=new AgentMessage();a.role="assistant";a.text="买一名中场";ObjectNode m=mandate();denied(()->AgentMandate.validate(m,r,Arrays.asList(a)));a.role="user";AgentMandate.validate(m,r,Arrays.asList(a));r.lastUserSequence=2;denied(()->AgentMandate.validate(m,r,Arrays.asList(a)));}
 @Test public void unresolvedOrOldRequirementsCannotEnableWrites(){AgentRun r=new AgentRun();ObjectNode m=mandate();r.lastUserSequence=2;r.requirementsSequence=1;r.requirementsJson=m.toString();denied(()->AgentMandate.ready(r));r.requirementsSequence=2;m.withArray("unresolved").add("预算？");r.requirementsJson=m.toString();denied(()->AgentMandate.ready(r));}
 @Test public void aLaterToolReplyCannotRewriteReadyRequirementsInSameUserTurn(){
  AgentRun r=new AgentRun();r.lastUserSequence=r.requirementsSequence=1;r.requirementsJson=mandate().toString();AgentMessage u=new AgentMessage();u.role="user";u.text="买一名中场";
  ObjectNode changed=mandate().put("maxCashCommitment","99999999");denied(()->AgentMandate.validate(changed,r,Arrays.asList(u)));
 }
}
