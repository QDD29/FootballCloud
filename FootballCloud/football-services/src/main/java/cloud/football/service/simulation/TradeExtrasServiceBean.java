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

/** Exchange, clauses and manual follow-up actions. Mutations share the scenario JTA write lock. */
@Stateless @LocalBean public class TradeExtrasServiceBean implements DomainEndpoint {
 @EJB private SimulationRepository repo;
 @EJB private SimulationAccess access;
 @EJB private TradeRosterServiceBean roster;
 @EJB private GameServiceBean game;
 @EJB private TrainingRepository training;

 private static DomainException invalid(String message){return new DomainException("INVALID_INPUT",message);}
 private static DomainException conflict(String message){return new DomainException("TRANSFER_STATE_CONFLICT",message);}
 private static String id(String prefix){return prefix+UUID.randomUUID();}

 /** New unconditional commitments must fit alongside the base deal, not in isolation. */
 public BigDecimal fixedCommitments(OfferTerms terms,String tradeType){
  BigDecimal total=TradeMath.ZERO;
  for(TradeExtrasRules.ClauseSpec clause:TradeExtrasRules.clauses(terms.clausesJson,tradeType))
   if("BUYOUT".equals(clause.type)&&"MANDATORY".equals(clause.buyoutType))total=total.add(clause.amount);
  return total;
 }

 public BigDecimal exchangeValue(Scenario scenario,TransferOffer offer,OfferTerms terms){
  BigDecimal total=TradeMath.ZERO;
  for(JsonNode asset:assetInputs(terms.exchangeAssetsJson,offer.playerId)){
   String playerId=Requests.text(asset,"playerId");SimulationPlayer player=access.player(scenario,playerId);
   Registration registration=repo.registration(playerId);
   if(registration==null||!offer.toClub.equals(registration.owningClub)||registration.activeLoanId!=null
       ||registration.reservedOfferId!=null&&!offer.id.equals(registration.reservedOfferId))
    throw conflict("交换球员不属于转入球队，或正被其他交易占用");
   total=total.add(valuation(scenario,player));
  }
  return total;
 }

 @Override public ApiResponse handle(ApiRequest request,Actor actor){
  Requests.authenticated(actor);String[] parts=request.path.split("/");
  if(parts.length<5||!"extras".equals(parts[3]))throw new DomainException("NOT_FOUND","交易扩展接口不存在");
  Scenario s=access.scenario(parts[2],actor,!"GET".equals(request.method));
  JsonNode body=Json.body(request);String area=parts[4];
  if("clauses".equals(area)){
   if(parts.length==5)return clauses(request,actor,s);
   if(parts.length==7&&"settle".equals(parts[6]))return settleClause(request,actor,s,body,parts[5]);
   if(parts.length==7&&"exercise".equals(parts[6]))return exercise(request,actor,s,body,parts[5]);
  }
  if("loans".equals(area)&&parts.length==7&&"buyout".equals(parts[6]))
   return buyout(request,actor,s,body,parts[5]);
  if("events".equals(area)&&parts.length==6&&"simulate".equals(parts[5]))
   return simulate(request,actor,s,body);
  if("events".equals(area)&&parts.length==6&&"market".equals(parts[5]))
   return marketEvent(request,actor,s,body);
  throw new DomainException("NOT_FOUND","交易扩展接口不存在");
 }

 /** Called before the principal player or money moves, inside TransferServiceBean's transaction. */
 public void validateBeforeSettlement(Scenario s,TransferOffer offer,OfferTerms terms,Actor actor,ApiRequest request){
  List<String> ids=TradeExtrasRules.exchangeIds(terms.exchangePlayerIdsJson,offer.playerId);
  List<JsonNode> assets=assetInputs(terms.exchangeAssetsJson,offer.playerId);
  if("LOAN".equals(offer.type)&&!assets.isEmpty())throw invalid("租借报价不能同时交换永久归属球员");
  if(ids.size()!=assets.size())throw invalid("每名交换球员都必须提供模拟合同条件");
  Set<String> actual=new HashSet<String>();for(JsonNode asset:assets)actual.add(asset.path("playerId").asText());
  if(!actual.equals(new HashSet<String>(ids)))throw invalid("交换球员 ID 与合同资产不一致");
  String payer=terms.cashPayerClub==null?offer.toClub:terms.cashPayerClub;
  if(!payer.equals(offer.toClub)&&!payer.equals(offer.fromClub))throw invalid("现金付款方必须是交易双方之一");
  if(!payer.equals(offer.toClub)&&assets.isEmpty())throw invalid("反向现金补差仅适用于球员交换");
  List<TradeExtrasRules.ClauseSpec> clauses=TradeExtrasRules.clauses(terms.clausesJson,offer.type);
  if(terms.borrowerSalarySharePercent!=null&&(terms.borrowerSalarySharePercent.signum()<0
      ||terms.borrowerSalarySharePercent.compareTo(new BigDecimal("100"))>0
      ||terms.borrowerSalarySharePercent.scale()>2||!"LOAN".equals(offer.type)))
   throw invalid("租借工资承担比例须为 0% 至 100% 且只能用于租借");
  for(TradeExtrasRules.ClauseSpec clause:clauses)if("BUYOUT".equals(clause.type)&&"LOAN".equals(offer.type)){
   FinanceAccount buyer=repo.finance(offer.toClub,true);
   if("MANDATORY".equals(clause.buyoutType)&&buyer!=null)
    TradeMath.affordable(buyer.cashBalance,buyer.reservedObligations,TradeMath.ZERO,clause.amount);
  }
  for(Transfer earlier:repo.transfers(s.id))if(offer.playerId.equals(earlier.playerId))
   for(TradeClause right:repo.clauses(earlier.id))if("EXERCISE_REQUESTED".equals(right.status)
       &&Arrays.asList("BUYBACK","FIRST_REFUSAL").contains(right.type)
       &&offer.fromClub.equals(right.debtorClub)&&offer.toClub.equals(right.beneficiaryClub)){
    if("BUYBACK".equals(right.type)&&right.amount!=null&&offer.fee.compareTo(right.amount)!=0)
     throw invalid("回购报价必须等于已签订的回购金额");
   }
  for(JsonNode asset:assets){
   String playerId=Requests.text(asset,"playerId");access.player(s,playerId);
   Registration registration=repo.registration(playerId);
   if(registration==null||!s.id.equals(registration.scenarioId)||!offer.toClub.equals(registration.owningClub)
       ||registration.activeLoanId!=null||registration.reservedOfferId!=null)
    throw conflict("交换球员不属于转入球队，或正被租借/其他交易占用");
   BigDecimal salary=salary(asset);int years=years(asset);String role=role(asset);
   BigDecimal value=valuation(s,repo.player(playerId));
   if(!"ACCEPTED".equals(TradeMath.playerDecision(salary,value,role,1)))
    throw new DomainException("PLAYER_REJECTED","交换球员的模拟个人合同未获接受: "+repo.player(playerId).displayName);
   if(years<1||years>5)throw invalid("交换球员合同年限须为 1 至 5 年");
  }
 }

 /** A requested fixed-price buyback is honored by the club; personal consent and payment remain separate. */
 public BigDecimal requestedBuybackAmount(Scenario s,TransferOffer offer){
  if(!"PERMANENT".equals(offer.type))return null;
  for(Transfer earlier:repo.transfers(s.id))if(offer.playerId.equals(earlier.playerId))
   for(TradeClause right:repo.clauses(earlier.id))if("BUYBACK".equals(right.type)
       &&"EXERCISE_REQUESTED".equals(right.status)&&offer.fromClub.equals(right.debtorClub)
       &&offer.toClub.equals(right.beneficiaryClub)){
    if(right.amount==null||right.amount.signum()<=0)throw new DomainException("DATASET_INVALID","回购权缺少有效约定金额");
    return right.amount;
   }
  return null;
 }

 /** Called after the base deal is posted, before its JTA transaction commits. */
 public void applyAfterBaseSettlement(Scenario s,TransferOffer offer,OfferTerms terms,Transfer transfer,
      Actor actor,ApiRequest request){
  long now=System.currentTimeMillis();
  if("LOAN".equals(offer.type)){
   LoanAgreement loan=loanForTransfer(s,transfer.id);
   if(loan==null)throw new DomainException("DATASET_INVALID","租借协议不存在");
   loan.borrowerSalarySharePercent=terms.borrowerSalarySharePercent==null?TradeMath.ZERO:terms.borrowerSalarySharePercent;
  }
  for(JsonNode asset:assetInputs(terms.exchangeAssetsJson,offer.playerId)){
   String playerId=Requests.text(asset,"playerId");Registration registration=repo.registration(playerId);
   if(registration==null||!offer.toClub.equals(registration.owningClub)||registration.activeLoanId!=null)
    throw conflict("交换球员归属在结算前发生变化");
   training.interruptForDeparture(s.id,playerId,registration.playingClub,offer.fromClub,cloud.football.service.support.SystemTime.now());
   repo.closeHistory(s.id,playerId,cloud.football.service.support.SystemTime.now(s));
   registration.owningClub=offer.fromClub;registration.playingClub=offer.fromClub;
   MembershipHistory history=new MembershipHistory();history.id=id("membership-");history.scenarioId=s.id;
   history.playerId=playerId;history.owningClub=offer.fromClub;history.playingClub=offer.fromClub;
   history.validFrom=cloud.football.service.support.SystemTime.now(s);history.reason="EXCHANGE";history.transferRef=transfer.id;repo.save(history);
   OfferAsset snapshot=new OfferAsset();snapshot.id=id("asset-");snapshot.scenarioId=s.id;
   snapshot.offerId=offer.id;snapshot.transferId=transfer.id;snapshot.playerId=playerId;
   snapshot.fromClub=offer.toClub;snapshot.toClub=offer.fromClub;
   snapshot.valuationSnapshot=valuation(s,repo.player(playerId));snapshot.annualSalary=salary(asset);
   snapshot.contractYears=years(asset);snapshot.squadRole=role(asset);snapshot.status="COMPLETED";
   snapshot.source="SIMULATED_RULE";snapshot.contractAccepted=true;snapshot.createdAt=now;repo.save(snapshot);
   PlayerContract contract=repo.contract(playerId);
   boolean newContract=contract==null;
   if(newContract){contract=new PlayerContract();contract.playerId=playerId;contract.scenarioId=s.id;}
   contract.clubId=offer.fromClub;contract.annualSalary=snapshot.annualSalary;contract.salaryCommitment=snapshot.annualSalary;
   contract.signingFee=TradeMath.ZERO;contract.agentFee=TradeMath.ZERO;
   contract.years=snapshot.contractYears;contract.squadRole=snapshot.squadRole;
   contract.status="ACTIVE";contract.source="SIMULATED";contract.signedAt=now;
   if(newContract)repo.save(contract);
   TransferOffer reverse=new TransferOffer();reverse.playerId=playerId;reverse.fromClub=offer.toClub;reverse.toClub=offer.fromClub;
   roster.synchronizeOnSettlement(s,reverse,actor);
   audit(s,transfer.id,playerId,actor,request,"EXCHANGE_ASSET","COMPLETED",snapshot.id,null);
   for(TransferOffer other:repo.offers(s.id))if(!other.id.equals(offer.id)&&playerId.equals(other.playerId)
      &&Arrays.asList("DRAFT","SUBMITTED","COUNTERED","ACCEPTED","READY_TO_SETTLE").contains(other.status))
    other.status="INVALIDATED";
  }
  for(TradeExtrasRules.ClauseSpec spec:TradeExtrasRules.clauses(terms.clausesJson,offer.type)){
   TradeClause clause=new TradeClause();clause.id=id("clause-");clause.scenarioId=s.id;
   clause.transferId=transfer.id;clause.type=spec.type;clause.status="ACTIVE";
   clause.beneficiaryClub=offer.fromClub;clause.debtorClub=offer.toClub;
   clause.amount=spec.amount;clause.percentage=spec.percentage;clause.threshold=spec.threshold;
   clause.conditionType=spec.conditionType;clause.termsJson=spec.json;clause.createdAt=now;
   repo.save(clause);
   if("BUYOUT".equals(spec.type)){
    LoanAgreement loan=loanForTransfer(s,transfer.id);
    if(loan==null)throw new DomainException("DATASET_INVALID","买断条款没有租借协议");
    loan.buyoutType=spec.buyoutType;loan.buyoutAmount=spec.amount;
    if("MANDATORY".equals(spec.buyoutType))trigger(s,clause,offer.toClub,offer.fromClub,spec.amount,
      "MANDATORY_BUYOUT",transfer.id,null,now,actor);
   }
  }
  if("PERMANENT".equals(transfer.type))triggerSellOn(s,transfer,now,actor);
  if("PERMANENT".equals(transfer.type))completePurchaseRights(s,transfer,now,actor,request);
 }

 /** Called by manual loan return, in the same JTA transaction as registration restoration. */
 public void onLoanReturn(Scenario s,LoanAgreement loan,Actor actor,ApiRequest request){
  TradeClause clause=buyoutClause(s,loan.transferId);
  if(clause==null)return;
  if("MANDATORY".equals(loan.buyoutType))throw conflict("强制买断须先手动结算，不能归还");
  if(!"OPTIONAL".equals(loan.buyoutType))return;
  if(!"ACTIVE".equals(clause.status))throw conflict("可选买断条款状态不允许归还");
  clause.status="LAPSED";
  audit(s,loan.transferId,loan.playerId,actor,request,"BUYOUT_LAPSED","LAPSED",clause.id,
    "用户主动归还租借球员，可选买断权随之失效");
 }

 private List<JsonNode> assetInputs(String json,String target){
  JsonNode rows;
  try {rows=Json.MAPPER.readTree(json==null?"[]":json);}catch(Exception exception){throw invalid("交换资产 JSON 无效");}
  if(rows==null||!rows.isArray()||rows.size()>2)throw invalid("交换资产至多两名");
  Set<String> unique=new HashSet<String>();List<JsonNode> assets=new ArrayList<JsonNode>();
  for(JsonNode item:rows){
   if(!item.isObject())throw invalid("交换资产须为对象");
   String playerId=Requests.text(item,"playerId");
   if(playerId.equals(target)||!unique.add(playerId))throw invalid("交换资产 ID 重复或与目标相同");
   Set<String> allowed=new HashSet<String>(Arrays.asList("playerId","annualSalary","contractYears","squadRole"));
   Iterator<String> names=item.fieldNames();while(names.hasNext())if(!allowed.contains(names.next()))throw invalid("交换资产存在未支持字段");
   salary(item);years(item);role(item);assets.add(item);
  }
  return assets;
 }
 private static BigDecimal salary(JsonNode item){
  BigDecimal value=TradeMath.optional(item,"annualSalary",null);
  if(value==null)throw invalid("交换球员 annualSalary 必填");
  return value;
 }
 private static int years(JsonNode item){
  JsonNode node=item.get("contractYears");
  if(node==null||!node.isIntegralNumber()||!node.canConvertToInt()||node.asInt()<1||node.asInt()>5)
   throw invalid("交换合同年限须为 1 至 5 年");
  return node.asInt();
 }
 private static String role(JsonNode item){
  String role=Requests.text(item,"squadRole");
  if(!Arrays.asList("CORE","STARTER","ROTATION","BENCH").contains(role))throw invalid("交换球员定位无效");
  return role;
 }
 private BigDecimal valuation(Scenario s,SimulationPlayer player){
  SimulationPlayerProfile profile=player==null?null:repo.profile(player.id);
  if(profile!=null&&profile.simulatedValue!=null)return profile.simulatedValue;
  BigDecimal overall=null,potential=null;
  if(s.gameSnapshotId!=null&&player!=null){
   if("GAME".equals(player.originType)){
    overall=game.approvedAttribute(s.gameSnapshotId,player.subjectRef,"overallrating");
    potential=game.approvedAttribute(s.gameSnapshotId,player.subjectRef,"potential");
   }else if("REAL".equals(player.originType)){
    overall=game.approvedAttributeForReal(s.gameSnapshotId,player.subjectRef,s.identityMappingVersion,"overallrating");
    potential=game.approvedAttributeForReal(s.gameSnapshotId,player.subjectRef,s.identityMappingVersion,"potential");
   }
  }
  return TradeMath.valuation(overall,potential);
 }

 private ApiResponse clauses(ApiRequest request,Actor actor,Scenario s){
  Requests.method(request,"GET");String club=request.parameter("actingClub");access.manager(s,club,actor);
  List<Object> items=new ArrayList<Object>();
  for(Transfer transfer:repo.transfers(s.id))for(TradeClause clause:repo.clauses(transfer.id)){
   if(!club.equals(clause.beneficiaryClub)&&!club.equals(clause.debtorClub))continue;
   if(request.parameter("status")!=null&&!request.parameter("status").equals(clause.status))continue;
   items.add(Json.map("clause",clause,"transfer",transfer,"player",repo.player(transfer.playerId),"source","SIMULATION"));
  }
  int page=Requests.page(request),size=Requests.size(request),start=Math.min((page-1)*size,items.size());
  return Json.ok(request,items.subList(start,Math.min(start+size,items.size())),
    Json.map("page",page,"pageSize",size,"total",items.size(),"currency","GBP"),Collections.emptyList());
 }

 private ApiResponse simulate(ApiRequest request,Actor actor,Scenario s,JsonNode body){
  Requests.method(request,"POST");String club=Requests.text(body,"actingClub");access.manager(s,club,actor);
  String playerId=Requests.text(body,"playerId");access.player(s,playerId);
  String command="extras:event:simulate:"+playerId;CommandReceipt previous=existing(request,s,actor,body,command);
  if(previous!=null)return new ApiResponse(previous.responseStatus,previous.responseJson);
  Registration registration=repo.registration(playerId);
  if(registration==null||!club.equals(registration.playingClub))throw conflict("只能模拟当前球队可用球员的表现");
  long seed;
  if(body.hasNonNull("seed")){
   if(!body.get("seed").isIntegralNumber()||!body.get("seed").canConvertToLong())throw invalid("seed 必须为整数");
   seed=body.get("seed").asLong();
  }else seed=(long)Objects.hash(s.id,playerId,Requests.text(body,"idempotencyKey"));
  Random random=new Random(seed);
  int appearances=1+random.nextInt(4),goals=random.nextInt(3),assists=random.nextInt(3);
  int honours=random.nextInt(20)==0?1:0;
  long now=System.currentTimeMillis();
  TransferEvent event=new TransferEvent();event.id=id("event-");event.scenarioId=s.id;
  event.playerId=playerId;event.actorId=actor.id;event.actingClub=club;
  event.requestId=request.requestId;event.operation="SIMULATED_PERFORMANCE";event.dataOrigin="SIMULATED";
  event.randomSeed=seed;event.simulationTime=cloud.football.service.support.SystemTime.now(s);event.recordedAt=now;
  event.eventPayload=Json.stringify(Json.map("appearances",appearances,"goals",goals,"assists",assists,"honours",honours,
    "source","SIMULATED","ruleVersion","PERFORMANCE_V1"));repo.save(event);
  Map<String,Integer> cumulative=performance(s,playerId,0L);
  List<String> triggered=new ArrayList<String>();
  for(Transfer transfer:repo.transfers(s.id))if(playerId.equals(transfer.playerId))
   for(TradeClause clause:repo.clauses(transfer.id))if("BONUS".equals(clause.type)&&"ACTIVE".equals(clause.status)){
    Map<String,Integer> sinceDeal=performance(s,playerId,clause.createdAt);
    int count=sinceDeal.containsKey(clause.conditionType)?sinceDeal.get(clause.conditionType):0;
    if(clause.threshold!=null&&BigDecimal.valueOf(count).compareTo(clause.threshold)>=0){
     trigger(s,clause,clause.debtorClub,clause.beneficiaryClub,clause.amount,"BONUS",transfer.id,event.id,now,actor);
     triggered.add(clause.id);
    }
   }
  repo.flush();ApiResponse result=Json.ok(request,Json.map("event",event,"totals",cumulative,
    "triggeredClauseIds",triggered,"settlement","MANUAL_REQUIRED","context","SIMULATION"));
  saveReceipt(request,s,actor,body,command,result);return result;
 }

 private ApiResponse marketEvent(ApiRequest request,Actor actor,Scenario scenario,JsonNode body){
  Requests.method(request,"POST");String acting=Requests.text(body,"actingClub");access.manager(scenario,acting,actor);
  String offerId=Requests.text(body,"offerId"),command="extras:market:"+offerId;
  CommandReceipt cached=existing(request,scenario,actor,body,command);
  if(cached!=null)return new ApiResponse(cached.responseStatus,cached.responseJson);
  TransferOffer offer=repo.lockedOffer(offerId);
  if(offer==null||!scenario.id.equals(offer.scenarioId)||!acting.equals(offer.fromClub)&&!acting.equals(offer.toClub))
   throw new DomainException("NOT_FOUND","当前球队的报价不存在");
  TransferRules.state(offer.status,"DRAFT","SUBMITTED","COUNTERED");
  if(SimulationAccess.FREE_AGENT.equals(offer.fromClub))throw invalid("自由签约没有俱乐部竞争报价阶段");
  for(TransferEvent prior:repo.offerEvents(offerId))if("SIMULATED_MARKET_EVENT".equals(prior.operation))
   throw new DomainException("MARKET_EVENT_LIMIT","每笔报价只生成一次模拟市场事件");
  long seed=Objects.hash(scenario.id,offerId,Requests.text(body,"idempotencyKey"));
  if(body.hasNonNull("seed")){if(!body.get("seed").isIntegralNumber()||!body.get("seed").canConvertToLong())throw invalid("seed须为整数");seed=body.get("seed").asLong();}
  TradeAiPolicy.MarketEvent simulation=TradeAiPolicy.marketEvent(seed);
  TransferEvent event=new TransferEvent();event.id=id("event-");event.scenarioId=scenario.id;event.offerId=offerId;
  event.playerId=offer.playerId;event.actorId=actor.id;event.actingClub=acting;event.requestId=request.requestId;
  event.operation="SIMULATED_MARKET_EVENT";event.dataOrigin="SIMULATED";event.randomSeed=seed;
  event.eventPayload=Json.stringify(simulation);event.reason=simulation.explanation;
  event.simulationTime=cloud.football.service.support.SystemTime.now(scenario);event.recordedAt=System.currentTimeMillis();repo.save(event);repo.flush();
  ApiResponse result=Json.ok(request,Json.map("event",event,"simulation",simulation,"offerId",offerId,
    "negotiationImpact","NEXT_CLUB_PROPOSAL","ownershipChanged",false,"moneyMoved",false));
  saveReceipt(request,scenario,actor,body,command,result);return result;
 }

 private Map<String,Integer> performance(Scenario s,String playerId,long since){
  Map<String,Integer> total=new LinkedHashMap<String,Integer>();
  for(String key:Arrays.asList("APPEARANCES","GOALS","ASSISTS","HONOUR"))total.put(key,0);
  for(TransferEvent event:repo.events(s.id))if(playerId.equals(event.playerId)&&event.recordedAt>=since
      &&"SIMULATED_PERFORMANCE".equals(event.operation)&&"SIMULATED".equals(event.dataOrigin)){
   try{
    JsonNode data=Json.MAPPER.readTree(event.eventPayload);
    add(total,"APPEARANCES",data.path("appearances").asInt());
    add(total,"GOALS",data.path("goals").asInt());
    add(total,"ASSISTS",data.path("assists").asInt());
    add(total,"HONOUR",data.path("honours").asInt());
   }catch(Exception exception){throw new DomainException("DATASET_INVALID","模拟表现事件数据无效");}
  }
  return total;
 }
 private static void add(Map<String,Integer> values,String key,int increment){
  if(increment<0||increment>10000)throw new DomainException("DATASET_INVALID","模拟统计增量无效");
  values.put(key,values.get(key)+increment);
 }

 private ApiResponse settleClause(ApiRequest request,Actor actor,Scenario s,JsonNode body,String clauseId){
  Requests.method(request,"POST");String club=Requests.text(body,"actingClub");access.manager(s,club,actor);
  String command="extras:clause:settle:"+clauseId;CommandReceipt cached=existing(request,s,actor,body,command);
  if(cached!=null)return new ApiResponse(cached.responseStatus,cached.responseJson);
  TradeClause clause=findClause(s,clauseId);
  if(clause==null||!club.equals(clause.debtorClub))throw new DomainException("NOT_FOUND","待结算条款不存在");
  TransferRules.version(clause.version,Requests.version(body));
  if(!"TRIGGERED_PENDING_SETTLEMENT".equals(clause.status)
      ||!Arrays.asList("SELL_ON","BONUS").contains(clause.type))throw conflict("该条款尚不可手动结算");
  TradeObligation obligation=pendingForClause(s,clause.id);
  if(obligation==null)throw new DomainException("DATASET_INVALID","条款待办义务不存在");
  FinanceAccount payer=account(s,club,actor),receiver=account(s,clause.beneficiaryClub,actor);
  pay(s,payer,receiver,obligation,actor,request,"CLAUSE_PAYMENT");
  clause.status="SETTLED";clause.settledAt=System.currentTimeMillis();
  audit(s,clause.transferId,null,actor,request,"CLAUSE_SETTLED","SETTLED",clause.id,null);
  repo.flush();ApiResponse result=Json.ok(request,Json.map("clause",clause,"obligation",obligation,
    "payerBalance",payer.cashBalance,"currency","GBP"));
  saveReceipt(request,s,actor,body,command,result);return result;
 }

 private ApiResponse buyout(ApiRequest request,Actor actor,Scenario s,JsonNode body,String loanId){
  Requests.method(request,"POST");String club=Requests.text(body,"actingClub");access.manager(s,club,actor);
  String command="extras:loan:buyout:"+loanId;CommandReceipt cached=existing(request,s,actor,body,command);
  if(cached!=null)return new ApiResponse(cached.responseStatus,cached.responseJson);
  LoanAgreement loan=null;for(LoanAgreement item:repo.loans(s.id))if(loanId.equals(item.id))loan=item;
  if(loan==null||!club.equals(loan.borrowerClub))throw new DomainException("NOT_FOUND","可买断租借不存在");
  roster.requireSelected(s,actor,club);
  Registration registration=repo.registration(loan.playerId);
  if(registration==null||!loan.id.equals(registration.activeLoanId)||!loan.ownerClub.equals(registration.owningClub))
   throw conflict("租借归属已改变");
  if(loan.buyoutType==null||loan.buyoutAmount==null||loan.buyoutAmount.signum()<=0)
   throw conflict("租借没有可执行买断条款");
  TradeClause clause=buyoutClause(s,loan.transferId);
  if(clause==null||!club.equals(clause.debtorClub))throw new DomainException("DATASET_INVALID","买断条款不一致");
  TransferRules.version(clause.version,Requests.version(body));
  if("SETTLED".equals(clause.status)||"BOUGHT_OUT".equals(loan.status))throw conflict("买断已完成");
  if("MANDATORY".equals(loan.buyoutType)&&!"TRIGGERED_PENDING_SETTLEMENT".equals(clause.status))
   throw conflict("强制买断尚未形成待结算义务");
  if("OPTIONAL".equals(loan.buyoutType)&&!"ACTIVE".equals(clause.status))throw conflict("可选买断条款不可执行");
  PlayerContract contract=repo.contract(loan.playerId);
  if(contract==null||!club.equals(contract.clubId)||!"ACTIVE".equals(contract.status))
   throw conflict("买断前须取得球员已接受的模拟个人合同");
  FinanceAccount payer=account(s,club,actor),receiver=account(s,loan.ownerClub,actor);
  TradeObligation obligation="MANDATORY".equals(loan.buyoutType)?pendingForClause(s,clause.id):null;
  if("MANDATORY".equals(loan.buyoutType)&&obligation==null)
   throw new DomainException("DATASET_INVALID","强制买断义务不存在");
  if(obligation==null){
   TradeMath.affordable(payer.cashBalance,payer.reservedObligations,loan.buyoutAmount,TradeMath.ZERO);
   obligation=new TradeObligation();obligation.id=id("obligation-");obligation.scenarioId=s.id;
   obligation.clubId=club;obligation.transferId=loan.transferId;obligation.clauseId=clause.id;
   obligation.type="OPTIONAL_BUYOUT";obligation.status="PENDING";obligation.amount=loan.buyoutAmount;
   obligation.createdAt=System.currentTimeMillis();repo.save(obligation);
   payer.reservedObligations=payer.reservedObligations.add(loan.buyoutAmount);
  }
  pay(s,payer,receiver,obligation,actor,request,"LOAN_BUYOUT");
  training.interruptForDeparture(s.id,loan.playerId,registration.playingClub,club,cloud.football.service.support.SystemTime.now());
  repo.closeHistory(s.id,loan.playerId,cloud.football.service.support.SystemTime.now(s));
  registration.owningClub=club;registration.playingClub=club;registration.activeLoanId=null;
  MembershipHistory history=new MembershipHistory();history.id=id("membership-");history.scenarioId=s.id;
  history.playerId=loan.playerId;history.owningClub=club;history.playingClub=club;
  history.validFrom=cloud.football.service.support.SystemTime.now(s);history.reason="LOAN_BUYOUT";history.transferRef=loan.transferId;repo.save(history);
  loan.status="BOUGHT_OUT";loan.returnedAt=cloud.football.service.support.SystemTime.now(s);
  contract.salaryCommitment=contract.annualSalary;
  Transfer purchase=new Transfer();purchase.id=id("transfer-");purchase.offerId="buyout-"+loan.id;
  purchase.scenarioId=s.id;purchase.playerId=loan.playerId;purchase.fromClub=loan.ownerClub;purchase.toClub=loan.borrowerClub;
  purchase.fromLeague=access.club(s,loan.ownerClub).leagueId;purchase.toLeague=access.club(s,loan.borrowerClub).leagueId;
  purchase.type="PERMANENT";purchase.fee=loan.buyoutAmount;purchase.completedAt=cloud.football.service.support.SystemTime.now(s);purchase.recordedAt=System.currentTimeMillis();
  repo.save(purchase);triggerSellOn(s,purchase,purchase.recordedAt,actor);
  clause.status="SETTLED";clause.settledAt=System.currentTimeMillis();
  audit(s,loan.transferId,loan.playerId,actor,request,"LOAN_BUYOUT","COMPLETED",loan.id,null);
  repo.flush();ApiResponse result=Json.ok(request,Json.map("loan",loan,"registration",registration,
    "clause",clause,"obligation",obligation,"currency","GBP"));
  saveReceipt(request,s,actor,body,command,result);return result;
 }

 private ApiResponse exercise(ApiRequest request,Actor actor,Scenario s,JsonNode body,String clauseId){
  Requests.method(request,"POST");String club=Requests.text(body,"actingClub");access.manager(s,club,actor);
  String command="extras:clause:exercise:"+clauseId;CommandReceipt cached=existing(request,s,actor,body,command);
  if(cached!=null)return new ApiResponse(cached.responseStatus,cached.responseJson);
  TradeClause clause=findClause(s,clauseId);
  if(clause==null||!club.equals(clause.beneficiaryClub))throw new DomainException("NOT_FOUND","购买权不存在");
  TransferRules.version(clause.version,Requests.version(body));
  if(!Arrays.asList("BUYBACK","FIRST_REFUSAL").contains(clause.type)||!"ACTIVE".equals(clause.status))
   throw conflict("购买权不可再次申请行使");
  Transfer transfer=findTransfer(s,clause.transferId);Registration registration=repo.registration(transfer.playerId);
  if(registration==null||!clause.debtorClub.equals(registration.owningClub)
      ||registration.activeLoanId!=null)throw conflict("购买权当前归属或租借状态不符合行使条件");
  clause.status="EXERCISE_REQUESTED";
  audit(s,transfer.id,transfer.playerId,actor,request,"PURCHASE_RIGHT_REQUESTED","EXERCISE_REQUESTED",clause.id,
    "申请已记录；须另行谈判、签约并结算才改变模拟归属");
  repo.flush();ApiResponse result=Json.ok(request,Json.map("clause",clause,
    "settled",false,"ownershipChanged",false,"nextStep","CREATE_TRANSFER_OFFER"));
  saveReceipt(request,s,actor,body,command,result);return result;
 }

 private void triggerSellOn(Scenario s,Transfer next,long now,Actor actor){
  for(Transfer earlier:repo.transfers(s.id)){
   if(earlier.id.equals(next.id)||!earlier.playerId.equals(next.playerId))continue;
   for(TradeClause clause:repo.clauses(earlier.id)){
    if(!"SELL_ON".equals(clause.type)||!"ACTIVE".equals(clause.status)
        ||!next.fromClub.equals(clause.debtorClub))continue;
    if(clause.percentage==null||clause.percentage.signum()<=0)throw new DomainException("DATASET_INVALID","转售比例无效");
    BigDecimal amount=next.fee.multiply(clause.percentage).divide(new BigDecimal("100"),2,RoundingMode.HALF_UP);
    if(amount.signum()==0)continue;
    trigger(s,clause,next.fromClub,clause.beneficiaryClub,amount,"SELL_ON",next.id,null,now,actor);
    clause.triggeredByTransferId=next.id;
   }
  }
 }

 private void completePurchaseRights(Scenario s,Transfer next,long now,Actor actor,ApiRequest request){
  for(Transfer earlier:repo.transfers(s.id)){
   if(earlier.id.equals(next.id)||!earlier.playerId.equals(next.playerId))continue;
   for(TradeClause right:repo.clauses(earlier.id))
    if("EXERCISE_REQUESTED".equals(right.status)
        &&Arrays.asList("BUYBACK","FIRST_REFUSAL").contains(right.type)
        &&next.fromClub.equals(right.debtorClub)&&next.toClub.equals(right.beneficiaryClub)){
     right.status="EXERCISED";right.triggeredByTransferId=next.id;right.settledAt=now;
     audit(s,next.id,next.playerId,actor,request,"PURCHASE_RIGHT_EXERCISED","EXERCISED",right.id,
       "权利通过独立完成的模拟永久转会履行");
    }
  }
 }

 private void trigger(Scenario s,TradeClause clause,String debtor,String beneficiary,BigDecimal amount,
      String type,String transferId,String eventId,long now,Actor actor){
  if(!"ACTIVE".equals(clause.status))throw conflict("条款已触发或处理");
  if(amount==null||amount.signum()<=0||debtor==null||beneficiary==null||debtor.equals(beneficiary))
   throw new DomainException("DATASET_INVALID","待办义务金额或责任方无效");
  FinanceAccount account=account(s,debtor,actor);
  TradeObligation obligation=new TradeObligation();obligation.id=id("obligation-");obligation.scenarioId=s.id;
  obligation.clubId=debtor;obligation.transferId=transferId;obligation.clauseId=clause.id;
  obligation.type=type;obligation.status="PENDING";obligation.amount=amount;obligation.createdAt=now;
  repo.save(obligation);account.reservedObligations=account.reservedObligations.add(amount);
  clause.status="TRIGGERED_PENDING_SETTLEMENT";clause.amount=amount;clause.triggerEventId=eventId;
 }

 private void pay(Scenario s,FinanceAccount payer,FinanceAccount receiver,TradeObligation obligation,
      Actor actor,ApiRequest request,String entryType){
  if(!"PENDING".equals(obligation.status))throw conflict("义务已结算");
  if(payer.cashBalance.compareTo(obligation.amount)<0||payer.reservedObligations.compareTo(obligation.amount)<0)
   throw new DomainException("INSUFFICIENT_BUDGET","现金或预留义务不足，无法手动结算");
  long now=System.currentTimeMillis();payer.cashBalance=payer.cashBalance.subtract(obligation.amount);
  payer.reservedObligations=payer.reservedObligations.subtract(obligation.amount);
  receiver.cashBalance=receiver.cashBalance.add(obligation.amount);
  ledger(s,payer,obligation,actor,request,entryType,obligation.amount.negate(),now);
  ledger(s,receiver,obligation,actor,request,entryType+"_INCOME",obligation.amount,now);
  obligation.status="SETTLED";obligation.settledAt=now;
 }
 private void ledger(Scenario s,FinanceAccount account,TradeObligation obligation,Actor actor,
      ApiRequest request,String type,BigDecimal amount,long now){
  FinanceEntry entry=new FinanceEntry();entry.id=id("finance-");entry.scenarioId=s.id;
  entry.clubId=account.clubId;entry.transferId=obligation.transferId;entry.obligationId=obligation.id;
  entry.actorId=actor.id;entry.type=type;entry.amount=amount;
  entry.balanceAfter=account.cashBalance;entry.balanceBefore=account.cashBalance.subtract(amount);
  entry.idempotencyKey=request.requestId;entry.reason="手动结算模拟"+obligation.type;
  entry.recordedAt=now;repo.save(entry);
 }

 private FinanceAccount account(Scenario s,String club,Actor actor){
  FinanceAccount account=repo.finance(club,true);
  if(account!=null){
   if(!s.id.equals(account.scenarioId))throw new DomainException("DATASET_INVALID","财务账户场景不匹配");
   return account;
  }
  if(access.manages(club,actor))throw new DomainException("BUDGET_UNINITIALIZED","请先确认当前球队初始预算");
  account=new FinanceAccount();account.clubId=club;account.scenarioId=s.id;
  account.initialBalance=TradeMath.DEFAULT_BUDGET;account.cashBalance=TradeMath.DEFAULT_BUDGET;
  account.reservedObligations=TradeMath.ZERO;account.budgetOrigin="DEFAULT_SIMULATED";
  account.initializedAt=System.currentTimeMillis();repo.save(account);
  FinanceEntry opening=new FinanceEntry();opening.id=id("finance-");opening.scenarioId=s.id;
  opening.clubId=club;opening.actorId=actor.id;opening.type="INIT_AI_SIMULATED";
  opening.amount=TradeMath.DEFAULT_BUDGET;opening.balanceBefore=TradeMath.ZERO;
  opening.balanceAfter=TradeMath.DEFAULT_BUDGET;
  opening.reason="AI 对手球队模拟默认预算；仅用于本场景交易";
  opening.recordedAt=account.initializedAt;repo.save(opening);return account;
 }
 private LoanAgreement loanForTransfer(Scenario s,String transferId){
  for(LoanAgreement loan:repo.loans(s.id))if(transferId.equals(loan.transferId))return loan;
  return null;
 }
 private Transfer findTransfer(Scenario s,String transferId){
  for(Transfer transfer:repo.transfers(s.id))if(transfer.id.equals(transferId))return transfer;
  return null;
 }
 private TradeClause findClause(Scenario s,String clauseId){
  for(Transfer transfer:repo.transfers(s.id))for(TradeClause clause:repo.clauses(transfer.id))
   if(clauseId.equals(clause.id))return clause;
  return null;
 }
 private TradeClause buyoutClause(Scenario s,String transferId){
  for(TradeClause clause:repo.clauses(transferId))if("BUYOUT".equals(clause.type))return clause;
  return null;
 }
 private TradeObligation pendingForClause(Scenario s,String clauseId){
  TradeObligation found=null;
  for(SimulationClub club:repo.clubs(s.id))for(TradeObligation item:repo.obligations(s.id,club.id))
   if(clauseId.equals(item.clauseId)&&"PENDING".equals(item.status)){
    if(found!=null)throw new DomainException("DATASET_INVALID","条款存在重复待办义务");
    found=item;
   }
  return found;
 }
 private void audit(Scenario s,String transferId,String playerId,Actor actor,ApiRequest request,
      String operation,String after,String reference,String reason){
  TransferEvent event=new TransferEvent();event.id=id("event-");event.scenarioId=s.id;
  event.transferId=transferId;event.playerId=playerId;event.actorId=actor.id;
  event.operation=operation;event.afterState=after;event.reason=reason;
  event.dataOrigin="SIMULATED";event.eventPayload=Json.stringify(Json.map("reference",reference,"source","SIMULATED"));
  event.requestId=request.requestId;event.simulationTime=cloud.football.service.support.SystemTime.now(s);
  event.recordedAt=System.currentTimeMillis();repo.save(event);
 }
 private String receiptId(String actor,String scenario,String command,String key){
  return Passwords.digest(actor+"|"+scenario+"|"+command+"|"+key);
 }
 private String requestHash(ApiRequest request){
  return Passwords.digest(request.method+"|"+request.path+"|"+Json.canonical(Json.body(request)));
 }
 private CommandReceipt existing(ApiRequest request,Scenario s,Actor actor,JsonNode body,String command){
  String key=Requests.text(body,"idempotencyKey");if(key.length()>80)throw invalid("幂等键过长");
  CommandReceipt receipt=repo.receipt(receiptId(actor.id,s.id,command,key));
  if(receipt!=null&&!receipt.requestHash.equals(requestHash(request)))
   throw new DomainException("IDEMPOTENCY_CONFLICT","相同幂等键对应不同请求");
  return receipt;
 }
 private void saveReceipt(ApiRequest request,Scenario s,Actor actor,JsonNode body,String command,ApiResponse result){
  CommandReceipt receipt=new CommandReceipt();receipt.actorId=actor.id;receipt.scenarioId=s.id;
  receipt.commandType=command;receipt.idempotencyKey=Requests.text(body,"idempotencyKey");
  receipt.id=receiptId(actor.id,s.id,command,receipt.idempotencyKey);
  receipt.requestHash=requestHash(request);receipt.responseJson=result.json;
  receipt.responseStatus=result.status;receipt.recordedAt=System.currentTimeMillis();repo.save(receipt);
 }
}
