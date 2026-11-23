package cloud.football.service.agent;

import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.domain.identity.Passwords;
import cloud.football.persistence.agent.*;
import cloud.football.persistence.personal.*;
import cloud.football.persistence.simulation.*;
import cloud.football.service.identity.IdentityServiceBean;
import cloud.football.service.simulation.*;
import cloud.football.service.support.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import javax.ejb.*;
import java.math.*;
import java.util.*;

/** Short transactions. Opposing contexts and pending confirmations never expose private policies. */
@Stateless public class BuyNegotiationStore {
 @EJB private AgentRepository repo;
 @EJB private LineupSaveRepository saves;
 @EJB private SimulationRepository simulation;
 @EJB private SimulationAccess access;
 @EJB private TransferServiceBean transfers;
 @EJB private AgentTradeTools trade;
 @EJB private IdentityServiceBean identity;
 @EJB private cloud.football.service.game.GameServiceBean game;
 static JsonNode parse(String value){return value==null?Json.MAPPER.createObjectNode():AgentModelGateway.parse(value);}
 static ObjectNode obj(Object value){return BuyNegotiationPolicy.obj(value);}
 static String hash(Object value){return Passwords.digest(Json.stringify(value));}
 private LineupSave save(String id,Actor actor){Requests.authenticated(actor);LineupSave s=saves.find(id);if(s==null||!actor.id.equals(s.ownerId))throw new DomainException("NOT_FOUND","存档不存在");if(s.archived)throw new DomainException("FORBIDDEN","已归档存档不能继续谈判");Scenario scenario=access.scenario(s.scenarioId,actor,true);access.manager(scenario,s.clubId,actor);return s;}
 private BuyNegotiation owned(String id,Actor actor,String token){
  identity.requireSession(token,actor.id);BuyNegotiation probe=repo.negotiation(id,false);if(probe==null||!actor.id.equals(probe.ownerId))throw new DomainException("NOT_FOUND","谈判不存在");
  LineupSave s=save(probe.lineupId,actor);if(!s.scenarioId.equals(probe.scenarioId)||!s.clubId.equals(probe.clubId))throw new DomainException("FORBIDDEN","谈判不属于当前存档");
  BuyNegotiation n=repo.negotiation(id,true);identity.requireSession(token,actor.id);return n;
 }
 private AgentSettings settings(Actor actor){AgentSettings s=repo.settings(actor.id);if(s==null||s.encryptedKey==null)throw new DomainException("AGENT_CONFIG_REQUIRED","请先在交易 Agent 的模型设置中保存模型连接");return s;}
 private AgentRun run(BuyNegotiation n){AgentRun r=new AgentRun();r.id=n.sourceRunId==null?n.id:n.sourceRunId;r.ownerId=n.ownerId;r.lineupId=n.lineupId;r.scenarioId=n.scenarioId;r.clubId=n.clubId;r.requirementsJson=n.limitsJson;return r;}
 private ApiRequest request(BuyNegotiation n,String method,String path,JsonNode body){ApiRequest r=new ApiRequest();r.method=method;r.path=path;r.requestId="negotiation-"+UUID.randomUUID();r.body=body==null?null:body.toString();r.query.put("actingClub",n.clubId);return r;}
 private JsonNode call(BuyNegotiation n,Actor actor,String method,String path,JsonNode body,NegotiatedResponse response){ApiResponse r=response==null?transfers.handle(request(n,method,path,body),actor):transfers.handleNegotiated(request(n,method,path,body),actor,response);return AgentModelGateway.parse(r.json).path("data");}
 private JsonNode offer(BuyNegotiation n,Actor actor){return call(n,actor,"GET","/offers/"+n.offerId,null,null);}
 private void append(BuyNegotiation n,String role,String text){ArrayNode a=n.dialogueJson==null?Json.MAPPER.createArrayNode():(ArrayNode)parse(n.dialogueJson);if(a.size()>=120)throw new DomainException("NEGOTIATION_LIMIT","当前谈判记录已达上限，请保留记录并结束本次谈判");a.addObject().put("role",role).put("text",text).put("at",System.currentTimeMillis());n.dialogueJson=a.toString();n.updatedAt=System.currentTimeMillis();}
 private void appendDecision(BuyNegotiation n,String role,String text,JsonNode reason){append(n,role,text);if(reason!=null){ArrayNode dialogue=(ArrayNode)parse(n.dialogueJson);((ObjectNode)dialogue.get(dialogue.size()-1)).set("aiReason",reason);n.dialogueJson=dialogue.toString();}}
 private void feedback(BuyNegotiation n,String text){JsonNode entries=parse(n.dialogueJson);if(entries.size()>0){JsonNode last=entries.path(entries.size()-1);if("assistant".equals(last.path("role").asText())&&text.equals(last.path("text").asText()))return;}append(n,"assistant",text);}
 private void clearWork(BuyNegotiation n){n.leaseId=null;n.leaseUntil=0;n.errorMessage=null;}
 private void invalidate(BuyNegotiation n){clearWork(n);n.approvalId=null;n.approvalHash=null;n.approvalUntil=0;}
 public Object start(Actor actor,String token,JsonNode body){identity.requireSession(token,actor.id);save(Requests.text(body,"lineupId"),actor);Object result=create(actor,body,null);identity.requireSession(token,actor.id);return result;}
 private boolean sameScope(BuyNegotiation n,AgentRun r){return n!=null&&r.ownerId.equals(n.ownerId)&&r.lineupId.equals(n.lineupId)&&r.scenarioId.equals(n.scenarioId)&&r.clubId.equals(n.clubId);}
 private BuyNegotiation forRun(AgentRun r){
  BuyNegotiation direct=repo.negotiationForRun(r.id);if(direct!=null){if(!sameScope(direct,r))throw new DomainException("FORBIDDEN","谈判不属于当前任务");return direct;}
  for(AgentStep s:repo.steps(r.id))if("buy_negotiation_link".equals(s.toolName)&&"SUCCEEDED".equals(s.status)){BuyNegotiation n=repo.negotiation(parse(s.resultJson).path("negotiationId").asText(),false);if(sameScope(n,r))return n;}
  return null;
 }
 public boolean hasForRun(AgentRun r){return forRun(r)!=null;}
 public Object reviewForAgent(AgentRun r,Actor actor,String offerId){reconnect(r,actor,obj(Json.map("offerId",offerId)));BuyNegotiation n=forRun(r);return n!=null&&offerId.equals(n.offerId)?view(n,actor):null;}
 /** Reuse only an owned, same-save, explicitly selected target. Never replace its terms or source conversation. */
 public boolean reconnect(AgentRun r,Actor actor,JsonNode args){
  if(forRun(r)!=null)return false;
  if(r.requirementsJson==null||r.requirementsSequence!=r.lastUserSequence)return false;
  JsonNode m=parse(r.requirementsJson);if(m.path("unresolved").size()!=0||!"BUY".equals(m.path("operation").asText())||m.path("allowedPlayerIds").size()!=1)return false;
  String player=m.path("allowedPlayerIds").get(0).asText();if(args!=null&&args.hasNonNull("playerId")&&!player.equals(args.path("playerId").asText()))return false;String offer=args==null?"":args.path("offerId").asText();
  save(r.lineupId,actor);if(!actor.id.equals(r.ownerId))throw new DomainException("FORBIDDEN","任务不属于当前账户");
  for(BuyNegotiation n:repo.negotiations(actor.id,r.lineupId))if(sameScope(n,r)&&player.equals(n.playerId)&&(offer.isEmpty()||offer.equals(n.offerId))&&!Arrays.asList("COMPLETED","CANCELLED","REJECTED").contains(n.status)){
   AgentStep link=new AgentStep();link.id=UUID.randomUUID().toString();link.runId=r.id;link.sequenceNumber=r.nextSequence++;link.toolName="buy_negotiation_link";link.status="SUCCEEDED";link.argumentsJson="{}";link.resultJson=obj(Json.map("negotiationId",n.id)).toString();link.createdAt=System.currentTimeMillis();repo.save(link);repo.flush();return true;
  }return false;
 }
 public Object forwardFromAgent(AgentRun r,Actor actor,JsonNode args){
  boolean reconnected=reconnect(r,actor,args);BuyNegotiation probe=forRun(r);
  if(reconnected)return view(probe,actor);
  if(probe!=null&&args.hasNonNull("offerId")&&!probe.offerId.equals(args.path("offerId").asText()))throw new DomainException("FORBIDDEN","不能使用这笔谈判操作其他报价");
  if(probe!=null&&java.util.Arrays.asList("cancel","withdraw").contains(args.path("operation").asText())){save(probe.lineupId,actor);BuyNegotiation n=repo.negotiation(probe.id,true);if(!java.util.Arrays.asList("COMPLETED","CANCELLED","REJECTED").contains(n.status)){JsonNode current=offer(n,actor);ObjectNode b=obj(Json.map("actingClub",n.clubId,"expectedVersion",current.path("version").asLong(),"idempotencyKey",n.id+"-cancel","reason","用户通过交易 Agent 取消谈判"));call(n,actor,"POST","/offers/"+n.offerId+"/cancel",b,new NegotiatedResponse("REJECTED"));invalidate(n);n.status="CANCELLED";}return view(n,actor);}
  if(probe!=null&&!r.id.equals(probe.sourceRunId))return view(probe,actor);
  Object value=startFromAgent(r,actor);BuyNegotiation n=forRun(r);if(n!=null&&!java.util.Arrays.asList("COMPLETED","CANCELLED","REJECTED","WAITING_CONFIRMATION").contains(n.status)){clearWork(n);n.control="AGENT";n.status="ACTIVE";repo.flush();return view(n,actor);}return value;
 }
 public Object startFromAgent(AgentRun r,Actor actor){
  JsonNode m=AgentMandate.ready(r);if(!"BUY".equals(m.path("operation").asText())||m.path("allowedPlayerIds").size()!=1)throw BuyNegotiationPolicy.bad("买入谈判首版须先选定一名球员");
  BuyNegotiation existing=forRun(r);
  if(existing!=null&&!Arrays.asList("COMPLETED","CANCELLED","REJECTED").contains(existing.status)){
   if(!existing.playerId.equals(m.path("allowedPlayerIds").get(0).asText()))throw BuyNegotiationPolicy.bad("请先取消当前谈判，再为新球员开始谈判");
   JsonNode next=BuyNegotiationPolicy.limits(m,existing.playerId);if(!next.equals(parse(existing.limitsJson)))revise(existing,actor,next);return view(existing,actor);
  }
  ObjectNode b=m.deepCopy();b.put("lineupId",r.lineupId).put("playerId",m.path("allowedPlayerIds").get(0).asText()).put("control","AGENT").put("clientId",UUID.nameUUIDFromBytes((r.id+"|"+r.lastUserSequence).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString());return create(actor,b,r.id);
 }
 private Object create(Actor actor,JsonNode body,String source){
  String attitude=BuyNegotiationAttitude.require(body.path("attitude").asText(BuyNegotiationAttitude.DEFAULT));
  String client=Requests.text(body,"clientId");if(!client.matches("[A-Za-z0-9-]{10,50}"))throw BuyNegotiationPolicy.bad("请求编号无效");String id="neg-"+client;
  BuyNegotiation old=repo.negotiation(id,true);if(old!=null){if(!actor.id.equals(old.ownerId)||!hash(body).equals(old.requestHash))throw new DomainException("IDEMPOTENCY_CONFLICT","请求编号已用于其他方案");return view(old,actor);}
  LineupSave save=save(Requests.text(body,"lineupId"),actor);settings(actor);String player=Requests.text(body,"playerId");Scenario scenario=access.scenario(save.scenarioId,actor,true);SimulationPlayer p=access.player(scenario,player);Registration reg=simulation.registration(player);
  if(reg==null||reg.owningClub==null||save.clubId.equals(reg.owningClub)||reg.activeLoanId!=null||reg.reservedOfferId!=null)throw new DomainException("PLAYER_RESERVED","目标不属于可买入的外队球员，或正在被其他交易占用");
  ObjectNode limits=BuyNegotiationPolicy.limits(body,player);BuyNegotiation n=new BuyNegotiation();n.id=id;n.ownerId=actor.id;n.lineupId=save.lineupId;n.scenarioId=save.scenarioId;n.clubId=save.clubId;n.playerId=player;n.sourceRunId=source;n.requestHash=hash(body);n.status="ACTIVE";n.stage="CLUB";n.control="AGENT".equals(body.path("control").asText())?"AGENT":"HUMAN";n.limitsJson=limits.toString();n.createdAt=n.updatedAt=System.currentTimeMillis();n.requestsJson="[]";
  // The valuation endpoint is player scoped; never use a page/default player as an anchor.
  ApiRequest vr=request(n,"GET","/scenarios/"+n.scenarioId+"/valuation",null);vr.query.put("playerId",player);JsonNode valuation=AgentModelGateway.parse(transfers.handle(vr,actor).json).path("data");BigDecimal value=new BigDecimal(valuation.path("amount").asText());
  int count=0,known=0;BigDecimal sum=BigDecimal.ZERO,overall=rating(p);for(SimulationPlayer mate:simulation.players(n.scenarioId)){Registration registration=simulation.registration(mate.id);if(reg.owningClub.equals(registration==null?null:registration.playingClub)){count++;BigDecimal rating=rating(mate);if(rating!=null){known++;sum=sum.add(rating);}}}
  BigDecimal relative=overall!=null&&known>0?overall.subtract(sum.divide(BigDecimal.valueOf(known),4,RoundingMode.HALF_UP)):null;SimulationClub club=simulation.club(reg.owningClub);n.policyJson=BuyNegotiationPolicy.policy(value,club==null||club.personality==null?"PRAGMATIC":club.personality,count,relative).put("attitude",attitude).toString();
  BigDecimal feeCap=BuyNegotiationDialogue.feeCap(limits,BuyNegotiationPolicy.money(limits,"maxCashCommitment"));
  BigDecimal initial=value.multiply(new BigDecimal("0.85")).min(feeCap.multiply(new BigDecimal("0.85"))).max(new BigDecimal("0.01"));
  ObjectNode terms=obj(Json.map("actingClub",n.clubId,"playerId",player,"fromClub",reg.owningClub,"toClub",n.clubId,"type","PERMANENT","fee",BuyNegotiationPolicy.amount(initial),"expiresAt",java.time.Instant.ofEpochMilli(System.currentTimeMillis()+86400000L).toString(),"idempotencyKey",id));
  JsonNode created=call(n,actor,"POST","/scenarios/"+n.scenarioId+"/offers",terms,null);n.offerId=created.path("id").asText();OfferTerms stored=simulation.terms(n.offerId);stored.engineConfigJson=Json.stringify(Json.map("ruleVersion",BuyNegotiationPolicy.VERSION,"source","SIMULATED","maxClubRounds",BuyNegotiationPolicy.CLUB_LIMIT,"maxContractRounds",BuyNegotiationPolicy.PLAYER_LIMIT,"automaticPayments",false));
  n.proposalJson="{}";n.counterJson="{}";append(n,"system","已为 "+p.displayName+" 开始买入谈判。俱乐部和个人合同分阶段协商，成交前由你确认。");repo.save(n);repo.flush();return view(n,actor);
 }
 private BigDecimal rating(SimulationPlayer p){Scenario s=simulation.scenario(p.scenarioId,false);if(s.gameSnapshotId==null)return null;return "GAME".equals(p.originType)?game.approvedAttribute(s.gameSnapshotId,p.subjectRef,"overallrating"):"REAL".equals(p.originType)?game.approvedAttributeForReal(s.gameSnapshotId,p.subjectRef,s.identityMappingVersion,"overallrating"):null;}
 public Object currentForRun(AgentRun r,Actor actor){BuyNegotiation n=forRun(r);if(n==null)return null;ObjectNode result=obj(summary(n));result.set("limits",parse(n.limitsJson));if("PAUSED".equals(n.control))result.put("pauseReason",pauseReason(n,actor));return result;}
 public String continuationMessage(AgentRun r,Actor actor){BuyNegotiation n=forRun(r);String reason="PAUSED".equals(n.control)?pauseReason(n,actor):null;return "已接续这名球员原有的买入谈判，报价、预算和合同条件保持原值。"+(reason==null?"请打开谈判查看进度、调整条件或交给交易 Agent；尚未成交。":reason); }
 public void controlFromAgent(AgentRun r,Actor actor,String action){BuyNegotiation probe=forRun(r);if(probe==null||"COMPLETED".equals(probe.status))return;save(probe.lineupId,actor);BuyNegotiation n=repo.negotiation(probe.id,true);clearWork(n);n.control="takeover".equals(action)?"HUMAN":"resume".equals(action)?"AGENT":"PAUSED";if("ERROR".equals(n.status))n.status="ACTIVE";}
 public Object list(Actor actor,String token,String lineup){identity.requireSession(token,actor.id);save(lineup,actor);List<Object> out=new ArrayList<Object>();for(BuyNegotiation n:repo.negotiations(actor.id,lineup))out.add(summary(n));return out;}
 public Object read(String id,Actor actor,String token){return view(owned(id,actor,token),actor);}
 private JsonNode currentCounter(BuyNegotiation n,JsonNode offer){return BuyNegotiationDialogue.counter(n.stage,parse(n.counterJson),parse(n.policyJson),offer,parse(n.limitsJson));}
 private BigDecimal available(BuyNegotiation n){FinanceAccount f=simulation.finance(n.clubId,false);return f.cashBalance.subtract(f.reservedObligations).max(BigDecimal.ZERO);}
 private String pauseReason(BuyNegotiation n,Actor actor){JsonNode o=offer(n,actor);return BuyNegotiationDialogue.pauseReason(n.stage,parse(n.limitsJson),currentCounter(n,o),o,available(n));}
 private Object summary(BuyNegotiation n){SimulationPlayer p=simulation.player(n.playerId);return Json.map("id",n.id,"lineupId",n.lineupId,"playerName",p==null?n.playerId:p.displayName,"status",n.status,"stage",n.stage,"control",n.control,"attitude",BuyNegotiationAttitude.current(parse(n.policyJson)),"version",n.version);}
 public Object view(BuyNegotiation n,Actor actor){
  ObjectNode v=obj(summary(n));v.put("kind","BUY_NEGOTIATION").put("offerId",n.offerId).put("busy",n.leaseId!=null&&n.leaseUntil>System.currentTimeMillis());v.set("limits",parse(n.limitsJson));v.set("dialogue",n.dialogueJson==null?Json.MAPPER.createArrayNode():parse(n.dialogueJson));v.set("counter",parse(n.counterJson));v.set("lastProposal",parse(n.proposalJson));v.set("offer",offer(n,actor));v.put("clubRounds",n.clubRounds).put("playerRounds",n.playerRounds).put("clubRoundLimit",BuyNegotiationPolicy.CLUB_LIMIT).put("playerRoundLimit",BuyNegotiationPolicy.PLAYER_LIMIT);boolean pending=false;String lastClient=null;for(JsonNode entry:parse(n.requestsJson)){lastClient=entry.path("id").asText();if("PENDING".equals(entry.path("status").asText()))pending=true;}v.put("pendingInput",pending).put("lastClientMessageId",lastClient);v.put("error",n.errorMessage);v.set("systemTime",obj(SystemTime.facts(null)));
  v.set("counter",currentCounter(n,v.path("offer")));if("PAUSED".equals(n.control)&&n.errorMessage==null)v.put("pauseReason",pauseReason(n,actor));else if("PAUSED".equals(n.control))v.put("pauseReason",n.errorMessage);
  for(JsonNode row:v.path("dialogue")) {
   if(!row.isObject() || "human".equals(row.path("role").asText()))continue;
   if(row.hasNonNull("text"))((ObjectNode)row).put("text",cloud.football.service.support.CoachLanguage.display(row.get("text").asText()));
   if(row.path("aiReason").hasNonNull("summary"))((ObjectNode)row.get("aiReason")).put("summary",
       cloud.football.service.support.CoachLanguage.display(row.path("aiReason").get("summary").asText()));
  }
  ObjectNode assessment=RecruitmentAssessment.evaluate(v,parse(n.policyJson).path("valuationGBP"));
  v.set("assessment",assessment);
  if("WAITING_CONFIRMATION".equals(n.status)||"COMPLETED".equals(n.status))v.set("recruitment_memo",assessment.deepCopy());
  if(n.approvalId!=null&&"WAITING_CONFIRMATION".equals(n.status)){ObjectNode snap=trade.snapshot(run(n),actor,"settle",n.offerId);v.set("approval",obj(Json.map("id",n.approvalId,"expiresAt",n.approvalUntil,"stale",!hash(snap).equals(n.approvalHash))));}return v;
 }
 private void version(BuyNegotiation n,JsonNode b){if(Requests.version(b)!=n.version)throw new DomainException("VERSION_CONFLICT","谈判已被其他页面更新，请刷新后操作");}
 public Object command(String id,Actor actor,String token,String action,JsonNode b){
  BuyNegotiation n=owned(id,actor,token);
  if("confirm".equals(action))return confirm(n,actor,b);
  if("COMPLETED".equals(n.status))return view(n,actor);
  if("messages".equals(action)&&b.hasNonNull("clientId"))for(JsonNode entry:parse(n.requestsJson))if(b.path("clientId").asText().equals(entry.path("id").asText())){if(!hash(b.path("text").asText()).equals(entry.path("hash").asText()))throw new DomainException("IDEMPOTENCY_CONFLICT","消息编号已用于不同内容");return view(n,actor);}
  if(!("conditions".equals(action)&&b.has("baseLimits")&&b.path("baseLimits").equals(parse(n.limitsJson))))version(n,b);
  if("attitude".equals(action)){String next=BuyNegotiationAttitude.require(Requests.text(b,"attitude"));ObjectNode policy=(ObjectNode)parse(n.policyJson);if(next.equals(BuyNegotiationAttitude.current(policy)))return view(n,actor);policy.put("attitude",next);n.policyJson=policy.toString();n.leaseId=null;n.leaseUntil=0;n.updatedAt=System.currentTimeMillis();}
  else if("review".equals(action)){if(!"READY_TO_SETTLE".equals(offer(n,actor).path("status").asText()))throw new DomainException("VERSION_CONFLICT","尚未取得完整同意");prepareApproval(n,actor);}
  else if("control".equals(action)){String control=Requests.text(b,"control");if(!Arrays.asList("HUMAN","AGENT","PAUSED").contains(control))throw BuyNegotiationPolicy.bad("控制方式无效");if(control.equals(n.control)&&!"ERROR".equals(n.status))return view(n,actor);clearWork(n);n.control=control;if(!Arrays.asList("WAITING_CONFIRMATION","REJECTED","CANCELLED").contains(n.status))n.status="ACTIVE";String blocked="AGENT".equals(control)&&"ACTIVE".equals(n.status)?pauseReason(n,actor):null;if(blocked!=null){n.control="PAUSED";n.errorMessage=blocked;feedback(n,blocked);}else append(n,"system","HUMAN".equals(control)?"你已接管这笔谈判。":"AGENT".equals(control)?"交易 Agent 已接手，正在当前授权范围内协商。":"谈判已暂停，原条件与进度保留。");}
  else if("messages".equals(action)){
   if(!"HUMAN".equals(n.control)||Arrays.asList("REJECTED","CANCELLED").contains(n.status))throw new DomainException("VERSION_CONFLICT","请先接管有效谈判");
   String text=Requests.text(b,"text"),client=Requests.text(b,"clientId");if(text.length()>1000||!client.matches("[A-Za-z0-9-]{10,50}"))throw BuyNegotiationPolicy.bad("消息过长或编号无效");
   ArrayNode requests=(ArrayNode)parse(n.requestsJson);for(JsonNode entry:requests)if(client.equals(entry.path("id").asText())){if(!hash(text).equals(entry.path("hash").asText()))throw new DomainException("IDEMPOTENCY_CONFLICT","同一消息编号不能用于不同内容");return view(n,actor);}
   if(requests.size()>=80)throw new DomainException("NEGOTIATION_LIMIT","消息数已达上限");requests.addObject().put("id",client).put("hash",hash(text)).put("text",text).put("stage",n.stage).put("status","PENDING");n.requestsJson=requests.toString();invalidate(n);n.status="ACTIVE";append(n,"human",text);
  }else if("conditions".equals(action)){if(Arrays.asList("CANCELLED","REJECTED").contains(n.status))throw new DomainException("VERSION_CONFLICT","该谈判已经结束");revise(n,actor,BuyNegotiationPolicy.limits(b.path("limits"),n.playerId));}
  else if("cancel".equals(action)){invalidate(n);JsonNode current=offer(n,actor);ObjectNode args=obj(Json.map("actingClub",n.clubId,"expectedVersion",current.path("version").asLong(),"idempotencyKey",n.id+"-cancel","reason","用户取消买入谈判"));call(n,actor,"POST","/offers/"+n.offerId+"/cancel",args,new NegotiatedResponse("REJECTED"));n.status="CANCELLED";append(n,"system","本次谈判已取消，没有成交。");}
  else throw new DomainException("NOT_FOUND","谈判操作不存在");repo.flush();return view(n,actor);
 }
 private void revise(BuyNegotiation n,Actor actor,JsonNode next){
  if(next.equals(parse(n.limitsJson)))return;invalidate(n);JsonNode current=offer(n,actor);ObjectNode body=obj(Json.map("actingClub",n.clubId,"expectedVersion",current.path("version").asLong(),"idempotencyKey",n.id+"-revise-"+n.version,"type","PERMANENT","fee",current.path("fee").asText(),"expiresAt",current.path("expiresAt").asText(),"upfrontAmount",current.path("terms").path("upfrontAmount").asText(),"installments",current.path("terms").path("installments")));
  call(n,actor,"PUT","/offers/"+n.offerId,body,new NegotiatedResponse("COUNTERED"));n.limitsJson=next.toString();n.stage="CLUB";n.status="ACTIVE";n.counterJson="{}";ArrayNode requests=(ArrayNode)parse(n.requestsJson);for(JsonNode entry:requests)if("PENDING".equals(entry.path("status").asText()))((ObjectNode)entry).put("status","SUPERSEDED");n.requestsJson=requests.toString();append(n,"system","谈判条件已更新，原同意与确认失效；保留报价和已使用轮次，重新核对方案。");
 }
 public static class Work {public String id,lease,control,stage,text,settingsFingerprint,attitude;public int rounds;public BigDecimal availableCash;public AgentSettings settings;public ObjectNode buyer,opponent;public JsonNode limits,counter,policy,question,buyerReason,opponentReason;}
 public Work claim(String id,Actor actor,String token){
  BuyNegotiation n=owned(id,actor,token);if(!"ACTIVE".equals(n.status)||"PAUSED".equals(n.control)||n.leaseId!=null&&n.leaseUntil>System.currentTimeMillis())return null;
  String pending=null,latest=null;if("HUMAN".equals(n.control)){StringBuilder batch=new StringBuilder();for(JsonNode entry:parse(n.requestsJson))if("PENDING".equals(entry.path("status").asText())){if(batch.length()>0)batch.append("\n");latest=entry.path("text").asText();batch.append(latest);}if(batch.length()>0)pending=batch.toString();}if("HUMAN".equals(n.control)&&pending==null)return null;
  Work w=new Work();w.id=id;w.lease=UUID.randomUUID().toString();w.control=n.control;w.stage="READY".equals(n.stage)?"PLAYER":n.stage;w.text=pending;w.rounds="CLUB".equals(n.stage)?n.clubRounds:n.playerRounds;w.settings=settings(actor);w.settingsFingerprint=AgentProviders.fingerprint(w.settings);w.limits=parse(n.limitsJson);w.counter=parse(n.counterJson);w.policy=parse(n.policyJson);w.attitude=BuyNegotiationAttitude.current(w.policy);
  JsonNode offer=offer(n,actor);w.counter=currentCounter(n,offer);w.availableCash=available(n);SimulationPlayer player=simulation.player(n.playerId);ObjectNode common=obj(Json.map("stage",w.stage,"player",Json.map("name",player.displayName),"offer",publicOffer(offer),"publicCounter",w.counter,"roundsUsed",w.rounds,"roundLimit","CLUB".equals(n.stage)?BuyNegotiationPolicy.CLUB_LIMIT:BuyNegotiationPolicy.PLAYER_LIMIT,"systemTime",SystemTime.facts(null),"referenceValuationGBP",w.policy.path("valuationGBP").asText()));common.set("publicDialogue",BuyNegotiationDialogue.publicHistory(parse(n.dialogueJson)));
  common.put("historyIsNotCurrentConsent",true);common.put("mustObtainFreshClubConsent","CLUB".equals(w.stage)&&"DRAFT".equals(offer.path("status").asText())&&n.clubRounds>0);
  w.buyer=common.deepCopy();w.buyer.set("currentContractTerms",BuyNegotiationPolicy.contract(w.limits,BigDecimal.ZERO));if("AGENT".equals(n.control)){w.buyer.set("privateBuyerLimits",w.limits);w.buyer.set("privateUserInstructions",BuyNegotiationDialogue.recentUsers(parse(n.requestsJson)));}else w.buyer.put("userMessage",pending);
  if("HUMAN".equals(n.control)){w.buyer.set("recentUserMessages",BuyNegotiationDialogue.recentUsers(parse(n.requestsJson)));w.buyer.set("recentUserDialogue",BuyNegotiationDialogue.userHistory(parse(n.dialogueJson)));w.buyer.put("latestUserMessage",latest);}else w.buyer.put("privateAvailableCashGBP",BuyNegotiationPolicy.amount(w.availableCash));
  w.opponent=common.deepCopy();w.opponent.put("attitude",w.attitude);w.opponent.set("privateOpponentPolicy",w.policy);if("HUMAN".equals(n.control))w.opponent.put("publicUserMessage",pending);n.leaseId=w.lease;n.leaseUntil=System.currentTimeMillis()+240000;n.settingsFingerprint=w.settingsFingerprint;repo.flush();return w;
 }
 static ObjectNode publicOffer(JsonNode offer){ObjectNode out=Json.MAPPER.createObjectNode();for(String k:new String[]{"fee","type","status","expiresAt"})out.set(k,offer.path(k));ObjectNode terms=out.putObject("terms");for(String k:new String[]{"upfrontAmount","installments","annualSalary","contractYears","squadRole","signingFee","agentFee"})terms.set(k,offer.path("terms").path(k));return out;}
 public void requireActive(Work w,Actor actor,String token){BuyNegotiation n=owned(w.id,actor,token);if(!w.lease.equals(n.leaseId)||n.leaseUntil<System.currentTimeMillis()||!"ACTIVE".equals(n.status)||!w.control.equals(n.control))throw new DomainException("VERSION_CONFLICT","控制权、消息或本轮执行期限已改变，旧模型请求不能继续");if(!w.settingsFingerprint.equals(AgentProviders.fingerprint(settings(actor))))throw new DomainException("VERSION_CONFLICT","模型连接已经变化，请重新核对后继续");}
 public Object finish(Work w,Actor actor,String token,JsonNode proposed,JsonNode decision,boolean stop){
  BuyNegotiation n=owned(w.id,actor,token);if(!w.lease.equals(n.leaseId)||!"ACTIVE".equals(n.status)||!w.control.equals(n.control))return view(n,actor);
  if(n.leaseUntil<System.currentTimeMillis())throw new DomainException("VERSION_CONFLICT","本轮模型请求已超过有效执行期限，请保留条件后继续");
  if(!w.settingsFingerprint.equals(AgentProviders.fingerprint(settings(actor))))throw new DomainException("VERSION_CONFLICT","模型连接已修改，请重新继续谈判");
  if(stop){clearWork(n);n.control="PAUSED";String reason=pauseReason(n,actor);n.errorMessage="HUMAN".equals(w.control)?"已按你的要求暂停谈判，原条件、报价和进度保留，尚未成交。":reason==null?"交易 Agent 本轮没有提出可执行方案，已暂停；原条件和报价保留。可手动接管或核对条件后继续，尚未成交。":reason;if(w.buyerReason!=null)appendDecision(n,"assistant",n.errorMessage,w.buyerReason);else feedback(n,n.errorMessage);markRequest(n);repo.flush();return view(n,actor);}
  ObjectNode validated=BuyNegotiationPolicy.response(decision,n.stage,proposed,parse(n.policyJson),parse(n.counterJson),w.rounds+1);String action=validated.path("action").asText();
  if(proposed!=null){
   JsonNode checked=BuyNegotiationPolicy.proposal(proposed,n.stage,parse(n.limitsJson));JsonNode current=offer(n,actor);ObjectNode b=checked.deepCopy();b.put("actingClub",n.clubId).put("expectedVersion",current.path("version").asLong()).put("idempotencyKey",n.id+"-round-"+n.stage+"-"+w.rounds+"-"+n.version);
   if("CLUB".equals(n.stage)){FinanceAccount f=simulation.finance(n.clubId,true);BigDecimal fees=BuyNegotiationPolicy.money(parse(n.limitsJson),"signingFee").add(BuyNegotiationPolicy.money(parse(n.limitsJson),"agentFee"));TradeMath.affordable(f.cashBalance,f.reservedObligations,BuyNegotiationPolicy.money(checked,"fee").add(fees),BigDecimal.ZERO);}
   String response="ACCEPT".equals(action)?"ACCEPTED":"REJECT".equals(action)?"REJECTED":"COUNTERED";call(n,actor,"POST","/offers/"+n.offerId+("CLUB".equals(n.stage)?"/negotiate":"/contract"),b,new NegotiatedResponse(response));
   n.proposalJson=checked.toString();appendDecision(n,"buyer","CLUB".equals(n.stage)?"我方正式提案：转会费 £"+checked.path("fee").asText()+"，首付 £"+checked.path("upfrontAmount").asText()+"。":"我方正式提案：完整年薪 £"+checked.path("annualSalary").asText()+"。",w.buyerReason!=null?w.buyerReason:"HUMAN".equals(w.control)?BuyNegotiationReasons.human(w):null);if("CLUB".equals(n.stage))n.clubRounds++;else n.playerRounds++;
  }
  appendDecision(n,"CLUB".equals(n.stage)?"club":"player","ANSWER".equals(action)?BuyNegotiationDialogue.answer(n.stage,w.question,w.counter,offer(n,actor),validated.path("reason").asText()):BuyNegotiationPolicy.reply(validated,n.stage,proposed),w.opponentReason);if("COUNTER".equals(action))n.counterJson=validated.path("terms").toString();else if(!"ANSWER".equals(action))n.counterJson="{}";if("COUNTER".equals(action)){ObjectNode policy=(ObjectNode)parse(n.policyJson);policy.put("CLUB".equals(n.stage)?"lastPublicClubAskGBP":"lastPublicSalaryAskGBP",validated.path("terms").path("CLUB".equals(n.stage)?"fee":"annualSalary").asText());n.policyJson=policy.toString();}clearWork(n);markRequest(n);
  if("REJECT".equals(action))n.status="REJECTED";
  if("ACCEPT".equals(action)){if("CLUB".equals(n.stage)){n.stage="PLAYER";n.proposalJson="{}";}else prepareApproval(n,actor);}
  if("ANSWER".equals(action)&&"READY_TO_SETTLE".equals(offer(n,actor).path("status").asText()))prepareApproval(n,actor);
  repo.flush();return view(n,actor);
 }
 private void prepareApproval(BuyNegotiation n,Actor actor){n.stage="READY";n.status="WAITING_CONFIRMATION";repo.flush();ObjectNode snapshot=trade.snapshot(run(n),actor,"settle",n.offerId);if(snapshot.has("executionBlocker"))throw new DomainException("INSUFFICIENT_BUDGET","当前资金或球员状态不允许成交，请调整后重新核对");n.approvalId=UUID.randomUUID().toString();n.approvalUntil=Math.min(System.currentTimeMillis()+900000,simulation.offer(n.offerId).expiresAt);n.approvalHash=hash(snapshot);}
 private void markRequest(BuyNegotiation n){ArrayNode requests=(ArrayNode)parse(n.requestsJson);for(JsonNode entry:requests)if("PENDING".equals(entry.path("status").asText()))((ObjectNode)entry).put("status","DONE");n.requestsJson=requests.toString();}
 public void proposalBlocked(Work w,Actor actor,String token,JsonNode proposed,String hint){BuyNegotiation n=owned(w.id,actor,token);if(!w.lease.equals(n.leaseId))return;clearWork(n);n.status="ACTIVE";markRequest(n);append(n,"assistant",BuyNegotiationDialogue.rejectedProposal(proposed,w.stage,w.limits,w.availableCash,hint));repo.flush();}
 public void failed(Work w,Actor actor,String token,String hint){BuyNegotiation n=owned(w.id,actor,token);if(!w.lease.equals(n.leaseId))return;clearWork(n);n.status="ERROR";n.errorMessage=AgentModelGateway.clip(hint,450);n.updatedAt=System.currentTimeMillis();}
 private Object confirm(BuyNegotiation n,Actor actor,JsonNode body){
  String approval=Requests.text(body,"approvalId");if("COMPLETED".equals(n.status)&&approval.equals(n.approvalId))return view(n,actor);
  version(n,body);if(!"WAITING_CONFIRMATION".equals(n.status)||!approval.equals(n.approvalId)||n.approvalUntil<System.currentTimeMillis())throw new DomainException("VERSION_CONFLICT","确认已失效，请重新核对当前方案");
  ObjectNode snapshot=trade.snapshot(run(n),actor,"settle",n.offerId);if(!hash(snapshot).equals(n.approvalHash)||snapshot.has("executionBlocker"))throw new DomainException("VERSION_CONFLICT","资金、条款或球员状态已变化，旧确认不能成交");
  ObjectNode b=snapshot.path("command").deepCopy();b.put("idempotencyKey","neg-settle-"+Passwords.digest(n.id+"|"+approval));call(n,actor,"POST","/offers/"+n.offerId+"/settle",b,new NegotiatedResponse("SETTLE"));n.status="COMPLETED";clearWork(n);append(n,"system","已按你确认的完整方案成交，资金、合同与名单已更新。");repo.flush();return view(n,actor);
 }
}
