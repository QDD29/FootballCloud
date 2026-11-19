// 用途：处理模拟转会报价、预算、谈判和结算。
package cloud.football.service.simulation;

import cloud.football.contracts.Actor;
import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import cloud.football.domain.DomainException;
import cloud.football.domain.identity.Passwords;
import cloud.football.domain.simulation.TransferRules;
import cloud.football.persistence.simulation.*;
import cloud.football.service.game.GameServiceBean;
import cloud.football.service.support.Json;
import cloud.football.service.support.DomainEndpoint;
import cloud.football.service.support.Requests;
import com.fasterxml.jackson.databind.JsonNode;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** All commands run in a single EJB transaction; the scenario write lock serializes settlement. */
@Stateless @LocalBean public class TransferServiceBean implements DomainEndpoint {
 @EJB private SimulationRepository repo;
 @EJB private SimulationAccess access;
 @EJB private TradeRosterServiceBean roster;
 @EJB private TradeExtrasServiceBean extras;
 @EJB private GameServiceBean game;
 @EJB private TrainingRepository training;
 @EJB private cloud.football.persistence.personal.LineupSaveRepository lineupSaves;

 private String id(String prefix){return prefix+UUID.randomUUID();}
 private static DomainException invalid(String message){return new DomainException("INVALID_INPUT",message);}
 private boolean isFreeAgent(TransferOffer offer){
  if(!SimulationAccess.FREE_AGENT.equals(offer.fromClub))return false;
  SimulationPlayerProfile profile=repo.profile(offer.playerId);
  return profile!=null&&offer.scenarioId.equals(profile.scenarioId)&&"FREE_AGENT".equals(profile.contractStatus);
 }
 private void ownership(Scenario scenario,TransferOffer offer,Registration registration){
  if(registration==null||!scenario.id.equals(registration.scenarioId))throw new DomainException("DATASET_INVALID","模拟注册记录不存在");
  if(!SimulationAccess.FREE_AGENT.equals(offer.fromClub)){
   TransferRules.ownership(offer.fromClub,registration.owningClub,registration.activeLoanId,registration.reservedOfferId,offer.id);return;
  }
  if(!isFreeAgent(offer)||registration.owningClub!=null||registration.playingClub!=null)
   throw new DomainException("UNKNOWN_MEMBERSHIP","只有明确确认的模拟自由球员才能无转会费签约");
  if(registration.activeLoanId!=null)throw new DomainException("ACTIVE_LOAN","活跃租借不能自由签约");
  if(registration.reservedOfferId!=null&&!offer.id.equals(registration.reservedOfferId))throw new DomainException("PLAYER_RESERVED","球员已被其他报价占用");
 }

 @Override public ApiResponse handle(ApiRequest r,Actor actor){
  Requests.authenticated(actor);JsonNode body=Json.body(r);
  if(r.path.startsWith("/offers/"))return offerCommand(r,actor,body,null);
  String[] parts=r.path.split("/");
  if(parts.length<4)throw new DomainException("NOT_FOUND","转会接口不存在");
  Scenario scenario=access.scenario(parts[2],actor,!"GET".equals(r.method));
  String route=parts[3];
  if("offers".equals(route))return offers(r,actor,body,scenario);
  if("transfers".equals(route))return transfers(r,scenario);
  if("finance".equals(route))return finance(r,actor,body,scenario);
  if("valuation".equals(route))return valuation(r,actor,scenario);
  if("rules".equals(route)){Requests.method(r,"GET");return Json.ok(r,TradeAiPolicy.defaults());}
  if("obligations".equals(route))return obligations(r,actor,body,scenario,parts);
  if("loans".equals(route))return loans(r,actor,body,scenario,parts);
  if("players".equals(route)&&parts.length==6&&"memberships".equals(parts[5])){
   Requests.method(r,"GET");access.player(scenario,parts[4]);
   return Json.ok(r,Json.map("registration",repo.registration(parts[4]),"history",repo.history(scenario.id,parts[4]),"context","SIMULATION"));
  }
  if("clock".equals(route)){
   if("GET".equals(r.method)){Map<String,Object> clock=cloud.football.service.support.SystemTime.facts(scenario);clock.put("simulationClock",clock.get("currentTime"));clock.put("activeLoans",repo.loans(scenario.id));clock.put("openOffers",openOffers(scenario));return Json.ok(r,clock);}
   Requests.method(r,"POST");access.owner(scenario,actor);return advance(r,scenario,actor,body);
  }
  if("commands".equals(route)&&parts.length==5){
   Requests.method(r,"GET");String command=r.parameter("commandType");
   if(command==null)throw invalid("commandType必填");
   CommandReceipt receipt=repo.receipt(receiptId(actor.id,scenario.id,command,parts[4]));
   if(receipt==null)throw new DomainException("NOT_FOUND","命令回执不存在");
   return new ApiResponse(receipt.responseStatus,receipt.responseJson);
  }
  throw new DomainException("NOT_FOUND","转会接口不存在");
 }

 private ApiResponse offers(ApiRequest r,Actor actor,JsonNode body,Scenario s){
  if("GET".equals(r.method)){
   String acting=r.parameter("actingClub");access.manager(s,acting,actor);
   List<Object> out=new ArrayList<Object>();
   for(TransferOffer o:repo.offers(s.id)){
    String box=r.parameter("box")==null?r.parameter("direction"):r.parameter("box");
    boolean include="inbox".equals(box)?o.fromClub.equals(acting):"outbox".equals(box)?o.toClub.equals(acting):
     o.fromClub.equals(acting)||o.toClub.equals(acting);
    if(include&&(r.parameter("status")==null||r.parameter("status").equals(o.status)))out.add(offerView(o,access.manages(o.fromClub,actor),access.manages(o.toClub,actor)));
   }
   return paged(r,out);
  }
  Requests.method(r,"POST");
  if(body.hasNonNull("idempotencyKey")){CommandReceipt cached=existing(r,s,actor,body,"offer:create");if(cached!=null)return new ApiResponse(cached.responseStatus,cached.responseJson);}
  TransferOffer o=new TransferOffer();o.id=id("offer-");o.scenarioId=s.id;
  o.playerId=Requests.text(body,"playerId");o.fromClub=Requests.text(body,"fromClub");o.toClub=Requests.text(body,"toClub");
  String acting=Requests.text(body,"actingClub");access.manager(s,acting,actor);
  access.club(s,o.fromClub);access.club(s,o.toClub);access.player(s,o.playerId);
  if(o.fromClub.equals(o.toClub)||!acting.equals(o.toClub)&&!acting.equals(o.fromClub))throw invalid("代表球队与交易双方不一致");
  o.status="DRAFT";terms(o,body);
  Registration reg=repo.registration(o.playerId);
  ownership(s,o,reg);
  repo.save(o);OfferTerms extra=new OfferTerms();extra.offerId=o.id;extra.scenarioId=s.id;
  updateStructure(extra,o,body);repo.save(extra);
  event(s,o,actor,acting,null,"DRAFT","CREATE",null,null,r.requestId);
  repo.flush();ApiResponse created=Json.ok(r,offerView(o,acting.equals(o.fromClub),acting.equals(o.toClub)));
  if(body.hasNonNull("idempotencyKey"))saveReceipt(r,s,actor,body,"offer:create",created);
  return created;
 }

 private ApiResponse transfers(ApiRequest r,Scenario s){
  Requests.method(r,"GET");List<Object> values=new ArrayList<Object>();
  for(Transfer t:repo.transfers(s.id)){
   if(r.parameter("playerId")!=null&&!r.parameter("playerId").equals(t.playerId))continue;
   if(r.parameter("type")!=null&&!r.parameter("type").equals(t.type))continue;
   if(r.parameter("clubId")!=null&&!r.parameter("clubId").equals(t.fromClub)&&!r.parameter("clubId").equals(t.toClub))continue;
   SimulationPlayer player=repo.player(t.playerId);SimulationClub source=repo.club(t.fromClub),target=repo.club(t.toClub);
   values.add(Json.map("id",t.id,"offerId",t.offerId,"playerId",t.playerId,"playerName",player==null?null:player.displayName,
    "fromClub",t.fromClub,"fromClubName",source==null?SimulationAccess.FREE_AGENT.equals(t.fromClub)?"模拟自由球员":null:source.name,"toClub",t.toClub,"toClubName",target==null?null:target.name,
    "fromLeague",t.fromLeague,"toLeague",t.toLeague,"type",t.type,"fee",t.fee.toPlainString(),"currency","GBP",
    "completedAt",SimulationViews.time(t.completedAt),"recordedAt",SimulationViews.time(t.recordedAt),"context","SIMULATION"));
  }
  return Json.ok(r,Json.map("transfers",values,"events",repo.events(s.id)));
 }

 private ApiResponse finance(ApiRequest r,Actor actor,JsonNode body,Scenario s){
  String club="GET".equals(r.method)?r.parameter("actingClub"):Requests.text(body,"actingClub");
  access.manager(s,club,actor);
  if("GET".equals(r.method)){
   FinanceAccount account=repo.finance(club,false);
   return Json.ok(r,financeResponse(s,club,account));
  }
  Requests.method(r,"POST");String command="finance:initialize:"+club;
  if(lineupSaves!=null&&lineupSaves.byScenario(s.id)!=null)
   throw new DomainException("BUDGET_LOCKED","存档预算已在创建时设定，不能重新初始化");
  CommandReceipt cached=existing(r,s,actor,body,command);if(cached!=null)return new ApiResponse(cached.responseStatus,cached.responseJson);
  BigDecimal newBalance=TradeMath.optional(body,"initialBudget",TradeMath.DEFAULT_BUDGET);
  FinanceAccount account=repo.finance(club,true);long now=System.currentTimeMillis();
  if(account==null){
   account=new FinanceAccount();account.clubId=club;account.scenarioId=s.id;account.cashBalance=newBalance;
   account.initialBalance=newBalance;account.reservedObligations=TradeMath.ZERO;account.initializedAt=now;
   account.budgetOrigin="USER_INITIALIZED";repo.save(account);
   financeEntry(s,account,null,null,actor,"INIT",newBalance,"用户确认的模拟初始预算",now);
  }else{
   if(account.firstSettlementAt!=null)throw new DomainException("BUDGET_LOCKED","首次成交后不可修改初始资金");
   if(!body.has("expectedVersion"))throw invalid("调整初始预算须提供expectedVersion");
   TransferRules.version(account.version,Requests.version(body));
   BigDecimal old=account.cashBalance;account.initialBalance=newBalance;account.cashBalance=newBalance;
   account.budgetOrigin="USER_INITIALIZED";
   financeEntry(s,account,null,null,actor,"INITIAL_BUDGET_ADJUSTMENT",newBalance.subtract(old),
    body.hasNonNull("reason")?Requests.text(body,"reason"):"首次成交前调整模拟初始资金",now);
  }
  repo.flush();ApiResponse result=Json.ok(r,financeResponse(s,club,account));saveReceipt(r,s,actor,body,command,result);return result;
 }

 private ApiResponse valuation(ApiRequest r,Actor actor,Scenario s){
  Requests.method(r,"GET");String playerId=r.parameter("playerId");
  if(playerId==null)throw invalid("playerId必填");SimulationPlayer player=access.player(s,playerId);
  return Json.ok(r,valuationView(s,player));
 }

 private Map<String,Object> financeView(FinanceAccount a){return Json.map("clubId",a.clubId,"cashBalance",a.cashBalance.toPlainString(),
  "initialBalance",a.initialBalance.toPlainString(),"reservedObligations",a.reservedObligations.toPlainString(),
  "availableBudget",TradeMath.available(a.cashBalance,a.reservedObligations).toPlainString(),"firstSettlementAt",a.firstSettlementAt,
  "version",a.version,"currency","GBP","source","SIMULATED","budgetOrigin",a.budgetOrigin);}

 private Map<String,Object> financeResponse(Scenario s,String club,FinanceAccount account){
  BigDecimal salary=repo.annualSalaryCommitment(s.id,club);
  List<FinanceEntry> entries=repo.financeEntries(s.id,club);
  BigDecimal income=TradeMath.ZERO,expenses=TradeMath.ZERO;
  for(FinanceEntry entry:entries)if(entry.transferId!=null&&entry.amount!=null){
   if(entry.amount.signum()>0)income=income.add(entry.amount);
   else expenses=expenses.subtract(entry.amount);
  }
  return Json.map("initialized",account!=null,"canEditInitialBudget",(lineupSaves==null||lineupSaves.byScenario(s.id)==null)&&(account==null||account.firstSettlementAt==null),
   "clubId",club,"cashBalance",account==null?TradeMath.ZERO.toPlainString():account.cashBalance.toPlainString(),
   "initialBalance",account==null?null:account.initialBalance.toPlainString(),
   "reservedObligations",account==null?TradeMath.ZERO.toPlainString():account.reservedObligations.toPlainString(),
   "availableBudget",account==null?TradeMath.ZERO.toPlainString():TradeMath.available(account.cashBalance,account.reservedObligations).toPlainString(),
   "suggestedInitialBudget",TradeMath.DEFAULT_BUDGET.toPlainString(),"suggestionSource","SIMULATED_DEFAULT",
   "annualSalaryCommitment",salary.toPlainString(),"version",account==null?null:account.version,
   "budgetOrigin",account==null?null:account.budgetOrigin,"currency","GBP","entries",entries,
   "settledIncome",income.toPlainString(),"settledExpenses",expenses.toPlainString(),
   "netCashFlow",income.subtract(expenses).toPlainString());
 }

 private Map<String,Object> offerView(TransferOffer o,boolean from,boolean to){
  Map<String,Object> view=SimulationViews.offer(o,from,to);SimulationPlayer p=repo.player(o.playerId);
  SimulationClub source=repo.club(o.fromClub),target=repo.club(o.toClub);
  OfferTerms terms=repo.terms(o.id);
  view.put("playerName",p==null?null:p.displayName);view.put("fromClubName",source==null?SimulationAccess.FREE_AGENT.equals(o.fromClub)?"模拟自由球员":null:source.name);
  view.put("toClubName",target==null?null:target.name);view.put("terms",terms==null?null:termsView(terms,o));
  view.put("clubPersonality",personality(o.fromClub));
  List<OfferRevision> revisions=repo.revisions(o.id);view.put("revisions",revisions);
  BigDecimal effective=null,targetValue=null;
  for(OfferRevision revision:revisions)if("CLUB".equals(revision.stage)){effective=revision.effectiveValue;targetValue=revision.targetValue;}
  view.put("sellingWillingness",SimulationAccess.FREE_AGENT.equals(o.fromClub)?null:TradeAiPolicy.sellingWillingness(terms==null?null:terms.valuationAmount,targetValue,effective,personality(o.fromClub)));
  view.put("playerInterest",TradeAiPolicy.playerInterest(terms==null?null:terms.annualSalary,terms==null?null:terms.valuationAmount,
    terms==null?null:terms.squadRole,terms==null?null:terms.contractYears));
  List<TransferEvent> marketEvents=new ArrayList<TransferEvent>();
  for(TransferEvent event:repo.offerEvents(o.id))if("SIMULATED_MARKET_EVENT".equals(event.operation))marketEvents.add(event);
  view.put("marketEvents",marketEvents);
  if(dialogueOffer(terms)){
   @SuppressWarnings("unchecked") Map<String,Object> visible=(Map<String,Object>)view.get("terms");visible.remove("aiTargetAmount");
   List<Object> publicRevisions=new ArrayList<Object>();for(OfferRevision revision:revisions)publicRevisions.add(Json.map("id",revision.id,"stage",revision.stage,"roundNumber",revision.roundNumber,"responseType",revision.responseType,"payload",parseJson(revision.payloadJson),"createdAt",revision.createdAt));view.put("revisions",publicRevisions);view.remove("sellingWillingness");view.remove("playerInterest");
  }
  return view;
 }
 private Map<String,Object> termsView(OfferTerms t,TransferOffer o){return Json.map("upfrontAmount",t.upfrontAmount.toPlainString(),
  "installments",parseJson(t.installmentsJson),"exchangePlayerIds",parseJson(t.exchangePlayerIdsJson),
  "exchangeAssets",parseJson(t.exchangeAssetsJson),"clauses",parseJson(t.clausesJson),
  "cashPayerClub",t.cashPayerClub==null?o.toClub:t.cashPayerClub,
  "useReleaseClause",t.useReleaseClause,"releaseClauseSnapshot",money(t.releaseClauseSnapshot),
  "engineConfig",t.engineConfigJson==null?TradeAiPolicy.defaults():parseJson(t.engineConfigJson),
  "borrowerSalarySharePercent",money(t.borrowerSalarySharePercent),
  "annualSalary",money(t.annualSalary),"signingFee",money(t.signingFee),"agentFee",money(t.agentFee),
  "contractYears",t.contractYears,"squadRole",t.squadRole,"valuationAmount",money(t.valuationAmount),
  "valuationSource",t.valuationSource,"valuationRuleVersion",t.valuationRuleVersion,"aiTargetAmount",money(t.aiTargetAmount),
  "aiResponse",t.aiResponse,"clubRound",t.clubRound,"contractRound",t.contractRound,"version",t.version,
  "currency","GBP","preview",preview(o,t));}
 private static String money(BigDecimal value){return value==null?null:value.toPlainString();}
 private Object parseJson(String value){try{return value==null?Collections.emptyList():Json.MAPPER.readTree(value);}catch(Exception e){throw new IllegalStateException("stored trade JSON invalid",e);}}

 public ApiResponse handleNegotiated(ApiRequest r,Actor actor,NegotiatedResponse response){Requests.authenticated(actor);if(!r.path.startsWith("/offers/"))throw invalid("谈判内部接口只允许报价操作");boolean settling=r.path.endsWith("/settle")||r.path.endsWith("/complete");if(settling!= "SETTLE".equals(response.decision))throw new DomainException("FORBIDDEN","内部谈判决策不能替代最终成交确认");return offerCommand(r,actor,Json.body(r),response);}
 private static boolean dialogueOffer(OfferTerms t){return t!=null&&t.engineConfigJson!=null&&t.engineConfigJson.contains("BUY_NEGOTIATION_V1");}
 private ApiResponse offerCommand(ApiRequest r,Actor actor,JsonNode body,NegotiatedResponse response){
  String[] parts=r.path.split("/");if(parts.length<3||parts.length>4)throw invalid("报价路由无效");
  TransferOffer probe=repo.offer(parts[2]);if(probe==null)throw new DomainException("NOT_FOUND","报价不存在");
  Scenario s=access.scenario(probe.scenarioId,actor,!"GET".equals(r.method));
  TransferOffer o="GET".equals(r.method)?repo.offer(probe.id):repo.lockedOffer(probe.id);
  String action=parts.length>3?parts[3]:r.method;
  boolean from=access.manages(o.fromClub,actor),to=access.manages(o.toClub,actor);
  if("GET".equals(r.method)){if(!from&&!to)throw new DomainException("FORBIDDEN","无权查看报价");return Json.ok(r,offerView(o,from,to));}
  String acting=Requests.text(body,"actingClub");access.manager(s,acting,actor);
  if(dialogueOffer(repo.terms(o.id))&&response==null)throw new DomainException("FORBIDDEN","这笔报价由买入谈判管理，请在原谈判中操作和最终确认");
  boolean isFrom=acting.equals(o.fromClub),isTo=acting.equals(o.toClub);
  boolean sourceAction="accept".equals(action)||"reject".equals(action);
  if(sourceAction&&!isFrom||!sourceAction&&!isFrom&&!isTo)
   throw new DomainException("FORBIDDEN","代表球队不允许执行此报价操作");
  if("PUT".equals(action)){
   Requests.method(r,"PUT");CommandReceipt cached=body.hasNonNull("idempotencyKey")?existing(r,s,actor,body,"offer:revise"):null;if(cached!=null)return new ApiResponse(cached.responseStatus,cached.responseJson);
   TransferRules.version(o.version,Requests.version(body));TransferRules.state(o.status,"DRAFT","COUNTERED","ACCEPTED","READY_TO_SETTLE");String old=o.status;boolean reopen=Arrays.asList("ACCEPTED","READY_TO_SETTLE").contains(old);OfferTerms extra=requiredTerms(o);
   if(reopen&&(extra.clubRound>=(dialogueOffer(extra)?6:TradeAiPolicy.MAX_CLUB_ROUNDS)||extra.contractRound>=(dialogueOffer(extra)?4:TradeAiPolicy.MAX_CONTRACT_ROUNDS)))throw new DomainException("NEGOTIATION_LIMIT","修改方案后仍需重新取得双方同意，剩余谈判轮次不足；不能重建报价绕过上限");
   if(reopen)ownership(s,o,repo.registration(o.playerId));terms(o,body);updateStructure(extra,o,body);
   if(reopen){o.status="DRAFT";extra.annualSalary=null;extra.contractYears=null;extra.squadRole=null;extra.signingFee=TradeMath.ZERO;extra.agentFee=TradeMath.ZERO;extra.aiResponse="REOPENED";event(s,o,actor,acting,old,o.status,"revise","用户修改已同意条款，原同意失效，需重新谈判",null,r.requestId);}
   repo.flush();ApiResponse result=Json.ok(r,offerView(o,from,to));if(body.hasNonNull("idempotencyKey"))saveReceipt(r,s,actor,body,"offer:revise",result);return result;
  }
  if("DELETE".equals(action)){
   Requests.method(r,"DELETE");TransferRules.version(o.version,Requests.version(body));TransferRules.state(o.status,"DRAFT");
   repo.delete(o);return Json.ok(r,Json.map("deleted",true));
  }
  Requests.method(r,"POST");String command="offer:"+action;
  CommandReceipt cached=existing(r,s,actor,body,command);if(cached!=null)return new ApiResponse(cached.responseStatus,cached.responseJson);
  TransferRules.version(o.version,Requests.version(body));Registration reg=repo.registration(o.playerId);
  String old=o.status;OfferTerms extra=requiredTerms(o);
  if("negotiate".equals(action)&&(body.has("fee")||body.has("upfrontAmount")||body.has("installments")||body.has("exchangeAssets")||body.has("clauses")||body.has("cashPayerClub")||body.has("useReleaseClause"))){
   if(body.has("fee"))o.fee=TradeMath.optional(body,"fee",null);
   if(o.fee==null)throw invalid("谈判须填写固定交易费");
   updateStructure(extra,o,body);
  }
  if(Arrays.asList("submit","accept","complete","negotiate","contract","settle").contains(action)){
   ownership(s,o,reg);
   TransferRules.terms(o.type,o.fee,o.expiresAt,o.loanEndAt,cloud.football.service.support.SystemTime.now(s));
   if("PERMANENT".equals(o.type)&&o.fee.signum()==0&&!nonempty(extra.exchangeAssetsJson)&&!isFreeAgent(o))
    throw invalid("合同状态未知时不能以零转会费视为自由球员");
  }
  String reason=body.path("reason").asText(null);
  if("submit".equals(action)){TransferRules.state(o.status,"DRAFT","COUNTERED");o.status="SUBMITTED";}
  else if("negotiate".equals(action)){negotiate(s,o,extra,reg,actor,acting,response);reason="第"+extra.clubRound+"轮，回应"+extra.aiResponse;}
  else if("accept".equals(action)){TransferRules.state(o.status,"SUBMITTED");reg.reservedOfferId=o.id;o.status="ACCEPTED";}
  else if("reject".equals(action)){TransferRules.state(o.status,"SUBMITTED");o.status="REJECTED";reason=Requests.text(body,"reason");}
  else if("withdraw".equals(action)){TransferRules.state(o.status,"SUBMITTED","COUNTERED");o.status="WITHDRAWN";}
  else if("cancel".equals(action)){TransferRules.state(o.status,"DRAFT","SUBMITTED","COUNTERED","ACCEPTED","READY_TO_SETTLE");o.status="CANCELLED";reason=Requests.text(body,"reason");release(reg,o);}
  else if("contract".equals(action)){contract(s,o,extra,reg,body,actor,response);reason="个人合同第"+extra.contractRound+"轮，模拟回应"+extra.aiResponse;}
  else if("complete".equals(action)||"settle".equals(action)){
   TransferRules.state(o.status,"READY_TO_SETTLE");settle(s,o,extra,reg,actor,r,acting);
  }else throw invalid("未知报价操作");
  event(s,o,actor,acting,old,o.status,action,reason,null,r.requestId);
  repo.flush();ApiResponse result=Json.ok(r,Json.map("offer",offerView(o,from,to),"registration",reg,"context","SIMULATION"));
  saveReceipt(r,s,actor,body,command,result);return result;
 }

 private void terms(TransferOffer o,JsonNode body){
  o.type=Requests.text(body,"type");
  if(!Arrays.asList("PERMANENT","LOAN").contains(o.type))throw invalid("交易类型无效");
  o.fee=TradeMath.optional(body,"fee",null);
  if(body.has("currency")&&!"GBP".equals(body.path("currency").asText()))throw invalid("仅支持GBP模拟费用");
  o.expiresAt=TransferRules.instant(Requests.text(body,"expiresAt"));
  o.loanEndAt=body.hasNonNull("loanEndAt")?TransferRules.instant(Requests.text(body,"loanEndAt")):null;
 }

 private OfferTerms requiredTerms(TransferOffer o){
  OfferTerms terms=repo.terms(o.id);
  if(terms==null){
   // Compatibility for offers created before the extended trade schema existed.
   terms=new OfferTerms();terms.offerId=o.id;terms.scenarioId=o.scenarioId;
   terms.upfrontAmount=o.fee==null?TradeMath.ZERO:o.fee;
   terms.installmentsJson="[]";terms.exchangePlayerIdsJson="[]";terms.exchangeAssetsJson="[]";terms.clausesJson="[]";
   terms.cashPayerClub=o.toClub;terms.engineConfigJson=Json.stringify(TradeAiPolicy.defaults());repo.save(terms);
  }
  return terms;
 }

 private void updateStructure(OfferTerms extra,TransferOffer o,JsonNode body){
  if(extra.engineConfigJson==null)extra.engineConfigJson=Json.stringify(TradeAiPolicy.defaults());
  if(body.has("useReleaseClause")){
   if(!body.get("useReleaseClause").isBoolean())throw invalid("useReleaseClause须为布尔值");
   extra.useReleaseClause=body.get("useReleaseClause").asBoolean();extra.releaseClauseSnapshot=null;
  }
  if(body.hasNonNull("cashPayerClub"))extra.cashPayerClub=Requests.text(body,"cashPayerClub");
  else if(extra.cashPayerClub==null)extra.cashPayerClub=o.toClub;
  if(!o.toClub.equals(extra.cashPayerClub)&&!o.fromClub.equals(extra.cashPayerClub))throw invalid("现金付款方必须是交易双方之一");
  if(body.hasNonNull("borrowerSalarySharePercent")){
   if(!"LOAN".equals(o.type))throw invalid("工资分担比例仅适用于租借");
   BigDecimal share=TradeMath.optional(body,"borrowerSalarySharePercent",null);
   if(share==null||share.compareTo(new BigDecimal("100.00"))>0)throw invalid("租入方工资分担比例须为0至100");
   extra.borrowerSalarySharePercent=share;
  }else if(extra.borrowerSalarySharePercent==null&&"LOAN".equals(o.type))extra.borrowerSalarySharePercent=TradeMath.ZERO;
  if(!"LOAN".equals(o.type))extra.borrowerSalarySharePercent=null;
  if(o.fee==null){
   if(body.hasNonNull("upfrontAmount")||body.hasNonNull("installments"))throw invalid("设置分期前须填写固定交易费");
   extra.upfrontAmount=TradeMath.ZERO;extra.installmentsJson="[]";
  }else if(body.has("fee")||body.has("upfrontAmount")||body.has("installments")||extra.installmentsJson==null){
   TradeMath.Plan plan=TradeMath.plan(o.fee,body);
   extra.upfrontAmount=plan.upfront;
   List<Object> installments=new ArrayList<Object>();int sequence=1;
   for(BigDecimal amount:plan.installments)installments.add(Json.map("sequenceNumber",sequence++,"amount",amount.toPlainString()));
   extra.installmentsJson=Json.stringify(installments);
  }
  JsonNode exchange=body.get("exchangePlayerIds");
  if(exchange!=null&&!exchange.isNull()){
   if(!exchange.isArray()||exchange.size()>2)throw invalid("最多添加两名交换球员");
   Set<String> seen=new HashSet<String>();List<String> ids=new ArrayList<String>();
   for(JsonNode node:exchange){
    if(!node.isTextual()||node.asText().trim().isEmpty()||!seen.add(node.asText()))throw invalid("交换球员ID无效或重复");
    if(o.playerId.equals(node.asText()))throw invalid("目标球员不能同时作为交换筹码");
    ids.add(node.asText());
   }
   extra.exchangePlayerIdsJson=Json.stringify(ids);
  }else if(extra.exchangePlayerIdsJson==null)extra.exchangePlayerIdsJson="[]";
  JsonNode assets=body.get("exchangeAssets");
  if(assets!=null&&!assets.isNull()){
   if(!assets.isArray()||assets.size()>2)throw invalid("最多添加两名交换球员");
   Set<String> seen=new HashSet<String>();List<String> ids=new ArrayList<String>();
   for(JsonNode item:assets){
    if(!item.isObject())throw invalid("交换球员合同格式无效");
    String playerId=Requests.text(item,"playerId");
    if(o.playerId.equals(playerId)||!seen.add(playerId))throw invalid("交换球员不能重复或与目标球员相同");
    if(TradeMath.optional(item,"annualSalary",null)==null)throw invalid("交换球员年薪必填");
    if(!item.has("contractYears")||!item.get("contractYears").isIntegralNumber()||!item.get("contractYears").canConvertToInt()
     ||item.get("contractYears").asInt()<1||item.get("contractYears").asInt()>5)throw invalid("交换球员合同年限须为1至5年");
    String role=Requests.text(item,"squadRole");
    if(!Arrays.asList("CORE","STARTER","ROTATION","BENCH").contains(role))throw invalid("交换球员球队定位无效");
    ids.add(playerId);
   }
   extra.exchangeAssetsJson=assets.toString();extra.exchangePlayerIdsJson=Json.stringify(ids);
  }else if(extra.exchangeAssetsJson==null)extra.exchangeAssetsJson="[]";
  JsonNode clauses=body.get("clauses");
  if(clauses!=null&&!clauses.isNull()){
   if(!clauses.isArray()||clauses.size()>3)throw invalid("最多三个附加条款");
   extra.clausesJson=clauses.toString();
  }else if(extra.clausesJson==null)extra.clausesJson="[]";
  TradeExtrasRules.clauses(extra.clausesJson,o.type);
  extra.valuationAmount=null;extra.aiTargetAmount=null;extra.valuationSource=null;extra.aiResponse=null;
 }

 private Map<String,Object> valuationView(Scenario s,SimulationPlayer p){
  BigDecimal overall=null,potential=null;
  if(s.gameSnapshotId!=null){
   if("GAME".equals(p.originType)){
    overall=game.approvedAttribute(s.gameSnapshotId,p.subjectRef,"overallrating");
    potential=game.approvedAttribute(s.gameSnapshotId,p.subjectRef,"potential");
   }else if("REAL".equals(p.originType)){
    overall=game.approvedAttributeForReal(s.gameSnapshotId,p.subjectRef,s.identityMappingVersion,"overallrating");
    potential=game.approvedAttributeForReal(s.gameSnapshotId,p.subjectRef,s.identityMappingVersion,"potential");
   }
  }
  SimulationPlayerProfile profile=repo.profile(p.id);
  BigDecimal estimate=profile!=null&&profile.simulatedValue!=null?profile.simulatedValue:TradeMath.valuation(overall,potential);
  return Json.map("playerId",p.id,"overall",overall,"potential",potential,"amount",estimate.toPlainString(),
   "currency","GBP","source",profile!=null&&profile.simulatedValue!=null?"SIMULATED_USER":overall==null?"SIMULATED_DEFAULT":"SIMULATED_FROM_GAME_RATING",
   "ruleVersion","SIM_VALUATION_V1","explanation","娱乐性规则估值，不代表真实市场身价");
 }

 private BigDecimal targetPrice(Scenario s,TransferOffer o,OfferTerms extra){
  if(extra.valuationAmount==null){
   Map<String,Object> view=valuationView(s,access.player(s,o.playerId));
   extra.valuationAmount=new BigDecimal((String)view.get("amount"));
   extra.valuationSource=(String)view.get("source");extra.valuationRuleVersion="SIM_VALUATION_V1";
  }
  String profile=personality(o.fromClub);
  BigDecimal factor="HARDLINE".equals(profile)?new BigDecimal("1.25"):
   "FINANCE_DRIVEN".equals(profile)?new BigDecimal("1.02"):
   "TALENT_DEVELOPER".equals(profile)?new BigDecimal("1.15"):
   "RELATIONSHIP_DRIVEN".equals(profile)?new BigDecimal("1.08"):new BigDecimal("1.10");
  BigDecimal reference="LOAN".equals(o.type)?extra.valuationAmount.multiply(new BigDecimal("0.08")):extra.valuationAmount;
  BigDecimal pressure=BigDecimal.ONE;
  for(TransferEvent event:repo.offerEvents(o.id))if("SIMULATED_MARKET_EVENT".equals(event.operation)){
   try{JsonNode data=Json.MAPPER.readTree(event.eventPayload);
    BigDecimal market=data.path("priceMultiplier").decimalValue();int willingness=data.path("willingnessDelta").asInt();
    pressure=market.multiply(BigDecimal.ONE.subtract(BigDecimal.valueOf(willingness).divide(new BigDecimal("200"),6,RoundingMode.HALF_UP))).max(new BigDecimal("0.85")).min(new BigDecimal("1.15"));
   }catch(Exception failure){throw new DomainException("DATASET_INVALID","模拟市场事件参数无效");}
  }
  extra.aiTargetAmount=reference.multiply(factor).multiply(pressure).setScale(2,RoundingMode.HALF_UP);
  return extra.aiTargetAmount;
 }

 private void negotiate(Scenario s,TransferOffer o,OfferTerms extra,Registration reg,Actor actor,String acting,NegotiatedResponse response){
  if(response!=null&&dialogueOffer(extra)){
   TransferRules.state(o.status,"DRAFT","SUBMITTED","COUNTERED");if(extra.clubRound>=6)throw new DomainException("NEGOTIATION_LIMIT","本次俱乐部谈判最多六轮");
   TradeMath.Plan plan=storedPlan(o,extra);extra.clubRound++;extra.aiResponse=response.decision;extra.aiTargetAmount=null;
   if("ACCEPTED".equals(response.decision)){reg.reservedOfferId=o.id;o.status="ACCEPTED";}else if("COUNTERED".equals(response.decision))o.status="COUNTERED";else if("REJECTED".equals(response.decision))o.status="REJECTED";else throw invalid("无效对手决定");
   revision(s,o,actor,"CLUB",extra.clubRound,response.decision,Json.map("fee",money(o.fee),"upfrontAmount",money(plan.upfront),"installments",plan.installments,"source","NEGOTIATION_AGENT"),o.fee,null);return;
  }
  TransferRules.state(o.status,"DRAFT","SUBMITTED","COUNTERED");
  if(extra.clubRound>=TradeAiPolicy.MAX_CLUB_ROUNDS)throw new DomainException("NEGOTIATION_LIMIT","俱乐部谈判最多三轮");
  if("PERMANENT".equals(o.type)&&o.fee.signum()==0&&!nonempty(extra.exchangeAssetsJson)&&!isFreeAgent(o))
   throw invalid("合同状态未知时不能以零转会费视为自由球员");
  TradeMath.Plan plan=storedPlan(o,extra);
  BigDecimal target=targetPrice(s,o,extra);
  BigDecimal cash=plan.upfront.add(plan.future.multiply(BigDecimal.ONE.subtract(TradeAiPolicy.DISCOUNT_RATE))).setScale(2,RoundingMode.HALF_UP);
  BigDecimal assetValue=extras.exchangeValue(s,o,extra);
  BigDecimal effective=assetValue.add(o.fromClub.equals(extra.cashPayerClub)?cash.negate():cash);
  extra.clubRound++;
  if(isFreeAgent(o)){
   if(!"PERMANENT".equals(o.type)||o.fee.signum()!=0||nonempty(extra.exchangeAssetsJson)||nonempty(extra.clausesJson))
    throw invalid("自由球员签约不含俱乐部转会费、交换或俱乐部附加条款");
   extra.aiTargetAmount=TradeMath.ZERO;extra.aiResponse="ACCEPTED";reg.reservedOfferId=o.id;o.status="ACCEPTED";
   revision(s,o,actor,"CLUB",extra.clubRound,"ACCEPTED",Json.map("reason","EXPLICIT_SIMULATED_FREE_AGENT","source","SIMULATED"),TradeMath.ZERO,TradeMath.ZERO);return;
  }
  if(extra.useReleaseClause){
   SimulationPlayerProfile profile=repo.profile(o.playerId);
   if(!"PERMANENT".equals(o.type)||profile==null||profile.releaseClauseAmount==null||profile.releaseClauseAmount.signum()<=0
       ||o.fee.compareTo(profile.releaseClauseAmount)<0||nonempty(extra.exchangeAssetsJson)||!o.toClub.equals(extra.cashPayerClub))
    throw invalid("未达到明确设置的模拟解约金，或报价组合不适用");
   extra.releaseClauseSnapshot=profile.releaseClauseAmount;extra.aiResponse="ACCEPTED";reg.reservedOfferId=o.id;o.status="ACCEPTED";
   revision(s,o,actor,"CLUB",extra.clubRound,"ACCEPTED",Json.map("reason","SIMULATED_RELEASE_CLAUSE","releaseClause",money(profile.releaseClauseAmount)),effective,target);return;
  }
  BigDecimal buyback=extras.requestedBuybackAmount(s,o);
  if(buyback!=null){
   if(o.fee.compareTo(buyback)!=0||nonempty(extra.exchangeAssetsJson)||!o.toClub.equals(extra.cashPayerClub))
    throw invalid("回购报价须等于约定金额，由回购方付款，且不能组合交换球员");
   extra.aiTargetAmount=buyback;extra.aiResponse="ACCEPTED";reg.reservedOfferId=o.id;o.status="ACCEPTED";
   revision(s,o,actor,"CLUB",extra.clubRound,"ACCEPTED",Json.map("reason","SIMULATED_BUYBACK_RIGHT","buybackAmount",money(buyback)),effective,buyback);return;
  }
  String decision;
  if(acting.equals(o.fromClub)){
   // The user asks an AI buyer to pay; lower asking prices are easier to accept.
   BigDecimal buyerCapacity=target.multiply(new BigDecimal("1.05"));
   decision=effective.signum()<=0?"ACCEPTED":TradeMath.clubDecision(buyerCapacity,effective,extra.clubRound);
  }else decision=TradeMath.clubDecision(effective,target,extra.clubRound);
  extra.aiResponse=decision;
  if("ACCEPTED".equals(decision)){reg.reservedOfferId=o.id;o.status="ACCEPTED";}
  else if("COUNTERED".equals(decision))o.status="COUNTERED";
  else o.status="REJECTED";
  revision(s,o,actor,"CLUB",extra.clubRound,decision,
   Json.map("fee",o.fee.toPlainString(),"upfrontAmount",plan.upfront.toPlainString(),"futureInstallments",plan.future.toPlainString(),
    "currency","GBP","clubPersonality",personality(o.fromClub),"cashPayerClub",extra.cashPayerClub,
    "exchangeAssets",parseJson(extra.exchangeAssetsJson),"exchangeValuation",assetValue.toPlainString(),
    "clauses",parseJson(extra.clausesJson)),effective,target);
 }

 private void contract(Scenario s,TransferOffer o,OfferTerms extra,Registration reg,JsonNode body,Actor actor,NegotiatedResponse negotiated){
  TransferRules.state(o.status,"ACCEPTED","READY_TO_SETTLE");
  if(!o.id.equals(reg.reservedOfferId))throw new DomainException("TRANSFER_STATE_CONFLICT","球员交易占用已失效");
  if(extra.contractRound>=(negotiated!=null&&dialogueOffer(extra)?4:TradeAiPolicy.MAX_CONTRACT_ROUNDS))throw new DomainException("NEGOTIATION_LIMIT","球员合同谈判最多两轮");
  extra.annualSalary=TradeMath.optional(body,"annualSalary",null);
  if(extra.annualSalary==null)throw invalid("annualSalary必填");
  if(!body.has("contractYears")||!body.get("contractYears").isIntegralNumber()||!body.get("contractYears").canConvertToInt())throw invalid("contractYears须为1至5的整数");
  extra.contractYears=body.get("contractYears").asInt();
  if(extra.contractYears<1||extra.contractYears>5)throw invalid("合同年限须为1至5年");
  extra.squadRole=Requests.text(body,"squadRole");
  if(!Arrays.asList("CORE","STARTER","ROTATION","BENCH").contains(extra.squadRole))throw invalid("球队定位无效");
  extra.signingFee=TradeMath.optional(body,"signingFee",TradeMath.ZERO);
  extra.agentFee=TradeMath.optional(body,"agentFee",TradeMath.ZERO);
  if(extra.valuationAmount==null)targetPrice(s,o,extra);
  extra.contractRound++;
  String response=negotiated!=null&&dialogueOffer(extra)?negotiated.decision:TradeMath.playerDecision(extra.annualSalary,extra.valuationAmount,extra.squadRole,extra.contractRound);
  extra.aiResponse=response;
  if("ACCEPTED".equals(response))o.status="READY_TO_SETTLE";
  else if("COUNTERED".equals(response))o.status="ACCEPTED";
  else if("REJECTED".equals(response)){o.status="PLAYER_REJECTED";release(reg,o);}
  revision(s,o,actor,"PLAYER_CONTRACT",extra.contractRound,response,
   Json.map("annualSalary",extra.annualSalary.toPlainString(),"contractYears",extra.contractYears,
    "squadRole",extra.squadRole,"signingFee",extra.signingFee.toPlainString(),"agentFee",extra.agentFee.toPlainString(),
    "currency","GBP","interestSource","SIMULATED_RULE"),extra.annualSalary,
   negotiated!=null?null:TradeMath.contractTarget(extra.valuationAmount,extra.squadRole));
 }

 private String personality(String clubId){
  if(SimulationAccess.FREE_AGENT.equals(clubId))return "NO_CLUB";
  SimulationClub club=repo.club(clubId);
  if(club!=null&&club.personality!=null&&!club.personality.isEmpty())return club.personality;
  return new String[]{"PRAGMATIC","HARDLINE","FINANCE_DRIVEN","TALENT_DEVELOPER","RELATIONSHIP_DRIVEN"}[Math.floorMod(clubId.hashCode(),5)];
 }

 private void revision(Scenario s,TransferOffer o,Actor actor,String stage,int round,String response,Object payload,
  BigDecimal effective,BigDecimal target){
  OfferRevision record=new OfferRevision();record.id=id("revision-");record.scenarioId=s.id;record.offerId=o.id;
  record.stage=stage;record.createdBy="USER";record.responseType=response;record.roundNumber=round;
  com.fasterxml.jackson.databind.node.ObjectNode snapshot=Json.MAPPER.valueToTree(payload);
  OfferTerms terms=repo.terms(o.id);
  try{snapshot.set("engineConfig",terms==null||terms.engineConfigJson==null?Json.MAPPER.valueToTree(TradeAiPolicy.defaults()):Json.MAPPER.readTree(terms.engineConfigJson));}
  catch(Exception failure){throw new DomainException("DATASET_INVALID","报价规则配置快照无效");}
  record.payloadJson=Json.stringify(snapshot);record.effectiveValue=effective;record.targetValue=target;
  record.ruleVersion="TRADE_RULES_V1";record.randomSeed=(long)(o.id+"|"+stage+"|"+round).hashCode();
  record.createdAt=System.currentTimeMillis();repo.save(record);
 }

 private TradeMath.Plan storedPlan(TransferOffer o,OfferTerms extra){
  try{
   JsonNode rows=Json.MAPPER.readTree(extra.installmentsJson==null?"[]":extra.installmentsJson);
   com.fasterxml.jackson.databind.node.ObjectNode body=Json.MAPPER.createObjectNode();
   body.put("upfrontAmount",extra.upfrontAmount.toPlainString());body.set("installments",rows);
   return TradeMath.plan(o.fee,body);
  }catch(DomainException exception){throw exception;}
   catch(Exception exception){throw new DomainException("DATASET_INVALID","已保存分期数据无效");}
 }

 private Map<String,Object> preview(TransferOffer o,OfferTerms extra){
  if(o.fee==null)return Json.map("currency","GBP","status","DRAFT");
  TradeMath.Plan plan=storedPlan(o,extra);
  BigDecimal signing=extra.signingFee==null?TradeMath.ZERO:extra.signingFee;
  BigDecimal agent=extra.agentFee==null?TradeMath.ZERO:extra.agentFee;
  BigDecimal fixed=extras.fixedCommitments(extra,o.type);
  String payerClub=extra.cashPayerClub==null?o.toClub:extra.cashPayerClub;
  FinanceAccount payer=repo.finance(payerClub,false);
  BigDecimal available=payer==null?null:TradeMath.available(payer.cashBalance,payer.reservedObligations);
  BigDecimal immediate=plan.upfront.add(payerClub.equals(o.toClub)?signing.add(agent):TradeMath.ZERO);
  return Json.map("totalFixedFee",o.fee.toPlainString(),"upfrontAmount",plan.upfront.toPlainString(),
   "futureInstallments",plan.future.toPlainString(),"signingFee",signing.toPlainString(),"agentFee",agent.toPlainString(),
   "immediateCost",immediate.toPlainString(),"newReservedObligations",plan.future.add(fixed).toPlainString(),
   "annualSalaryCommitment",money(salaryCommitment(o,extra)),"cashPayerClub",payerClub,
   "borrowerSalarySharePercent",money(extra.borrowerSalarySharePercent),
   "currentPayerAvailableBudget",money(available),
   "projectedPayerAvailableBudget",money(available==null?null:available.subtract(immediate).subtract(plan.future).subtract(payerClub.equals(o.toClub)?fixed:TradeMath.ZERO)),
   "currency","GBP","source","SIMULATED");
 }

 private void settle(Scenario s,TransferOffer o,OfferTerms extra,Registration reg,Actor actor,ApiRequest request,String acting){
  roster.requireSelected(s,actor,acting);
  if(!o.id.equals(reg.reservedOfferId))throw new DomainException("TRANSFER_STATE_CONFLICT","球员交易占用已失效");
  if(extra.annualSalary==null||extra.contractYears==null||extra.squadRole==null)throw invalid("球员合同未达成");
  TradeMath.Plan plan=storedPlan(o,extra);
  extras.validateBeforeSettlement(s,o,extra,actor,request);
  BigDecimal signing=extra.signingFee==null?TradeMath.ZERO:extra.signingFee;
  BigDecimal agent=extra.agentFee==null?TradeMath.ZERO:extra.agentFee;
  String payerClub=extra.cashPayerClub==null?o.toClub:extra.cashPayerClub;
  String receiverClub=payerClub.equals(o.toClub)?o.fromClub:o.toClub;
  FinanceAccount payer=requiredAccount(s,payerClub,actor),receiver=requiredAccount(s,receiverClub,actor);
  FinanceAccount signingPayer=payerClub.equals(o.toClub)?payer:receiver;
  BigDecimal fixed=extras.fixedCommitments(extra,o.type);
  if(signingPayer==payer)TradeMath.affordable(payer.cashBalance,payer.reservedObligations,plan.upfront.add(signing).add(agent),plan.future.add(fixed));
  else{
   TradeMath.affordable(payer.cashBalance,payer.reservedObligations,plan.upfront,plan.future);
   TradeMath.affordable(signingPayer.cashBalance,signingPayer.reservedObligations,signing.add(agent),fixed);
  }
  long now=System.currentTimeMillis();Transfer transfer=new Transfer();transfer.id=id("transfer-");transfer.offerId=o.id;transfer.scenarioId=s.id;
  transfer.playerId=o.playerId;transfer.fromClub=o.fromClub;transfer.toClub=o.toClub;
  transfer.fromLeague=access.club(s,o.fromClub).leagueId;transfer.toLeague=access.club(s,o.toClub).leagueId;
  transfer.type=o.type;transfer.fee=o.fee;transfer.completedAt=cloud.football.service.support.SystemTime.now(s);transfer.recordedAt=now;repo.save(transfer);
  debit(s,payer,plan.upfront,"TRANSFER_FEE",o,transfer,actor,now);
  debit(s,signingPayer,signing,"SIGNING_FEE",o,transfer,actor,now);
  debit(s,signingPayer,agent,"AGENT_FEE",o,transfer,actor,now);
  credit(s,receiver,plan.upfront,"SALE_INCOME",o,transfer,actor,now);
  payer.reservedObligations=payer.reservedObligations.add(plan.future);
  int sequence=1;for(BigDecimal amount:plan.installments){
   TradeObligation obligation=new TradeObligation();obligation.id=id("obligation-");obligation.scenarioId=s.id;
   obligation.clubId=payerClub;obligation.offerId=o.id;obligation.transferId=transfer.id;
   obligation.type="INSTALLMENT";obligation.status="PENDING";obligation.amount=amount;
   obligation.sequenceNumber=sequence++;obligation.createdAt=now;repo.save(obligation);
  }
  if(payer.firstSettlementAt==null)payer.firstSettlementAt=now;
  if(receiver.firstSettlementAt==null)receiver.firstSettlementAt=now;
  PlayerContract contract=repo.contract(o.playerId);
  String parentContractJson="LOAN".equals(o.type)&&contract!=null?Json.stringify(contract):null;
  boolean newContract=contract==null;
  if(newContract){contract=new PlayerContract();contract.playerId=o.playerId;contract.scenarioId=s.id;}
  contract.clubId=o.toClub;contract.annualSalary=extra.annualSalary;contract.salaryCommitment=salaryCommitment(o,extra);contract.signingFee=signing;contract.agentFee=agent;
  contract.years=extra.contractYears;contract.squadRole=extra.squadRole;contract.status="ACTIVE";contract.source="SIMULATED";contract.signedAt=now;
  if(newContract)repo.save(contract);
  if("PERMANENT".equals(o.type)){
   SimulationPlayerProfile profile=repo.profile(o.playerId);
   if(profile==null){profile=new SimulationPlayerProfile();profile.playerId=o.playerId;profile.scenarioId=s.id;repo.save(profile);}
   profile.contractStatus="CONTRACTED";profile.annualSalary=extra.annualSalary;profile.releaseClauseAmount=null;
   profile.source="SIMULATED";profile.reason="模拟交易签约合同";profile.updatedAt=now;
  }
  training.interruptForDeparture(s.id,o.playerId,reg.playingClub,o.toClub,cloud.football.service.support.SystemTime.now());
  repo.closeHistory(s.id,o.playerId,cloud.football.service.support.SystemTime.now(s));
  if("PERMANENT".equals(o.type)){reg.owningClub=o.toClub;reg.playingClub=o.toClub;}
  else{
   LoanAgreement loan=new LoanAgreement();loan.id=id("loan-");loan.scenarioId=s.id;loan.playerId=o.playerId;
   loan.transferId=transfer.id;loan.ownerClub=o.fromClub;loan.borrowerClub=o.toClub;
   loan.startsAt=cloud.football.service.support.SystemTime.now(s);loan.endsAt=o.loanEndAt;loan.status="ACTIVE";loan.parentContractJson=parentContractJson;repo.save(loan);
   reg.playingClub=o.toClub;reg.activeLoanId=loan.id;
  }
  history(s,reg,o.type,transfer.id);
  extras.applyAfterBaseSettlement(s,o,extra,transfer,actor,request);
  release(reg,o);o.status="COMPLETED";
  roster.synchronizeOnSettlement(s,o,actor);
  for(TransferOffer other:repo.offers(s.id))if(!other.id.equals(o.id)&&other.playerId.equals(o.playerId)
   &&Arrays.asList("DRAFT","SUBMITTED","COUNTERED","ACCEPTED","READY_TO_SETTLE").contains(other.status)){
   String before=other.status;other.status="INVALIDATED";
   event(s,other,actor,acting,before,"INVALIDATED","OWNERSHIP_CHANGED","其他报价已成交",transfer.id,request.requestId);
  }
 }

 private boolean nonempty(String json){
  if(json==null)return false;
  try{JsonNode node=Json.MAPPER.readTree(json);return node!=null&&node.isArray()&&node.size()>0;}
  catch(Exception exception){throw new DomainException("DATASET_INVALID","已保存交易条款无效");}
 }

 private FinanceAccount requiredAccount(Scenario s,String club,Actor actor){
  if(SimulationAccess.FREE_AGENT.equals(club)){FinanceAccount free=new FinanceAccount();free.clubId=club;free.scenarioId=s.id;return free;}
  FinanceAccount account=repo.finance(club,true);
  if(account!=null){if(!s.id.equals(account.scenarioId))throw new DomainException("DATASET_INVALID","财务账户场景不一致");return account;}
  if(access.manages(club,actor))throw new DomainException("BUDGET_UNINITIALIZED","请先确认当前球队的初始模拟预算");
  // Only a simulated AI counterparty receives a deterministic default account.
  account=new FinanceAccount();account.clubId=club;account.scenarioId=s.id;account.initialBalance=TradeMath.DEFAULT_BUDGET;
  account.cashBalance=TradeMath.DEFAULT_BUDGET;account.reservedObligations=TradeMath.ZERO;
  account.budgetOrigin="DEFAULT_SIMULATED";
  account.initializedAt=System.currentTimeMillis();repo.save(account);
  financeEntry(s,account,null,null,actor,"INIT_AI_SIMULATED",TradeMath.DEFAULT_BUDGET,
   "AI对手球队模拟默认预算；仅用于本场景交易",account.initializedAt);
  return account;
 }

 private void debit(Scenario s,FinanceAccount account,BigDecimal amount,String type,TransferOffer o,Transfer t,Actor actor,long now){
  if(amount.signum()==0)return;
  account.cashBalance=account.cashBalance.subtract(amount);
  if(account.cashBalance.signum()<0)throw new DomainException("INSUFFICIENT_BUDGET","交易结算后余额不能为负");
  financeEntry(s,account,o,t,actor,type,amount.negate(),"模拟交易即时支出",now);
 }
 private void credit(Scenario s,FinanceAccount account,BigDecimal amount,String type,TransferOffer o,Transfer t,Actor actor,long now){
  if(amount.signum()==0)return;
  account.cashBalance=account.cashBalance.add(amount);
  financeEntry(s,account,o,t,actor,type,amount,"模拟交易出售收入",now);
 }
 private FinanceEntry financeEntry(Scenario s,FinanceAccount account,TransferOffer o,Transfer t,Actor actor,String type,BigDecimal amount,String reason,long now){
  FinanceEntry entry=new FinanceEntry();entry.id=id("finance-");entry.scenarioId=s.id;entry.clubId=account.clubId;
  entry.offerId=o==null?null:o.id;entry.transferId=t==null?null:t.id;entry.actorId=actor==null?null:actor.id;
  entry.type=type;entry.amount=amount;entry.balanceAfter=account.cashBalance;
  entry.balanceBefore=account.cashBalance.subtract(amount);entry.reason=reason;entry.recordedAt=now;repo.save(entry);return entry;
 }

 private ApiResponse obligations(ApiRequest r,Actor actor,JsonNode body,Scenario s,String[] parts){
  if(parts.length==4){
   Requests.method(r,"GET");String acting=r.parameter("actingClub");access.manager(s,acting,actor);
   String status=r.parameter("status");
   if(status!=null){status=status.trim().toUpperCase(Locale.ROOT);if(status.isEmpty()||"ALL".equals(status))status=null;else if(!Arrays.asList("PENDING","SETTLED").contains(status))throw new DomainException("INVALID_INPUT","义务状态须为ALL、PENDING或SETTLED");}
   List<Object> rows=new ArrayList<Object>();
   for(TradeObligation obligation:repo.obligations(s.id,acting)){
    if(status!=null&&!status.equals(obligation.status))continue;
    com.fasterxml.jackson.databind.node.ObjectNode row=Json.MAPPER.valueToTree(obligation);
    Transfer transfer=findTransfer(s,obligation.transferId);
    if(r.parameter("playerId")!=null&&(transfer==null||!r.parameter("playerId").equals(transfer.playerId)))continue;
    if(transfer!=null){SimulationPlayer player=repo.player(transfer.playerId);row.put("playerId",transfer.playerId);if(player!=null)row.put("playerName",player.displayName);}
    rows.add(row);
   }
   return Json.ok(r,Json.map("items",rows,"currency","GBP","context","SIMULATION"));
  }
  if(parts.length!=6||!"settle".equals(parts[5]))throw new DomainException("NOT_FOUND","待办结算接口不存在");
  Requests.method(r,"POST");String acting=Requests.text(body,"actingClub");access.manager(s,acting,actor);
  String command="obligation:settle:"+parts[4];CommandReceipt cached=existing(r,s,actor,body,command);
  if(cached!=null)return new ApiResponse(cached.responseStatus,cached.responseJson);
  TradeObligation obligation=repo.obligation(parts[4],true);
  if(obligation==null||!s.id.equals(obligation.scenarioId)||!acting.equals(obligation.clubId))throw new DomainException("NOT_FOUND","待办义务不存在");
  TransferRules.version(obligation.version,Requests.version(body));
  if(!"PENDING".equals(obligation.status))throw new DomainException("TRANSFER_STATE_CONFLICT","该义务已处理");
  if(!"INSTALLMENT".equals(obligation.type))throw new DomainException("INVALID_INPUT","该义务须在对应条款或买断页面结算");
  FinanceAccount payer=requiredAccount(s,acting,actor);
  if(payer.cashBalance.compareTo(obligation.amount)<0||payer.reservedObligations.compareTo(obligation.amount)<0)
   throw new DomainException("INSUFFICIENT_BUDGET","现金余额或预留义务不足");
  Transfer transfer=findTransfer(s,obligation.transferId);
  if(transfer==null)throw new DomainException("DATASET_INVALID","义务对应交易不存在");
  String payee=acting.equals(transfer.toClub)?transfer.fromClub:transfer.toClub;
  FinanceAccount receiver=requiredAccount(s,payee,actor);long now=System.currentTimeMillis();
  payer.reservedObligations=payer.reservedObligations.subtract(obligation.amount);
  payer.cashBalance=payer.cashBalance.subtract(obligation.amount);
  financeEntry(s,payer,repo.offer(transfer.offerId),transfer,actor,"OBLIGATION_PAYMENT",obligation.amount.negate(),
   "手动结算"+obligation.type,now).obligationId=obligation.id;
  receiver.cashBalance=receiver.cashBalance.add(obligation.amount);financeEntry(s,receiver,repo.offer(transfer.offerId),transfer,actor,"OBLIGATION_INCOME",obligation.amount,"模拟交易出售收入",now).obligationId=obligation.id;
  obligation.status="SETTLED";obligation.settledAt=now;repo.flush();
  ApiResponse result=Json.ok(r,Json.map("obligation",obligation,"payer",financeView(payer),"receiverClub",payee));
  saveReceipt(r,s,actor,body,command,result);return result;
 }

 private Transfer findTransfer(Scenario s,String id){for(Transfer transfer:repo.transfers(s.id))if(transfer.id.equals(id))return transfer;return null;}

 private ApiResponse loans(ApiRequest r,Actor actor,JsonNode body,Scenario s,String[] parts){
  if(parts.length==4){
   Requests.method(r,"GET");String acting=r.parameter("actingClub");access.manager(s,acting,actor);
   List<LoanAgreement> rows=new ArrayList<LoanAgreement>();
   for(LoanAgreement loan:repo.loans(s.id))if(acting.equals(loan.ownerClub)||acting.equals(loan.borrowerClub))rows.add(loan);
   return Json.ok(r,rows);
  }
  if(parts.length!=6||!"return".equals(parts[5]))throw new DomainException("NOT_FOUND","租借接口不存在");
  Requests.method(r,"POST");String acting=Requests.text(body,"actingClub");access.manager(s,acting,actor);
  String command="loan:return:"+parts[4];CommandReceipt cached=existing(r,s,actor,body,command);
  if(cached!=null)return new ApiResponse(cached.responseStatus,cached.responseJson);
  LoanAgreement selected=null;for(LoanAgreement loan:repo.loans(s.id))if(loan.id.equals(parts[4]))selected=loan;
  if(selected==null||!acting.equals(selected.ownerClub)&&!acting.equals(selected.borrowerClub))throw new DomainException("NOT_FOUND","活跃租借不存在");
  if("MANDATORY".equals(selected.buyoutType))throw new DomainException("TRANSFER_STATE_CONFLICT","强制买断租借须先完成买断结算，不能直接归还");
  roster.requireSelected(s,actor,acting);
  extras.onLoanReturn(s,selected,actor,r);
  Registration reg=repo.registration(selected.playerId);
  if(reg==null||!selected.id.equals(reg.activeLoanId))throw new DomainException("TRANSFER_STATE_CONFLICT","租借注册状态已变化");
  training.interruptForDeparture(s.id,reg.playerId,reg.playingClub,reg.owningClub,cloud.football.service.support.SystemTime.now());
  repo.closeHistory(s.id,reg.playerId,cloud.football.service.support.SystemTime.now(s));
  reg.playingClub=reg.owningClub;reg.activeLoanId=null;
  selected.status="RETURNED";selected.returnedAt=cloud.football.service.support.SystemTime.now(s);
  restoreParentContract(selected);
  history(s,reg,"LOAN_RETURN",selected.transferId);
  TransferOffer reverse=new TransferOffer();reverse.playerId=selected.playerId;
  reverse.fromClub=selected.borrowerClub;reverse.toClub=selected.ownerClub;
  roster.synchronizeOnSettlement(s,reverse,actor);
  TransferEvent event=new TransferEvent();event.id=id("event-");event.scenarioId=s.id;event.playerId=selected.playerId;
  event.transferId=selected.transferId;event.actorId=actor.id;event.actingClub=acting;
  event.operation="LOAN_RETURN";event.beforeState="ACTIVE";event.afterState="RETURNED";
  event.simulationTime=cloud.football.service.support.SystemTime.now(s);event.recordedAt=System.currentTimeMillis();event.requestId=r.requestId;repo.save(event);
  repo.flush();ApiResponse result=Json.ok(r,Json.map("loan",selected,"registration",reg));
  saveReceipt(r,s,actor,body,command,result);return result;
 }

 private BigDecimal salaryCommitment(TransferOffer offer,OfferTerms terms){
  if(terms.annualSalary==null)return null;
  if(!"LOAN".equals(offer.type))return terms.annualSalary;
  BigDecimal share=terms.borrowerSalarySharePercent==null?TradeMath.ZERO:terms.borrowerSalarySharePercent;
  return terms.annualSalary.multiply(share).divide(new BigDecimal("100"),2,RoundingMode.HALF_UP);
 }
 private void restoreParentContract(LoanAgreement loan){
  PlayerContract current=repo.contract(loan.playerId);
  if(current==null)return;
  if(loan.parentContractJson==null){current.status="ENDED_LOAN";current.salaryCommitment=TradeMath.ZERO;return;}
  try{
   PlayerContract previous=Json.MAPPER.readValue(loan.parentContractJson,PlayerContract.class);
   if(!loan.playerId.equals(previous.playerId)||!loan.scenarioId.equals(previous.scenarioId)
       ||!loan.ownerClub.equals(previous.clubId)||previous.annualSalary==null)
    throw new DomainException("DATASET_INVALID","出借前合同快照不一致");
   current.clubId=previous.clubId;current.annualSalary=previous.annualSalary;
   current.salaryCommitment=previous.salaryCommitment==null?previous.annualSalary:previous.salaryCommitment;
   current.signingFee=previous.signingFee;current.agentFee=previous.agentFee;current.years=previous.years;
   current.squadRole=previous.squadRole;current.status=previous.status;current.source=previous.source;current.signedAt=previous.signedAt;
  }catch(DomainException failure){throw failure;}
   catch(Exception failure){throw new DomainException("DATASET_INVALID","出借前合同快照无效");}
 }
 private void release(Registration reg,TransferOffer offer){if(offer.id.equals(reg.reservedOfferId))reg.reservedOfferId=null;}
 private List<TransferOffer> openOffers(Scenario s){
  List<TransferOffer> out=new ArrayList<TransferOffer>();
  for(TransferOffer o:repo.offers(s.id))if(Arrays.asList("SUBMITTED","COUNTERED","ACCEPTED","READY_TO_SETTLE").contains(o.status))out.add(o);
  return out;
 }
 private ApiResponse advance(ApiRequest r,Scenario s,Actor actor,JsonNode body){
  throw invalid("当前时间自动读取电脑系统时间，不支持手动推进或修改存档日期。");
 }

 private void history(Scenario s,Registration reg,String reason,String ref){
  MembershipHistory h=new MembershipHistory();h.id=id("membership-");h.scenarioId=s.id;h.playerId=reg.playerId;
  h.owningClub=reg.owningClub;h.playingClub=reg.playingClub;h.validFrom=cloud.football.service.support.SystemTime.now(s);
  h.reason=reason;h.transferRef=ref;repo.save(h);
 }
 private void event(Scenario s,TransferOffer o,Actor actor,String club,String before,String after,String operation,String reason,String transfer,String request){
  TransferEvent e=new TransferEvent();e.id=id("event-");e.scenarioId=s.id;e.offerId=o.id;e.playerId=o.playerId;
  e.actorId=actor.id;e.actingClub=club;e.beforeState=before;e.afterState=after;e.operation=operation;
  e.reason=reason;e.transferId=transfer;e.requestId=request;e.simulationTime=cloud.football.service.support.SystemTime.now(s);e.recordedAt=System.currentTimeMillis();repo.save(e);
 }
 private String receiptId(String actor,String scenario,String command,String key){return Passwords.digest(actor+"|"+scenario+"|"+command+"|"+key);}
 private String hash(ApiRequest r){return Passwords.digest(r.method+"|"+r.path+"|"+Json.canonical(Json.body(r)));}
 private CommandReceipt existing(ApiRequest r,Scenario s,Actor actor,JsonNode body,String command){
  String key=Requests.text(body,"idempotencyKey");if(key.length()>80)throw invalid("幂等键过长");
  CommandReceipt c=repo.receipt(receiptId(actor.id,s.id,command,key));
  if(c!=null&&!c.requestHash.equals(hash(r)))throw new DomainException("IDEMPOTENCY_CONFLICT","相同幂等键对应不同请求");
  return c;
 }
 private void saveReceipt(ApiRequest r,Scenario s,Actor actor,JsonNode body,String command,ApiResponse result){
  CommandReceipt c=new CommandReceipt();c.actorId=actor.id;c.scenarioId=s.id;c.commandType=command;
  c.idempotencyKey=Requests.text(body,"idempotencyKey");c.id=receiptId(actor.id,s.id,command,c.idempotencyKey);
  c.requestHash=hash(r);c.responseJson=result.json;c.responseStatus=result.status;c.recordedAt=System.currentTimeMillis();repo.save(c);
 }
 private ApiResponse paged(ApiRequest r,List<Object> list){
  int page=Requests.page(r),size=Requests.size(r),start=Math.min((page-1)*size,list.size());
  return Json.ok(r,list.subList(start,Math.min(start+size,list.size())),
   Json.map("page",page,"pageSize",size,"total",list.size(),"context","SIMULATION"),Collections.emptyList());
 }
}
