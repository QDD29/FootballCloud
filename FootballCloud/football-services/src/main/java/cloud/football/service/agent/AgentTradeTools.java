package cloud.football.service.agent;

import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.persistence.agent.AgentRun;
import cloud.football.persistence.simulation.*;
import cloud.football.service.simulation.*;
import cloud.football.service.support.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import javax.ejb.*;
import java.util.*;

/** A trade capability pack: fixed routes, server-selected actor/save, existing business transactions. */
@Stateless public class AgentTradeTools {
 @EJB private SimulationAccess access;
 @EJB private SimulationRepository repo;
 @EJB private TransferServiceBean transfers;
 @EJB private TradeExtrasServiceBean extras;
 @EJB private TradeRosterServiceBean roster;
 @EJB private ScenarioServiceBean scenarios;
 @EJB private TradeProfileServiceBean profiles;
 @EJB private AgentScouting scouting;
 static String id(JsonNode n,String field){String s=Requests.text(n,field);if(!s.matches("[A-Za-z0-9_:.|-]{1,120}"))throw new DomainException("INVALID_INPUT",field+" 格式无效");return s;}
 static JsonNode node(Object o){return Json.MAPPER.valueToTree(o);}
 static ObjectNode object(Object o){return (ObjectNode)node(o);}
 private Scenario scope(AgentRun run,Actor actor,boolean write){Scenario s=access.scenario(run.scenarioId,actor,write);access.manager(s,run.clubId,actor);return s;}
 public void authorize(AgentRun run,Actor actor){scope(run,actor,true);}
 public Set<String> publicSearchNames(AgentRun run,Actor actor){
  scope(run,actor,false);Set<String> names=new HashSet<String>();
  for(SimulationPlayer p:repo.players(run.scenarioId))if(Arrays.asList("REAL","GAME").contains(p.originType)&&p.subjectRef!=null&&(p.subjectRef.startsWith("REAL:")||p.subjectRef.startsWith("GAME:")))names.add(p.displayName);
  for(SimulationClub c:repo.clubs(run.scenarioId))if(c.sourceTeamId!=null&&(c.sourceTeamId.startsWith("REAL:")||c.sourceTeamId.startsWith("GAME:")))names.add(c.name);return names;
 }
 private ApiRequest request(AgentRun run,String method,String path,JsonNode body){ApiRequest r=new ApiRequest();r.method=method;r.path=path;r.requestId="agent-"+UUID.randomUUID();r.body=body==null?null:body.toString();r.query.put("actingClub",run.clubId);r.query.put("pageSize","30");return r;}
 private JsonNode data(ApiResponse r){return AgentModelGateway.parse(r.json).path("data");}
 private TransferOffer offer(AgentRun run,String id){TransferOffer o=repo.offer(id);if(o==null||!run.scenarioId.equals(o.scenarioId)||!run.clubId.equals(o.fromClub)&&!run.clubId.equals(o.toClub))throw new DomainException("NOT_FOUND","当前存档中找不到该报价");return o;}
 private JsonNode offerView(AgentRun run,Actor actor,String id){offer(run,id);return data(transfers.handle(request(run,"GET","/offers/"+id,null),actor));}
 private ObjectNode rules(AgentRun run,Actor actor,String base){ObjectNode result=(ObjectNode)data(transfers.handle(request(run,"GET",base+"/rules",null),actor));result.setAll(AgentTools.tradeContract());return result;}
 public JsonNode read(AgentRun run,Actor actor,JsonNode args){
  Scenario s=scope(run,actor,false);String resource=Requests.text(args,"resource"),base="/scenarios/"+run.scenarioId;
  if(Arrays.asList("squad_analysis","candidates","comparison").contains(resource))return scouting.read(run,actor,args);
  if(args.has("metrics")||args.has("attributeRanges"))throw new DomainException("INVALID_INPUT","metrics/attributeRanges仅用于球探报告");
  if("metric_catalog".equals(resource)){if(args.has("id")||args.has("query")||args.has("playerIds"))throw new DomainException("INVALID_INPUT","指标字典不接受球员或筛选条件");return AgentScoutingMetrics.catalog();}
  if(args.has("playerIds"))throw new DomainException("INVALID_INPUT","playerIds仅用于comparison");
  if("context".equals(resource))return node(Json.map("saveId",run.lineupId,"scenarioId",s.id,"clubId",run.clubId,"simulationClock",java.time.Instant.ofEpochMilli(s.simulationClock).toString(),"clubs",repo.clubs(s.id),"roster",AgentModelGateway.parse(roster.handle(request(run,"GET",base+"/roster",null),actor).json),"context",data(roster.handle(request(run,"GET",base+"/context",null),actor)),"finance",data(transfers.handle(request(run,"GET",base+"/finance",null),actor)),"rules",rules(run,actor,base),"requirements",run.requirementsJson==null?null:AgentModelGateway.parse(run.requirementsJson),"latestUserSequence",run.lastUserSequence));
  if("rules".equals(resource))return node(Json.map("data",rules(run,actor,base)));
  if("offer".equals(resource))return offerView(run,actor,id(args,"id"));
  if("player".equals(resource)){String player=id(args,"id");access.player(s,player);ObjectNode value=(ObjectNode)node(Json.map("player",repo.player(player),"registration",repo.registration(player),"contract",repo.contract(player),"profile",data(profiles.handle(request(run,"GET",base+"/profiles/"+player,null),actor)),"valuation",read(run,actor,node(Json.map("resource","valuation","query",Json.map("playerId",player))))));value.set("negotiationGuide",negotiationGuide(value.path("valuation").path("data")));return value;}
  String suffix="market".equals(resource)?"market":resource;
  if(!Arrays.asList("roster","market","offers","loans","obligations","clauses","finance","rules","valuation").contains(resource))throw new DomainException("INVALID_INPUT","未知交易查询");
  ApiRequest r=request(run,"GET",base+("clauses".equals(resource)?"/extras/clauses":"/"+suffix),null);
  JsonNode query=args.path("query");if(query.isObject()){Iterator<String> keys=query.fieldNames();while(keys.hasNext()){String k=keys.next();if(!Arrays.asList("q","keyword","positions","position","clubId","leagueId","originType","availability","contractStatus","ageMin","ageMax","simulatedValueMin","simulatedValueMax","salaryMin","salaryMax","overallMin","overallMax","potentialMin","potentialMax","attributeCode","minValue","maxValue","ranges","sortBy","sortDirection","page","pageSize","status","box","playerId").contains(k))throw new DomainException("INVALID_INPUT","不支持筛选字段 "+k);String v=query.get(k).asText();if(v.length()>1500)throw new DomainException("INVALID_INPUT","筛选内容过长");r.query.put(k,v);}}
  ApiResponse response="roster".equals(resource)?roster.handle(r,actor):"market".equals(resource)?scenarios.handle(r,actor):"clauses".equals(resource)?extras.handle(r,actor):transfers.handle(r,actor);
  return AgentModelGateway.parse(response.json);
 }
 static ObjectNode negotiationGuide(JsonNode valuation){ObjectNode guide=Json.MAPPER.createObjectNode();java.math.BigDecimal amount=new java.math.BigDecimal(valuation.path("amount").asText());guide.put("source","SIMULATED_PROJECT_RULE").put("permanentReferenceGBP",amount).put("loanReferenceGBP",amount.multiply(TradeAiPolicy.SALARY_RATE).setScale(2,java.math.RoundingMode.HALF_UP));ObjectNode salaries=guide.putObject("minimumAnnualSalaryByRole");for(String role:new String[]{"CORE","STARTER","ROTATION","BENCH"})salaries.put(role,TradeMath.contractTarget(amount,role));guide.put("notice","全租借期费用参考与完整年薪不同；工资分担只影响我方承诺。参考不是预算或成交同意，必须核对实际报价及用户授权。");return guide;}
 public JsonNode explain(AgentRun run,Actor actor,JsonNode args){
  scope(run,actor,false);String mode=Requests.text(args,"mode");
  if(!Arrays.asList("CONTEXT","OFFER").contains(mode)||"CONTEXT".equals(mode)&&args.has("offerId"))throw new DomainException("INVALID_INPUT","说明模式须为CONTEXT或OFFER；仅OFFER接受offerId");
  JsonNode context=read(run,actor,node(Json.map("resource","context")));ObjectNode finance=Json.MAPPER.createObjectNode();for(String field:new String[]{"initialized","cashBalance","reservedObligations","availableBudget","annualSalaryCommitment","version","currency"})if(context.path("finance").has(field))finance.set(field,context.path("finance").get(field));
  ObjectNode fresh=object(Json.map("saveId",run.lineupId,"scenarioId",run.scenarioId,"clubId",run.clubId,"latestUserSequence",run.lastUserSequence,"readAt",System.currentTimeMillis(),"simulationClock",context.path("simulationClock"),"finance",finance,"requirements",context.path("requirements"),"requirementsCurrent",run.requirementsSequence==run.lastUserSequence));
  if("OFFER".equals(mode)){
   String target=id(args,"offerId");ObjectNode view=(ObjectNode)offerView(run,actor,target);fresh.set("offer",view);
   for(JsonNode asset:view.path("terms").path("exchangeAssets")){SimulationPlayer p=repo.player(asset.path("playerId").asText());((ObjectNode)asset).put("playerName",p==null?null:p.displayName);}
   for(Transfer transfer:repo.transfers(run.scenarioId))if(target.equals(transfer.offerId)){
    fresh.put("transferId",transfer.id);ArrayNode entries=fresh.putArray("entries");for(JsonNode e:context.path("finance").path("entries"))if(transfer.id.equals(e.path("transferId").asText()))entries.add(e);
   }
  }
  return AgentTradeFacts.explain(fresh);
 }
 public JsonNode prepare(AgentRun run,Actor actor,JsonNode args,String commandKey){
  return prepareScoped(run,actor,args,commandKey,null);
 }
 public JsonNode cancelSuperseded(AgentRun run,Actor actor,JsonNode args,String commandKey,JsonNode previous){if(!Arrays.asList("cancel","withdraw").contains(args.path("operation").asText()))throw new DomainException("FORBIDDEN","旧授权仅能撤销原报价");return prepareScoped(run,actor,args,commandKey,previous);}
 private JsonNode prepareScoped(AgentRun run,Actor actor,JsonNode args,String commandKey,JsonNode previous){
  scope(run,actor,true);JsonNode mandate=previous==null?AgentMandate.ready(run):previous;String operation=Requests.text(args,"operation");
  if(!Arrays.asList("create","update","negotiate","contract","withdraw","cancel").contains(operation))throw new DomainException("FORBIDDEN","Agent 不可调用此交易动作");
  if(!args.path("terms").isObject())throw new DomainException("INVALID_INPUT","terms 须为对象");ObjectNode body=args.path("terms").deepCopy();
  Set<String> fields=new HashSet<String>(Arrays.asList("type","playerId","fromClub","toClub","fee","currency","expiresAt","loanEndAt","upfrontAmount","installments","exchangeAssets","clauses","cashPayerClub","borrowerSalarySharePercent","useReleaseClause","annualSalary","contractYears","squadRole","signingFee","agentFee","reason"));
  Iterator<String> keys=body.fieldNames();while(keys.hasNext())if(!fields.contains(keys.next()))throw new DomainException("INVALID_INPUT","交易包含未开放字段");
  body.put("actingClub",run.clubId);body.put("idempotencyKey",commandKey);
  String path,method;
  if("create".equals(operation)){path="/scenarios/"+run.scenarioId+"/offers";method="POST";}
  else {String offerId=id(args,"offerId");offer(run,offerId);
   body.put("expectedVersion",Requests.version(args));path="/offers/"+offerId+("update".equals(operation)?"":"/"+operation);method="update".equals(operation)?"PUT":"POST";
  }
  if(Arrays.asList("cancel","withdraw").contains(operation))AgentMandate.cancellation(mandate,run.clubId,offerView(run,actor,id(args,"offerId")));
  JsonNode result=data(transfers.handle(request(run,method,path,body),actor));JsonNode view=result.has("offer")?result.path("offer"):result;
  if(!Arrays.asList("cancel","withdraw").contains(operation))AgentMandate.offer(mandate,run.clubId,view);return result;
 }
 private LoanAgreement loan(AgentRun run,String id){for(LoanAgreement l:repo.loans(run.scenarioId))if(l.id.equals(id)&&(run.clubId.equals(l.ownerClub)||run.clubId.equals(l.borrowerClub)))return l;throw new DomainException("NOT_FOUND","当前存档中找不到活跃租借");}
 private TradeClause clause(AgentRun run,String id){for(Transfer t:repo.transfers(run.scenarioId))for(TradeClause c:repo.clauses(t.id))if(c.id.equals(id)&&(run.clubId.equals(c.debtorClub)||run.clubId.equals(c.beneficiaryClub)))return c;throw new DomainException("NOT_FOUND","当前存档中找不到条款");}
 private Transfer transfer(AgentRun run,String id){for(Transfer t:repo.transfers(run.scenarioId))if(t.id.equals(id))return t;throw new DomainException("NOT_FOUND","后续操作对应的交易不存在");}
 static void payableInstallment(TradeObligation o){if(!"INSTALLMENT".equals(o.type)||!"PENDING".equals(o.status))throw new DomainException("TRANSFER_STATE_CONFLICT","只有尚未支付的分期才能生成付款确认");}
 static void payableClause(TradeClause c,String club){if(!club.equals(c.debtorClub)||!Arrays.asList("SELL_ON","BONUS").contains(c.type)||!"TRIGGERED_PENDING_SETTLEMENT".equals(c.status))throw new DomainException("TRANSFER_STATE_CONFLICT","条款未触发、已经结算或当前球队不是付款方，不能生成付款确认");}
 /** Snapshot binds the confirmation to all displayed terms, finance and target ownership. */
 public String recoveryStatus(AgentRun run,Actor actor,String action,String target){
  Scenario s=scope(run,actor,false);String status;
  if("settle".equals(action)){status=offer(run,target).status;return "READY_TO_SETTLE".equals(status)?"PENDING":"COMPLETED".equals(status)?"COMPLETED":"CHANGED";}
  if("return".equals(action)||"buyout".equals(action)){status=loan(run,target).status;return "ACTIVE".equals(status)?"PENDING":("return".equals(action)?"RETURNED":"BOUGHT_OUT").equals(status)?"COMPLETED":"CHANGED";}
  if("pay_obligation".equals(action)){TradeObligation o=repo.obligation(target,false);if(o==null||!s.id.equals(o.scenarioId)||!run.clubId.equals(o.clubId))return "CHANGED";return "PENDING".equals(o.status)?"PENDING":"SETTLED".equals(o.status)?"COMPLETED":"CHANGED";}
  if("settle_clause".equals(action)||"exercise_clause".equals(action)){TradeClause c=clause(run,target);status=c.status;return ("settle_clause".equals(action)?"TRIGGERED_PENDING_SETTLEMENT":"ACTIVE").equals(status)?"PENDING":("settle_clause".equals(action)?"SETTLED":"EXERCISED").equals(status)?"COMPLETED":"CHANGED";}
  return "CHANGED";
 }
 public ObjectNode snapshot(AgentRun run,Actor actor,String action,String target){
  Scenario s=scope(run,actor,true);JsonNode mandate=AgentMandate.ready(run);ObjectNode snap=object(Json.map("saveId",run.lineupId,"clubId",run.clubId,"scenarioId",run.scenarioId,"simulationClock",s.simulationClock,"action",action,"targetId",target,"requirements",mandate,"currency","GBP"));
  snap.set("finance",node(repo.finance(run.clubId,false)));snap.put("annualSalaryCommitment",repo.annualSalaryCommitment(s.id,run.clubId).toPlainString());
  ObjectNode payload=snap.putObject("command");payload.put("actingClub",run.clubId);
  String operation;JsonNode targetView;String player=null;java.math.BigDecimal payment=java.math.BigDecimal.ZERO;
  if("settle".equals(action)){
   TransferOffer o=offer(run,target);targetView=offerView(run,actor,target);if(!"READY_TO_SETTLE".equals(o.status))throw new DomainException("TRANSFER_STATE_CONFLICT","报价尚未取得完整同意，不能请求成交确认");
   AgentMandate.offer(mandate,run.clubId,targetView);operation=mandate.path("operation").asText();payload.put("expectedVersion",o.version);player=o.playerId;
   ArrayNode assets=snap.putArray("exchangeRegistrations"),names=snap.putArray("exchangePlayers");for(JsonNode a:targetView.path("terms").path("exchangeAssets")){String assetId=a.path("playerId").asText();assets.add(node(repo.registration(assetId)));SimulationPlayer asset=repo.player(assetId);names.addObject().put("id",assetId).put("name",asset==null?null:asset.displayName);}
   snap.set("counterpartyFinance",node(repo.finance(run.clubId.equals(o.toClub)?o.fromClub:o.toClub,false)));
   String payer=targetView.path("terms").path("cashPayerClub").asText(o.toClub);snap.put("cashDirection",run.clubId.equals(payer)?"PAY":"RECEIVE");
  }else if("return".equals(action)||"buyout".equals(action)){
   LoanAgreement l=loan(run,target);if(!"ACTIVE".equals(l.status))throw new DomainException("TRANSFER_STATE_CONFLICT","租借已经结束，不能重复归还或买断");player=l.playerId;targetView=node(l);operation="return".equals(action)?"RETURN":"BUYOUT";
   if("buyout".equals(action)){if(!run.clubId.equals(l.borrowerClub)||l.buyoutAmount==null)throw new DomainException("INVALID_INPUT","没有可用买断条款");payment=l.buyoutAmount;TradeClause found=null;for(TradeClause c:repo.clauses(l.transferId))if("BUYOUT".equals(c.type))found=c;if(found==null)throw new DomainException("NOT_FOUND","买断条款不存在");payload.put("expectedVersion",found.version);snap.set("clause",node(found));}
  }else if("pay_obligation".equals(action)){
   TradeObligation o=repo.obligation(target,false);if(o==null||!s.id.equals(o.scenarioId)||!run.clubId.equals(o.clubId))throw new DomainException("NOT_FOUND","待付款项不存在");payableInstallment(o);Transfer t=transfer(run,o.transferId);player=t.playerId;snap.set("transfer",node(t));targetView=node(o);operation="PAY_INSTALLMENT";payment=o.amount;payload.put("expectedVersion",o.version);
  }else if("settle_clause".equals(action)||"exercise_clause".equals(action)){
   TradeClause c=clause(run,target);if("BUYOUT".equals(c.type))throw new DomainException("INVALID_INPUT","BUYOUT须通过租借买断入口：读取loans获取对应loan.id，set_requirements operation=BUYOUT，再request_confirmation action=buyout、targetId=loan.id。无需等待租借到期，也不能用归还后另购代替。");Transfer t=transfer(run,c.transferId);player=t.playerId;snap.set("transfer",node(t));targetView=node(c);operation="settle_clause".equals(action)?"PAY_CLAUSE":"EXERCISE_CLAUSE";payload.put("expectedVersion",c.version);
   if("settle_clause".equals(action)){payableClause(c,run.clubId);for(TradeObligation o:repo.obligations(s.id,run.clubId))if(c.id.equals(o.clauseId)&&"PENDING".equals(o.status)){payment=o.amount;snap.set("obligation",node(o));}if(!snap.has("obligation"))throw new DomainException("TRANSFER_STATE_CONFLICT","条款尚无待付款义务，不能生成付款确认");}
   else if(!run.clubId.equals(c.beneficiaryClub)||!Arrays.asList("BUYBACK","FIRST_REFUSAL").contains(c.type)||!"ACTIVE".equals(c.status))throw new DomainException("TRANSFER_STATE_CONFLICT","购买权尚不可申请或已经处理");
  }else throw new DomainException("INVALID_INPUT","未知确认动作");
  if(!operation.equals(mandate.path("operation").asText()))throw AgentMandate.denied("确认动作与当前任务不一致");
  if(!"settle".equals(action)&&player!=null)AgentMandate.followupPlayer(mandate,player);
  AgentMandate.cap(payment,mandate,"maxCashCommitment");snap.put("payment",payment.toPlainString());snap.set("target",targetView);
  if(player!=null){snap.set("player",node(repo.player(player)));snap.set("registration",node(repo.registration(player)));snap.set("contract",node(repo.contract(player)));if("buyout".equals(action)){PlayerContract c=repo.contract(player);if(c!=null){AgentMandate.cap(c.annualSalary,mandate,"maxAnnualSalary");if(c.years>mandate.path("maxContractYears").asInt())throw AgentMandate.denied("买断后的合同年限超出授权");}}}
  if("settle".equals(action)){ObjectNode blocker=AgentSettlementCheck.check(snap);if(blocker!=null)snap.set("executionBlocker",blocker);}
  return snap;
 }
 public JsonNode commit(AgentRun run,Actor actor,String action,String target,JsonNode saved,String key){
  ObjectNode body=saved.path("command").deepCopy();body.put("actingClub",run.clubId).put("idempotencyKey",key);
  String base="/scenarios/"+run.scenarioId,path;
  if("settle".equals(action))path="/offers/"+target+"/settle";
  else if("return".equals(action))path=base+"/loans/"+target+"/return";
  else if("buyout".equals(action))path=base+"/extras/loans/"+target+"/buyout";
  else if("pay_obligation".equals(action))path=base+"/obligations/"+target+"/settle";
  else if("settle_clause".equals(action))path=base+"/extras/clauses/"+target+"/settle";
  else if("exercise_clause".equals(action))path=base+"/extras/clauses/"+target+"/exercise";
  else throw new DomainException("FORBIDDEN","未开放确认动作");
  ApiRequest r=request(run,"POST",path,body);return data(path.contains("/extras/")?extras.handle(r,actor):transfers.handle(r,actor));
 }
}
