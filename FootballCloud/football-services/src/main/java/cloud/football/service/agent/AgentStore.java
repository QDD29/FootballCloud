package cloud.football.service.agent;

import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.domain.identity.Passwords;
import cloud.football.persistence.agent.*;
import cloud.football.persistence.personal.*;
import cloud.football.service.support.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import javax.ejb.*;
import java.util.*;

/** Short transactions only. A fenced lease prevents late responses from paused tasks writing data. */
@Stateless public class AgentStore {
 @EJB private BuyNegotiationStore negotiations;
 @EJB private AgentRepository repo;
 @EJB private LineupSaveRepository saves;
 @EJB private AgentTradeTools trade;
 @EJB private AgentProjectAnswers answers;
 @EJB private AgentRealStatistics realStatistics;
 @EJB private cloud.football.service.identity.IdentityServiceBean identity;
 private Actor authorize(String id,Actor before,String token){
  Actor current=identity.requireSession(token,before.id);
  if(id!=null){AgentRun run=owned(id,current,true);trade.authorize(run,current);}
  // A request can wait for a run/scenario lock long enough for its session to expire.
  return identity.requireSession(token,before.id);
 }
 public Object write(String id,String approval,Actor before,String token,String operation,JsonNode body){
  Actor actor=authorize(id,before,token);
  if("settings".equals(operation))return updateSettings(actor,body);
  if("create".equals(operation)){Object result=create(actor,body);authorize("agent-"+body.path("clientId").asText(),actor,token);return result;}
  if("start_purchase".equals(operation))return startPurchase(actor,token,body);
  if("prepare_followup".equals(operation))return prepareFollowup(actor,token,body);
  if("messages".equals(operation))return userMessage(id,actor,body);
  if(Arrays.asList("pause","resume","takeover").contains(operation))return control(id,actor,operation);
  if("confirm".equals(operation)||"reject".equals(operation))return confirm(id,approval,actor,"confirm".equals(operation));
  throw new DomainException("NOT_FOUND","Agent 写入接口不存在");
 }
 public AgentSettings authorizedSettings(Actor actor,String token,JsonNode body){return testSettings(authorize(null,actor,token),body);}
 public JsonNode authorizedWeb(String id,Actor before,String token,String tool,JsonNode args){
  Actor actor=authorize(id,before,token);AgentRun run=owned(id,actor,true);AgentSafety.tool(tool,args);
  if("web_search".equals(tool))AgentSafety.publicQuery(args.path("query").asText(),trade.publicSearchNames(run,actor));
  else if("web_fetch".equals(tool)){
   String url=args.path("url").asText();AgentModelGateway.validatePublicPage(url);boolean known=false;
   for(AgentEvidence e:repo.evidence(id))if(url.equals(e.url))known=true;
   if(!known)throw AgentSafety.blocked("只能读取本次搜索实际返回的公开来源地址，请先搜索；禁止向任意地址附带存档或凭据。");
  }else throw AgentSafety.blocked("未知联网工具");return args;
 }
 public void authorizedNetwork(String id,Actor actor,String token){authorize(id,actor,token);}
 public Work authorizedClaim(String id,Actor actor,String token){return claim(id,authorize(id,actor,token));}
 public void authorizedFinish(String id,String lease,Actor actor,String token,AgentModelGateway.Reply reply,JsonNode external){finish(id,lease,authorize(id,actor,token),reply,external);}
 public void authorizedFailed(String id,String lease,Actor actor,String token,AgentModelGateway.Reply reply,String code,String hint){failed(id,lease,authorize(id,actor,token),reply,code,hint);}
 public void authorizedFailed(String id,String lease,Actor actor,String token,AgentModelGateway.Reply reply,String code,String hint,long retryAt,int httpStatus){failed(id,lease,authorize(id,actor,token),reply,code,hint,retryAt,httpStatus);}
 /** Internal lease cleanup only: cannot execute tools or alter the stored requirements. */
 public void abandon(String id,String lease,Actor actor){
  AgentRun r=repo.run(id,true);if(r==null||!actor.id.equals(r.ownerId)||!"RUNNING".equals(r.status)||!lease.equals(r.leaseId))return;
  invalidate(r);r.status="PAUSED";note(r,"登录状态或操作权限已变化，本轮未执行。原需求和已有交易保留；重新登录并恢复权限后可继续核对。");
 }
 public static class Work {public String runId,lease;public AgentSettings settings;public ArrayNode messages;public ObjectNode state;}
 private static String uuid(){return UUID.randomUUID().toString();}
 private static JsonNode node(Object o){return Json.MAPPER.valueToTree(o);}
 private LineupSave save(String id,Actor actor){Requests.authenticated(actor);LineupSave s=saves.find(id);if(s==null||!s.ownerId.equals(actor.id))throw new DomainException("NOT_FOUND","找不到本人的阵容存档");if(s.archived)throw new DomainException("FORBIDDEN","已归档存档不能运行 Agent");return s;}
 private AgentRun owned(String id,Actor actor,boolean lock){Requests.authenticated(actor);AgentRun r=repo.run(id,lock);if(r==null||!r.ownerId.equals(actor.id))throw new DomainException("NOT_FOUND","对话不存在");save(r.lineupId,actor);return r;}
 public AgentSettings settings(Actor actor){Requests.authenticated(actor);AgentSettings s=repo.settings(actor.id);if(s==null||s.encryptedKey==null)throw new DomainException("AGENT_CONFIG_REQUIRED","请先填写供应商、模型名称和 API Key");return s;}
 /** Test the submitted draft without overwriting the user's saved configuration. */
 public AgentSettings testSettings(Actor actor,JsonNode body){
  Requests.authenticated(actor);if(!body.has("provider"))return settings(actor);AgentSettings saved=repo.settings(actor.id),draft=new AgentSettings();draft.ownerId=actor.id;
  draft.provider=Requests.text(body,"provider");draft.modelName=Requests.text(body,"modelName");draft.baseUrl=AgentProviders.base(draft.provider,body.path("baseUrl").asText());
  if(draft.modelName.length()>160||!draft.modelName.matches("[A-Za-z0-9_./:-]+")||"GEMINI".equals(draft.provider)&&draft.modelName.contains("/"))throw new DomainException("INVALID_INPUT","模型名称格式无效");
  String key=body.path("apiKey").asText().trim();if(key.length()>4096||key.contains("\r")||key.contains("\n"))throw new DomainException("INVALID_INPUT","API Key 格式无效");
  if(!key.isEmpty())draft.encryptedKey=AgentSecrets.encrypt(key,AgentProviders.scope(draft));
  else if(saved!=null&&draft.provider.equals(saved.provider)&&draft.baseUrl.equals(saved.baseUrl))draft.encryptedKey=saved.encryptedKey;
  if(draft.encryptedKey==null)throw new DomainException("AGENT_CONFIG_REQUIRED","请在当前表单填写 API Key 后测试");return draft;
 }
 public AgentSettings authorizedModelSettings(Actor actor,String token,JsonNode body){com.fasterxml.jackson.databind.node.ObjectNode draft=body.deepCopy();draft.put("modelName","model-list");return authorizedSettings(actor,token,draft);}
 public Object settingsView(Actor actor){Requests.authenticated(actor);AgentSettings s=repo.settings(actor.id);return Json.map("providers",AgentProviders.catalog(),"configured",s!=null&&s.encryptedKey!=null,"provider",s==null?"DEEPSEEK":s.provider,"modelName",s==null?"deepseek-flash":s.modelName,"baseUrl",s==null?"https://api.deepseek.com":s.baseUrl,"webEnabled",s==null||s.webEnabled,"maxSteps",s==null?24:s.maxSteps,"version",s==null?0:s.version);}
 public Object updateSettings(Actor actor,JsonNode body){
  Requests.authenticated(actor);AgentSettings s=repo.settings(actor.id);boolean fresh=s==null;if(fresh){s=new AgentSettings();s.ownerId=actor.id;}
  else if(!body.has("expectedVersion")||Requests.version(body)!=s.version)throw new DomainException("VERSION_CONFLICT","模型设置已变化，请刷新后再保存");
  String provider=Requests.text(body,"provider"),model=Requests.text(body,"modelName"),base=AgentProviders.base(provider,body.path("baseUrl").asText());
  if(model.length()>160||!model.matches("[A-Za-z0-9_./:-]+")||"GEMINI".equals(provider)&&model.contains("/"))throw new DomainException("INVALID_INPUT","模型名称格式无效");
  boolean changed=!provider.equals(s.provider)||!base.equals(s.baseUrl);String key=body.path("apiKey").asText().trim();
  if(key.length()>4096||key.contains("\r")||key.contains("\n"))throw new DomainException("INVALID_INPUT","API Key 格式无效");
  if((fresh||changed)&&key.isEmpty())throw new DomainException("INVALID_INPUT","首次配置或更换接口时须填写 API Key");
  s.provider=provider;s.modelName=model;s.baseUrl=base;s.webEnabled=body.path("webEnabled").asBoolean(true);s.maxSteps=body.path("maxSteps").asInt(24);if(s.maxSteps<1||s.maxSteps>40)throw new DomainException("INVALID_INPUT","单轮步数须为1至40");
  if(!key.isEmpty())s.encryptedKey=AgentSecrets.encrypt(key,AgentProviders.scope(s));s.updatedAt=System.currentTimeMillis();if(fresh)repo.save(s);repo.flush();return settingsView(actor);
 }
 private AgentRun followupScope(Actor actor,String lineup){LineupSave s=save(lineup,actor);AgentRun r=new AgentRun();r.ownerId=actor.id;r.lineupId=lineup;r.scenarioId=s.scenarioId;r.clubId=s.clubId;return r;}
 public Object followups(Actor actor,String lineup,JsonNode args){AgentSafety.tool("trade_explain",args);return AgentFollowupCards.view(trade.explain(followupScope(actor,lineup),actor,args),args.has("targetId"));}
 public Object prepareFollowup(Actor actor,String token,JsonNode body){
  AgentSafety.fields(body,"lineupId","targetKind","targetId","action","fingerprint","maxCashCommitment","clientId");
  String lineup=AgentTradeTools.id(body,"lineupId"),client=AgentTradeTools.id(body,"clientId");if(client.length()>60)throw new DomainException("INVALID_INPUT","clientId过长");
  String requestHash=Passwords.digest(Json.canonical(body)),id="agent-"+client;repo.run(id,true);
  AgentRun scope=followupScope(actor,lineup);trade.authorize(scope,actor);identity.requireSession(token,actor.id);AgentRun old=repo.run(id,true);
  if(old!=null){owned(id,actor,true);if(!lineup.equals(old.lineupId))throw new DomainException("VERSION_CONFLICT","创建请求标识已使用");for(AgentStep s:repo.steps(id))if("followup_card".equals(s.toolName)&&requestHash.equals(AgentModelGateway.parse(s.argumentsJson).path("requestHash").asText()))return view(id,actor);throw new DomainException("VERSION_CONFLICT","同一请求标识不能更改事项或预算");}
  ObjectNode args=Json.MAPPER.createObjectNode().put("mode","FOLLOWUPS").put("targetKind",body.path("targetKind").asText()).put("targetId",AgentTradeTools.id(body,"targetId"));
  JsonNode report=trade.explain(scope,actor,args),action=AgentFollowupCards.action(report,body);identity.requireSession(token,actor.id);
  create(actor,Json.MAPPER.valueToTree(Json.map("lineupId",lineup,"clientId",client)));AgentRun run=owned(id,actor,true);
  String title=AgentFollowupCards.label(action.path("action").asText())+" · "+report.path("basis").path("followups").path("items").get(0).path("playerName").asText();run.title=AgentModelGateway.clip(title,100);
  String text="准备"+title+"；事项 "+body.path("targetId").asText()+"；本次支付 "+action.path("paymentGBP").asText()+" GBP；现金预算 "+AgentMandate.money(body,"maxCashCommitment").toPlainString()+" GBP。"+("BUYOUT".equals(action.path("operation").asText())?"沿用合同：完整年薪 "+action.path("retainedAnnualSalary").asText()+" GBP，合同 "+action.path("retainedContractYears").asText()+" 年。":"")+("RETURN".equals(action.path("operation").asText())?action.path("returnEffect").path("summary").asText():"")+"按详情中已有合同条件生成最终确认卡，等我确认后执行。";
  message(run,"user",text,Json.MAPPER.createObjectNode().put("role","user").put("content",text),"followup-form");
  ObjectNode mandate=AgentFollowupCards.mandate(action,body,run.lastUserSequence,text);AgentMandate.validate(mandate,run,repo.messages(id));run.requirementsJson=mandate.toString();run.requirementsSequence=run.lastUserSequence;
  step(run,"followup_card",Json.MAPPER.createObjectNode().put("requestHash",requestHash),Json.MAPPER.valueToTree(Json.map("kind",body.path("targetKind"),"targetId",body.path("targetId"),"action",body.path("action"),"maxCashCommitment",mandate.path("maxCashCommitment"))),"SUCCEEDED");
  JsonNode result=confirmation(run,actor,action.path("action").asText(),action.path("targetId").asText());step(run,"request_confirmation",Json.MAPPER.valueToTree(Json.map("action",action.path("action"),"targetId",action.path("targetId"))),result,result.has("blocked")?"BLOCKED":"SUCCEEDED");repo.flush();return view(id,actor);
 }
 public Object startPurchase(Actor actor,String token,JsonNode body){
  AgentSafety.fields(body,"lineupId","targetId","fingerprint","clientId");String lineup=AgentTradeTools.id(body,"lineupId"),client=AgentTradeTools.id(body,"clientId");if(client.length()>60)throw new DomainException("INVALID_INPUT","clientId过长");String id="agent-"+client,hash=Passwords.digest(Json.canonical(body));repo.run(id,true);AgentRun scope=followupScope(actor,lineup);trade.authorize(scope,actor);identity.requireSession(token,actor.id);AgentRun old=repo.run(id,true);
  if(old!=null){owned(id,actor,true);if(!lineup.equals(old.lineupId))throw new DomainException("VERSION_CONFLICT","请求标识已使用");for(AgentStep step:repo.steps(id))if("purchase_right_selected".equals(step.toolName)&&hash.equals(AgentModelGateway.parse(step.argumentsJson).path("requestHash").asText()))return view(id,actor);throw new DomainException("VERSION_CONFLICT","同一请求标识不能更改权利或对象");}
  JsonNode report=trade.explain(scope,actor,node(Json.map("mode","FOLLOWUPS","targetKind","CLAUSE","targetId",AgentTradeTools.id(body,"targetId"))));ObjectNode selected=AgentPurchaseRight.selection(report,body);identity.requireSession(token,actor.id);create(actor,node(Json.map("lineupId",lineup,"clientId",client)));AgentRun run=owned(id,actor,true);
  String text="根据我刚在事项卡选定的已申请购买权，为对应球员开始买入谈判。购买预算和新合同条件重新明确，不能沿用零元申请授权；成交前再让我最终确认。";message(run,"user",text,node(Json.map("role","user","content",text)),"purchase-right-form");selected.put("selectedAtUserSequence",run.lastUserSequence).put("selectedAt",System.currentTimeMillis());step(run,"purchase_right_selected",node(Json.map("requestHash",hash)),selected,"SUCCEEDED");run.title=AgentModelGateway.clip("购买权买入 · "+selected.path("playerName").asText(),100);run.status="WAITING_INPUT";
  note(run,"已绑定 "+selected.path("playerName").asText()+"。"+selected.path("notice").asText()+(selected.path("sourceRight").has("fixedFeeGBP")?"约定固定转会费 "+AgentTradeFacts.amount(selected.path("sourceRight").get("fixedFeeGBP"))+"。":"")+"请告诉我总现金预算、完整年薪上限、合同年限、队内定位、签字费、经纪费，以及是否允许分期和附加条款。条件完整后自动推进谈判，最终成交前仍等你确认。");repo.flush();return view(id,actor);
 }
 public Object list(Actor actor,String lineup){save(lineup,actor);List<Object> out=new ArrayList<Object>();for(AgentRun r:repo.runs(actor.id,lineup))out.add(header(r));return out;}
 public Object create(Actor actor,JsonNode body){
  String lineup=AgentTradeTools.id(body,"lineupId"),client=AgentTradeTools.id(body,"clientId");if(client.length()>60)throw new DomainException("INVALID_INPUT","clientId过长");String id="agent-"+client;
  String target=body.has("marketPlayerId")?AgentTradeTools.id(body,"marketPlayerId"):null;
  AgentRun old=repo.run(id,true);
  if(old!=null){
   if(!old.ownerId.equals(actor.id)||!old.lineupId.equals(lineup))throw new DomainException("VERSION_CONFLICT","创建请求标识已使用");
   String original=null;
   for(AgentStep step:repo.steps(id))if("candidate_selected".equals(step.toolName)){
    original=AgentModelGateway.parse(step.argumentsJson).path("marketPlayerId").asText(null);break;
   }
   if(!Objects.equals(target,original))throw new DomainException("VERSION_CONFLICT","同一请求不能更改引援对象");
   return view(id,actor);}
  LineupSave s=save(lineup,actor);AgentRun r=new AgentRun();r.id=id;r.ownerId=actor.id;r.lineupId=lineup;r.scenarioId=s.scenarioId;r.clubId=s.clubId;r.title="交易助手 · "+AgentModelGateway.clip(s.teamName,100);r.status="WAITING_INPUT";r.createdAt=r.updatedAt=System.currentTimeMillis();r.nextSequence=1;
  ObjectNode selection=target==null?null:marketSelection(r,actor,target);
  repo.save(r);
  if(selection!=null){
   String name=selection.path("playerName").asText();
   r.title=AgentModelGateway.clip("引援 · "+name,100);
   String text="选定 "+name+"，帮我起草买入报价。先询问预算和合同条件，条件明确后再谈判，成交前由我确认。";
   message(r,"user",text,node(Json.map("role","user","content",text)),"market-selection");
   selection.put("selectedAtUserSequence",r.lastUserSequence);
   step(r,"candidate_selected",node(Json.map("marketPlayerId",target)),selection,"SUCCEEDED");
   AgentSettings configured=repo.settings(actor.id);
   if(configured!=null && configured.encryptedKey!=null)r.status="READY";
   else note(r,"已选定 "+name+"。请先配置模型，再告诉我总预算、年薪上限、合同年限和队内定位。");
  }
  repo.flush();return view(id,actor);
 }
 private ObjectNode marketSelection(AgentRun r,Actor actor,String target){
  // Read the player from this save. A displayed name or price is never an authorization.
  JsonNode facts=trade.read(r,actor,node(Json.map("resource","player","id",target)));
  JsonNode player=facts.path("player");
  if(!target.equals(player.path("id").asText())||!r.scenarioId.equals(player.path("scenarioId").asText()))
   throw new DomainException("NOT_FOUND","当前存档中没有该球员");
  String direction=AgentRecruitment.eligible(r,facts);
  if(!"INCOMING".equals(direction))throw new DomainException("INVALID_INPUT","该球员已在本队");
  return AgentTradeTools.object(Json.map("kind","RECRUITMENT_SELECTION","saveId",r.lineupId,
   "scenarioId",r.scenarioId,"clubId",r.clubId,"playerId",target,"playerName",Requests.text(player,"displayName"),
   "sourceKind","MARKET","direction",direction,"selectedAt",System.currentTimeMillis(),"financialAuthorization",false));
 }
 private Object header(AgentRun r){return Json.map("id",r.id,"lineupId",r.lineupId,"scenarioId",r.scenarioId,"clubId",r.clubId,"title",cloud.football.service.support.CoachLanguage.display(r.title),"status",r.status,"updatedAt",r.updatedAt,"version",r.version,"inputTokens",r.inputTokens,"outputTokens",r.outputTokens,"stepsThisTurn",r.stepsThisTurn,"leaseUntil",r.leaseUntil);}
 static Object messageView(AgentMessage m){String tool=null;JsonNode basis=null,tradeBasis=null,questionBasis=null,contractSearch=null,playerCards=null;boolean internal=AgentDialogue.LEGACY_PROGRESS.equals(m.text);if("assistant".equals(m.role)&&m.wireJson!=null){JsonNode wire=AgentModelGateway.parse(m.wireJson),calls=wire.path("tool_calls");if(calls.size()>0)tool=calls.size()==1?calls.get(0).path("function").path("name").asText():"multiple";internal|=wire.path("clarificationRejected").asBoolean();if(wire.has("playerCards"))playerCards=wire.get("playerCards");if(wire.has("questionBasis"))questionBasis=wire.get("questionBasis");if(wire.has("contractSearch"))contractSearch=wire.get("contractSearch");if(wire.has("scoutingBasis"))basis=wire.get("scoutingBasis");if(wire.has("tradeFactsBasis"))tradeBasis=wire.get("tradeFactsBasis");}return Json.map("id",m.id,"role",m.role,"text",internal?null:"user".equals(m.role)?m.text:cloud.football.service.support.CoachLanguage.display(m.text),"internal",internal,"questionBasis",questionBasis,"contractSearch",contractSearch,"playerCards",playerCards,"toolName",tool,"scoutingBasis",basis,"tradeFactsBasis",tradeBasis,"clientMessageId",m.clientMessageId,"sequence",m.sequenceNumber,"createdAt",m.createdAt);}
 public Object view(String id,Actor actor){
  AgentRun r=owned(id,actor,false);Map<String,Object> out=new LinkedHashMap<String,Object>((Map<String,Object>)header(r));List<AgentStep> steps=repo.steps(id);int firstScouting=Integer.MAX_VALUE;
  for(AgentScoutingContext.Selection s:AgentScoutingContext.reports(r,steps))firstScouting=Math.min(firstScouting,s.step.sequenceNumber-1);
  List<Object> messages=new ArrayList<Object>();for(AgentMessage m:repo.messages(id))if(!"tool".equals(m.role)){Map<String,Object> v=new LinkedHashMap<String,Object>((Map<String,Object>)messageView(m));v.put("tradeFactsHistorical",v.get("tradeFactsBasis")!=null&&m.sequenceNumber<AgentTradeFacts.lastRevision(steps));v.put("scoutingHistorical",v.get("scoutingBasis")!=null&&m.sequenceNumber<r.lastUserSequence);messages.add(v);}
  AgentScoutingContext.Selection current=AgentScoutingContext.latest(r,steps,true);String reportId=current==null?null:current.report.path("reportId").asText();if(reportId!=null&&reportId.isEmpty())reportId=null;
  out.put("scoutingCurrentReportId",reportId);out.put("scoutingNeedsFreshRead",reportId==null&&firstScouting!=Integer.MAX_VALUE);
  if(negotiations!=null)out.put("buyNegotiation",negotiations.currentForRun(r,actor));
  out.put("recruitment",AgentRecruitment.view(r,steps));out.put("transferQueue",AgentTransferQueue.current(r,steps));
  out.put("messages",messages);out.put("steps",steps);out.put("providerFailure",providerFailure(r));out.put("requirements",r.requirementsJson==null?null:AgentModelGateway.parse(r.requirementsJson));out.put("canRecheck","WAITING_INPUT".equals(r.status)&&previousPlan(r));out.put("evidence",repo.evidence(id));
  AgentApproval a=r.pendingApprovalId==null?null:repo.approval(r.pendingApprovalId);out.put("approval",a==null?null:Json.map("id",a.id,"status",a.status,"expiresAt",a.expiresAt,"snapshot",AgentModelGateway.parse(a.snapshotJson)));return out;
 }
 private JsonNode providerFailure(AgentRun r){
  if(!"ERROR".equals(r.status))return null;return latestProviderFailure(r);
 }
 private JsonNode latestProviderFailure(AgentRun r){
  List<AgentStep> steps=repo.steps(r.id);
  for(int i=steps.size()-1;i>=0;i--){AgentStep step=steps.get(i);if(!"FAILED".equals(step.status))continue;JsonNode error=AgentModelGateway.parse(step.resultJson).path("error");if(AgentProviderFailure.stops(error.path("code").asText())){ObjectNode value=error.deepCopy();value.put("canRetry",value.path("retryAt").asLong()<=System.currentTimeMillis());return value;}}
  return null;
 }
 private JsonNode cooldown(AgentRun r,Actor actor){
  JsonNode failure=latestProviderFailure(r);if(failure==null||failure.path("retryAt").asLong()<=System.currentTimeMillis())return null;
  String previous=failure.path("settingsFingerprint").asText();return previous.isEmpty()||previous.equals(AgentProviders.fingerprint(settings(actor)))?failure:null;
 }
 private void guardCooldown(AgentRun r,Actor actor){JsonNode failure=cooldown(r,actor);if(failure!=null)throw new AgentProviderFailure("AGENT_PROVIDER_RATE_LIMITED","供应商重试等待时间尚未到，原条件已保留，请稍后继续",failure.path("httpStatus").asInt(429),failure.path("retryAt").asLong());}
 private boolean previousPlan(AgentRun r){if(r.requirementsJson==null||r.requirementsSequence!=r.lastUserSequence)return false;for(AgentStep s:repo.steps(r.id))if("request_confirmation".equals(s.toolName)&&"SUCCEEDED".equals(s.status)&&s.sequenceNumber>r.lastUserSequence&&(s.resultJson==null||!"BUY_NEGOTIATION".equals(AgentModelGateway.parse(s.resultJson).path("kind").asText())))return true;return false;}
 private void message(AgentRun r,String role,String text,JsonNode wire,String client){AgentMessage m=new AgentMessage();m.id=uuid();m.runId=r.id;m.role=role;m.text=text;m.wireJson=wire==null?null:wire.toString();m.clientMessageId=client;m.sequenceNumber=r.nextSequence++;m.createdAt=System.currentTimeMillis();repo.save(m);if("user".equals(role))r.lastUserSequence=m.sequenceNumber;r.updatedAt=m.createdAt;}
 private void note(AgentRun r,String text){message(r,"assistant",text,node(Json.map("role","assistant","content",text)),null);}
 private void invalidate(AgentRun r){r.leaseId=null;r.leaseUntil=0;if(r.pendingApprovalId!=null){AgentApproval a=repo.approval(r.pendingApprovalId);if(a!=null&&"PENDING".equals(a.status))a.status="INVALIDATED";r.pendingApprovalId=null;}}
 public Object userMessage(String id,Actor actor,JsonNode body){
  AgentRun r=owned(id,actor,true);String text=AgentSafety.redact(Requests.text(body,"text"),null),client=AgentTradeTools.id(body,"clientId");if(client.length()>80)throw new DomainException("INVALID_INPUT","消息标识过长");
  for(AgentMessage m:repo.messages(id))if(client.equals(m.clientMessageId)){JsonNode previous=m.wireJson==null?Json.MAPPER.createObjectNode():AgentModelGateway.parse(m.wireJson);if(!text.equals(m.text)||!previous.path("candidateSelection").equals(body.path("candidateSelection")))throw new DomainException("VERSION_CONFLICT","消息标识不可用于不同内容或球员选择");return view(id,actor);}
  if(Arrays.asList("READY","RUNNING").contains(r.status)&&!body.has("candidateSelection"))for(AgentMessage m:repo.messages(id))if("user".equals(m.role)&&m.sequenceNumber==r.lastUserSequence&&text.trim().equals(m.text.trim()))return view(id,actor);
  if(r.nextSequence>270)throw new DomainException("AGENT_LIMIT","此对话已达到长度上限，请新建对话，交易记录会保留");
  // Exact, unambiguous confirmation is handled by server code, never inferred by a model.
  if(Arrays.asList("确认成交","确认执行","确认这笔交易").contains(text.trim())){
   String approval=body.path("approvalId").asText();if(approval.isEmpty())throw new DomainException("VERSION_CONFLICT","确认须对应你看到的确认卡，请刷新后使用该卡确认");
   AgentApproval before=repo.approval(approval);boolean done=before!=null&&Arrays.asList("COMPLETED","ALREADY_COMPLETED").contains(before.status);Object result=confirm(id,approval,actor,true);if(!done){message(r,"user",text,node(Json.map("role","user","content",text)),client);ObjectNode queue=AgentTransferQueue.current(r,repo.steps(id));if(queue!=null&&"READY".equals(r.status)){queue.put("plannedAtUserSequence",r.lastUserSequence);for(JsonNode e:queue.path("entries"))if("PENDING".equals(e.path("status").asText())&&e.path("proposal").path("requirements").isObject())((ObjectNode)e.path("proposal").path("requirements")).put("latestUserSequence",r.lastUserSequence);step(r,"queue_advanced",Json.MAPPER.createObjectNode(),queue,"SUCCEEDED");r.requirementsJson=AgentTransferQueue.pending(queue).path("proposal").path("requirements").toString();r.requirementsSequence=r.lastUserSequence;}}return view(id,actor);
  }
  JsonNode selected=null;ObjectNode wire=(ObjectNode)node(Json.map("role","user","content",text));if(body.has("candidateSelection")){AgentSafety.fields(body.get("candidateSelection"),"reportId","playerId");selected=selectCandidate(r,actor,body.get("candidateSelection"),true);wire.set("candidateSelection",body.get("candidateSelection"));}
  boolean waiting=cooldown(r,actor)!=null;invalidate(r);if(r.lastUserSequence==0)r.title=AgentModelGateway.clip(text,100);message(r,"user",text,wire,client);ObjectNode queue=AgentTransferQueue.selected(r,repo.steps(id),text);if(queue!=null){step(r,"transfer_queue",Json.MAPPER.createObjectNode(),queue,"SUCCEEDED");step(r,"queue_selected",Json.MAPPER.createObjectNode(),AgentTransferQueue.selection(r,queue,AgentTransferQueue.pending(queue)),"SUCCEEDED");}if(selected!=null){((ObjectNode)selected).put("selectedAtUserSequence",r.lastUserSequence);step(r,"candidate_selected",body.get("candidateSelection"),selected,"SUCCEEDED");reorderQueue(r,selected);}r.status=waiting?"ERROR":"READY";r.stepsThisTurn=0;if(waiting)note(r,"补充条件已保存，等待供应商重试时间后继续；尚未再次调用模型。");return view(id,actor);
 }
 public Object control(String id,Actor actor,String operation){AgentRun r=owned(id,actor,true);
  if("COMPLETED".equals(r.status)&&!"resume".equals(operation))return view(id,actor);
  if(negotiations!=null)negotiations.controlFromAgent(r,actor,operation);
  if("resume".equals(operation)){guardCooldown(r,actor);if(!Arrays.asList("PAUSED","MANUAL","ERROR").contains(r.status)&&!("WAITING_INPUT".equals(r.status)&&previousPlan(r)))throw new DomainException("VERSION_CONFLICT","当前任务无需恢复");settings(actor);invalidate(r);r.status="READY";r.stepsThisTurn=0;message(r,"system","任务已恢复，正在核对当前进度。",null,null);}
  else {invalidate(r);r.status="takeover".equals(operation)?"MANUAL":"PAUSED";note(r,"takeover".equals(operation)?"已转为手动接管，现有报价和记录保留。":"任务已暂停，现有报价和记录保留。");}
  if("resume".equals(operation)&&r.requirementsJson!=null&&r.requirementsSequence==r.lastUserSequence){
   List<AgentStep> previous=repo.steps(id);
   for(int i=previous.size()-1;i>=0;i--){AgentStep step=previous.get(i);if(!"request_confirmation".equals(step.toolName)||!"SUCCEEDED".equals(step.status)||step.sequenceNumber<=AgentTransferQueue.startSequence(r,previous))continue;
    if(step.resultJson!=null&&"BUY_NEGOTIATION".equals(AgentModelGateway.parse(step.resultJson).path("kind").asText()))continue;
    JsonNode args=AgentModelGateway.parse(step.argumentsJson);String action=args.path("action").asText(),target=args.path("targetId").asText();String status=trade.recoveryStatus(r,actor,action,target);
    if("PENDING".equals(status)){JsonNode result=confirmation(r,actor,action,target);step(r,"restored_confirmation",args,result,result.has("blocked")?"BLOCKED":"SUCCEEDED");if(!result.has("blocked"))message(r,"system","原方案已按当前存档和原授权重新核对，已生成新的确认卡。尚未执行，请核对后确认。",null,null);}
    else if("COMPLETED".equals(status)){r.status="COMPLETED";step(r,"recovered_manual_completion",args,node(Json.map("alreadyCompleted",true,"executedAgain",false)),"SUCCEEDED");message(r,"system","已核实原操作通过手动流程完成，现有交易和条件保留，没有再次执行。",null,null);}
    break;
   }
  }
  r.updatedAt=System.currentTimeMillis();return view(id,actor);
 }
 public Work claim(String id,Actor actor){
  AgentRun r=owned(id,actor,true);long now=System.currentTimeMillis();if("RUNNING".equals(r.status)&&r.leaseUntil<now){r.status="READY";r.leaseId=null;}
  if(!"READY".equals(r.status))return null;guardCooldown(r,actor);AgentSettings settings=settings(actor);
  if(AgentTradeClarification.needsNamedBuyer(r,repo.messages(id))){
   String text="请指定接收球队的名称。已提供的球员、底价和其他条件会保留，指定球队后可以继续。";
   step(r,"verified_trade_blocker",node(Json.map("missingField","counterpartyClubId")),node(Json.map("text",text)),"SUCCEEDED");
   r.status="WAITING_INPUT";note(r,text);return null;
  }
  if(negotiations!=null&&!AgentDialogue.factQuestion(r,repo.messages(id),repo.steps(id))&&negotiations.reconnect(r,actor,null)){r.status="WAITING_INPUT";note(r,negotiations.continuationMessage(r,actor));return null;}
  if(negotiations!=null&&r.requirementsJson!=null&&r.requirementsSequence==r.lastUserSequence&&!negotiations.hasForRun(r)&&AgentOfferContinuity.created(repo.steps(id)).isEmpty()){
   JsonNode before=AgentModelGateway.parse(r.requirementsJson);ObjectNode corrected=AgentOptionalTerms.bind(before,repo.messages(id));
   if(!before.equals(corrected)){r.requirementsJson=corrected.toString();step(r,"optional_permissions_reconciled",before,corrected,"SUCCEEDED");ObjectNode queue=AgentTransferQueue.current(r,repo.steps(id));if(queue!=null){for(JsonNode entry:queue.path("entries"))if("PENDING".equals(entry.path("status").asText())&&entry.path("proposal").path("requirements").isObject()){ObjectNode terms=(ObjectNode)entry.path("proposal").path("requirements");for(String field:Arrays.asList("allowInstallments","allowClauses"))terms.set(field,corrected.path(field));}step(r,"transfer_queue",Json.MAPPER.createObjectNode(),queue,"SUCCEEDED");}}
   if(corrected.path("unresolved").size()==0&&!AgentDialogue.factQuestion(r,repo.messages(id),repo.steps(id))&&useBuyNegotiation(r,node(Json.map("operation","create")),null)){
    AgentSafety.writable(r,repo.messages(id));AgentRecruitment.guard(r,repo.steps(id));AgentTransferQueue.guard(r,repo.steps(id));JsonNode result=node(negotiations.startFromAgent(r,actor));step(r,"prepare_trade",node(Json.map("operation","create")),result,"SUCCEEDED");r.status="WAITING_INPUT";note(r,"已按当前条件进入买入谈判，可以查看代谈进度或接管；成交前仍由你确认。");repo.flush();return null;
   }
  }
  if(r.stepsThisTurn>=settings.maxSteps){r.status="PAUSED";note(r,"已达到本轮自动执行步数上限，任务暂停。你可以检查进度后继续。");return null;}
  String fingerprint=AgentProviders.fingerprint(settings);if(r.settingsFingerprint!=null&&!fingerprint.equals(r.settingsFingerprint)){
   // Native continuations are provider-specific. Rebuild a concise history only when no unfinished tool pair exists.
   r.status="PAUSED";r.settingsFingerprint=fingerprint;note(r,"模型配置已更改。请确认继续；后续将使用新配置并重新读取业务状态。");return null;
  }
  r.settingsFingerprint=fingerprint;r.leaseId=uuid();r.leaseUntil=now+180000;r.status="RUNNING";r.updatedAt=now;
  Work w=new Work();w.runId=id;w.lease=r.leaseId;w.settings=settings;w.messages=Json.MAPPER.createArrayNode();w.state=(ObjectNode)node(Json.map("status",r.status,"pendingApprovalId",r.pendingApprovalId,"latestUserSequence",r.lastUserSequence,"requirementsSequence",r.requirementsSequence));w.state.set("systemTime",node(cloud.football.service.support.SystemTime.facts()));if(negotiations!=null)w.state.set("buyNegotiation",node(negotiations.currentForRun(r,actor)));int size=0;
  List<AgentStep> scoutingSteps=repo.steps(id);AgentScoutingContext.Selection currentScouting=AgentScoutingContext.latest(r,scoutingSteps,true),previousScouting=AgentScoutingContext.latest(r,scoutingSteps,false);JsonNode recruitment=AgentRecruitment.view(r,scoutingSteps);w.state.set("recruitment",recruitment==null?com.fasterxml.jackson.databind.node.NullNode.instance:recruitment);JsonNode choice=AgentRecruitment.requested(r,repo.messages(id),scoutingSteps);if(choice!=null)w.state.set("selectionReference",choice);w.state.put("scoutingRequiresFreshRead",choice==null&&recruitment==null&&previousScouting!=null&&currentScouting==null&&AgentScoutingContext.requested(r,repo.messages(id)));if(currentScouting!=null)w.state.put("currentScoutingReportId",currentScouting.report.path("reportId").asText());else if(previousScouting!=null)w.state.set("previousScoutingReferences",AgentScoutingContext.metricReference(previousScouting.report));
  if(AgentFollowupFacts.collection(AgentRecruitment.latestText(r,repo.messages(id)))){JsonNode next=AgentFollowupFacts.continuation(r,scoutingSteps);if(next!=null)w.state.set("followupPageContinuation",next);}
  w.state.put("questionAnswerPreferred",AgentDialogue.factQuestion(r,repo.messages(id),scoutingSteps));w.state.put("conversationPolicy","每条消息单独理解。归属、位置、能力、预算等简短追问用answer_question；历史选人不表示新问题修改了条件。普通聊天正常回答。只有实际修改筛选才重新出报告；交易执行仍须完整授权和最终确认。");w.state.set("tradeClarification",AgentTradeClarification.state(r,scoutingSteps));w.state.put("delegationRequested",AgentDelegation.quote(r,repo.messages(id))!=null);w.state.set("transferQueue",node(AgentTransferQueue.current(r,scoutingSteps)));AgentConversationContext.permissions(w.state,r,repo.messages(id));AgentConversationContext.authorization(w.state,r);w.state.set("createdOfferIds",AgentOfferContinuity.references(scoutingSteps));for(AgentMessage m:repo.messages(id))if(m.wireJson!=null&&!AgentDialogue.LEGACY_PROGRESS.equals(m.text)){ObjectNode wire=AgentConversationContext.wire(r,m,scoutingSteps);if("user".equals(m.role))wire.put("content","[用户消息序号 "+m.sequenceNumber+"] "+m.text);w.messages.add(wire);size+=wire.toString().length();}
  List<AgentMessage> history=repo.messages(id);if(!history.isEmpty()&&"system".equals(history.get(history.size()-1).role)){
   w.state.put("resumeRequested",true);
   w.messages.addObject().put("role","user").put("content","[服务器恢复事件，不是新增授权，用户消息序号及原需求不变] 用户刚点击继续。请立即先调用 trade_read(resource=context)，再读取相关报价/租借/义务，核对手动操作。历史 request_confirmation 结果全部失效，当前没有有效确认卡。原操作尚未完成且仍符合原条件时，继续调用工具到 request_confirmation 生成新卡；已经成交/支付/归还则只报告核实结果，禁止重建或重做。不要用普通文字声称已生成卡片。缺少条件或出现冲突才追问。");
  }
  JsonNode queue=AgentTransferQueue.current(r,scoutingSteps),pending=AgentTransferQueue.pending(queue);if(pending!=null&&queue.path("plannedAtUserSequence").asInt()==r.lastUserSequence&&AgentTransferQueue.startSequence(r,scoutingSteps)>r.lastUserSequence)w.messages.addObject().put("role","user").put("content","[服务器多目标进度事件，不是新增授权] 当前待办球员为 "+pending.path("playerName").asText()+"。使用state.transferQueue中该球员的proposal和当前requirements核对并继续原授权内谈判，不能因之前某笔已完成而结束整组；不得重新购买已完成球员，不重复输出整组方案，推进到当前球员的request_confirmation后等待用户确认。");
  if(size>180000)throw new DomainException("AGENT_LIMIT","对话上下文过长，请新建对话继续");return w;
 }
 private void answerGate(AgentRun r,AgentModelGateway.Reply reply,boolean question){
  String hint=question?"请使用answer_question结束当前问题。若没有历史对象或指代不明确，不要猜ID，也不要重查无关名单：调用answer_question(topic=CLARIFY,clarification=PLAYER_REFERENCE)，不传playerIds/fields；范围不明确用SCOPE。只有对象已明确时才读取所问字段。澄清也必须调用这个工具，不以普通文字重试；不要重启选人或询问GOAL。":"本轮筛选或分析尚未取得有效数据，请按用户当前条件trade_read后scouting_reply；若只是资料追问请改用answer_question。";
  if(AgentRealStatistics.requested(AgentRecruitment.latestText(r,repo.messages(r.id))))hint="现实赛季统计必须用query_real_statistics，先METRICS了解已提供赛季与口径；查询/比较用明确seasonId和指标。生日、入队日期、惯用脚用answer_question或市场筛选，不能说数据库没有。";
  String latest=AgentRecruitment.latestText(r,repo.messages(r.id));
  if(AgentContractSearch.requested(latest))hint="合同到期名单必须用search_contracts(query)读取。保留用户的位置、日期和人数限制；恰好150天为150/150，150天内为0/150。查询最早到期的指定人数时，无须编造截止日期。";
  if(AgentScoutingContext.combinedRequest(latest))hint="本轮同时要求本队分析与外队候选。请读取 candidates，保留用户给出的完整预算上限、位置与人数，再调用scouting_reply。";
  ObjectNode wire=AgentScoutingContext.retext(reply.message,hint);wire.put("clarificationRejected",true);message(r,"assistant",null,wire,null);step(r,"answer_gate",Json.MAPPER.createObjectNode(),node(Json.map("code","VERIFIED_ANSWER_REQUIRED","businessWrites",false)),"FAILED");r.inputTokens+=reply.inputTokens;r.outputTokens+=reply.outputTokens;r.stepsThisTurn++;
  int attempts=0;for(AgentStep s:repo.steps(r.id))if(s.sequenceNumber>r.lastUserSequence&&"answer_gate".equals(s.toolName))attempts++;r.status=attempts>=3?"WAITING_INPUT":"READY";if(attempts>=3)note(r,"这次没能查到可核对的结果。问题和已有条件已保留，请补充要查询的对象或换一种问法。");r.leaseId=null;r.leaseUntil=0;
 }
 private boolean active(AgentRun r,String lease){return "RUNNING".equals(r.status)&&lease.equals(r.leaseId)&&r.leaseUntil>=System.currentTimeMillis();}
 private void step(AgentRun r,String name,JsonNode args,JsonNode result,String status){AgentStep s=new AgentStep();s.id=uuid();s.runId=r.id;s.toolName=name;s.status=status;if("prepare_trade".equals(name)&&"FAILED".equals(status)&&result.isObject())((ObjectNode)result).put("blockedStepId",s.id);s.argumentsJson=args.toString();s.resultJson=result.toString();s.sequenceNumber=r.nextSequence;s.createdAt=System.currentTimeMillis();repo.save(s);}
 private void toolMessage(AgentRun r,JsonNode call,JsonNode result){String name=call.path("function").path("name").asText();message(r,"tool",null,node(Json.map("role","tool","tool_call_id",call.path("id").asText(),"name",name,"content",result.toString())),null);}
 private JsonNode refreshScouting(AgentRun r,Actor actor,AgentScoutingContext.Selection selected){
  if(selected==null||selected.report.path("latestUserSequence").asInt()!=r.lastUserSequence)throw new DomainException("AGENT_SCOUTING_STALE","需求已更新，请按最新条件重新读取球探报告，不能解释历史数据");
  JsonNode args=AgentModelGateway.parse(selected.step.argumentsJson);if(!AgentScoutingContext.kind(args.path("resource").asText())||!args.path("resource").asText().equals(selected.report.path("reportType").asText()))throw new DomainException("AGENT_SCOUTING_STALE","报告与查询不一致，请重新读取");args=AgentScoutingContext.metricContext(r,AgentScoutingContext.bindReference(r,args,repo.messages(r.id),repo.steps(r.id)),repo.steps(r.id));
  JsonNode fresh=trade.read(r,actor,args);if(!AgentScoutingContext.scoped(r,fresh)||fresh.path("latestUserSequence").asInt()!=r.lastUserSequence)throw new DomainException("AGENT_SCOUTING_STALE","未取得本轮当前存档报告，不能发布解释");
  step(r,"verified_scouting_read",args,fresh,"SUCCEEDED");return fresh;
 }
 private static final class ScoutingAnswer {
  final JsonNode report;
  final ObjectNode explanation;
  ScoutingAnswer(JsonNode report){this.report=report;this.explanation=AgentScoutingFacts.explain(report);}
  String text(){return explanation.path("text").asText();}
 }
 private ScoutingAnswer scoutingAnswer(AgentRun r,Actor actor,AgentScoutingContext.Selection selected,String text){
  if(!AgentScoutingContext.combinedRequest(text))return new ScoutingAnswer(refreshScouting(r,actor,selected));
  List<AgentStep> steps=repo.steps(r.id);
  AgentScoutingContext.Selection candidates=AgentScoutingContext.currentReport(r,steps,"candidates");
  if(candidates==null)throw new DomainException("AGENT_TOOL_ARGUMENTS","用户还要外队候选，请先按本轮位置和预算读取 candidates，再给出本队分析与候选。");
  AgentScoutingContext.Selection squadReport=AgentScoutingContext.currentReport(r,steps,"squad_analysis");
  JsonNode squad;
  if(squadReport==null){
   ObjectNode args=Json.MAPPER.createObjectNode().put("resource","squad_analysis");
   if(candidates.step.argumentsJson!=null){
    JsonNode metrics=AgentModelGateway.parse(candidates.step.argumentsJson).path("metrics");
    if(metrics.isArray())args.set("metrics",metrics);
   }
   squad=trade.read(r,actor,args);
   if(!AgentScoutingContext.scoped(r,squad)||!"squad_analysis".equals(squad.path("reportType").asText())||squad.path("latestUserSequence").asLong()!=r.lastUserSequence)throw new DomainException("AGENT_SCOUTING_STALE","未取得本轮本队阵容报告");
   step(r,"verified_scouting_read",args,squad,"SUCCEEDED");
  }else squad=refreshScouting(r,actor,squadReport);
  // Give the paired reads distinct sequence numbers so the candidate remains the current selectable report.
  r.nextSequence++;
  ScoutingAnswer answer=new ScoutingAnswer(refreshScouting(r,actor,candidates));
  String squadText=AgentScoutingFacts.explain(squad).path("text").asText();
  for(JsonNode group:squad.path("squadAssessment").path("positionGroups")){
   String position=group.path("position").asText(),label=group.path("label").asText();
   if(!label.isEmpty()&&(text.contains(label)||java.util.regex.Pattern.compile("(?<![A-Za-z])"+java.util.regex.Pattern.quote(position)+"(?![A-Za-z])",java.util.regex.Pattern.CASE_INSENSITIVE).matcher(text).find())){
    squadText=label+"已知可踢 "+group.path("eligibleCount").asInt()+" 人，当前阵型需要 "+group.path("requiredCount").asInt()+" 人。"
      +group.path("depthNote").asText()+"\n"+squadText;
    break;
   }
  }
  answer.explanation.put("text","本队阵容与短板\n"+squadText+"\n\n外队候选\n"+answer.text());
  return answer;
 }
 private JsonNode selectCandidate(AgentRun r,Actor actor,JsonNode args,boolean userAction){JsonNode selected=AgentRecruitment.select(r,args,repo.messages(r.id),repo.steps(r.id),userAction);JsonNode player=trade.read(r,actor,node(Json.map("resource","player","id",selected.path("playerId").asText())));((ObjectNode)selected).put("direction",AgentRecruitment.eligible(r,player));return selected;}
 private void reorderQueue(AgentRun run,JsonNode selected){
  ObjectNode queue=AgentTransferQueue.current(run,repo.steps(run.id));if(queue==null)return;String id=selected.path("playerId").asText(),text=AgentRecruitment.latestText(run,repo.messages(run.id));ArrayNode rows=Json.MAPPER.createArrayNode();JsonNode chosen=null;
  for(JsonNode entry:queue.path("entries"))if(id.equals(entry.path("playerId").asText())&&"PENDING".equals(entry.path("status").asText()))chosen=entry;
  if(chosen==null){if(queue.path("entries").size()>1&&AgentTransferQueue.pending(queue)!=null)throw AgentMandate.denied("新对象不在当前交易清单中，请先明确取消或调整整组目标");queue.remove("remainingCashLimitGBP");queue.put("sourceReportId",selected.path("sourceReportId").asText());chosen=Json.MAPPER.createObjectNode().put("playerId",id).put("playerName",selected.path("playerName").asText()).put("status","PENDING");queue.putArray("entries");}rows.add(chosen);
  boolean only=java.util.regex.Pattern.compile("其他.*(?:不要|取消)|取消其他").matcher(text).find()||!text.contains("先")&&java.util.regex.Pattern.compile("只买|只要|只选").matcher(text).find();
  for(JsonNode entry:queue.path("entries"))if(entry!=chosen){ObjectNode row=entry.deepCopy();if(only&&"PENDING".equals(row.path("status").asText()))row.put("status","REMOVED");rows.add(row);}queue.set("entries",rows);if(only){java.math.BigDecimal remaining=java.math.BigDecimal.ZERO;boolean known=true;for(JsonNode row:rows)if("PENDING".equals(row.path("status").asText())){if(!row.path("proposal").path("requirements").hasNonNull("maxCashCommitment"))known=false;else remaining=remaining.add(AgentMandate.money(row.path("proposal").path("requirements"),"maxCashCommitment"));}if(known)queue.put("remainingCashLimitGBP",AgentDelegation.money(remaining));}queue.put("plannedAtUserSequence",0);step(run,"transfer_queue",Json.MAPPER.createObjectNode(),queue,"SUCCEEDED");
 }
 private JsonNode delegateTrade(AgentRun run,Actor actor,JsonNode args){
  AgentSafety.writable(run,repo.messages(run.id));String quote=Requests.text(args,"sourceQuote"),latest=AgentRecruitment.latestText(run,repo.messages(run.id));if(quote.length()<2||!latest.contains(quote))throw AgentMandate.denied("委托须引用本轮用户原话");
  ObjectNode queue=AgentTransferQueue.current(run,repo.steps(run.id));JsonNode selected=AgentRecruitment.current(run,repo.steps(run.id));if(selected==null)throw AgentMandate.denied("先选定球员，再拟定谈判方案");
  ObjectNode terms=run.requirementsJson!=null?(ObjectNode)AgentModelGateway.parse(run.requirementsJson):AgentDelegation.empty(run,queue==null?"UNSPECIFIED":"BUY",quote);
  if(!AgentDelegation.requested(latest)&&!(queue!=null&&run.requirementsSequence==run.lastUserSequence&&terms.path("unresolved").size()==0))throw AgentMandate.denied("只有用户委托拟定条件，或已完整指定整组条件，才可生成谈判方案；不能把资料或普通继续当作委托");
  if(queue!=null&&queue.path("plannedAtUserSequence").asInt()==run.lastUserSequence){queue.remove("text");return queue;}
  if(queue==null){queue=Json.MAPPER.createObjectNode();queue.put("kind","TRANSFER_QUEUE").put("saveId",run.lineupId).put("scenarioId",run.scenarioId).put("clubId",run.clubId).put("sourceReportId",selected.path("sourceReportId").asText());queue.putArray("entries").addObject().put("playerId",selected.path("playerId").asText()).put("playerName",selected.path("playerName").asText()).put("status","PENDING");}
  JsonNode context=trade.read(run,actor,node(Json.map("resource","context")));java.math.BigDecimal available=AgentDelegation.decimal(context.path("finance").path("availableBudget")),weight=java.math.BigDecimal.ZERO;Map<String,JsonNode> players=new LinkedHashMap<String,JsonNode>();Map<String,java.math.BigDecimal> weights=new LinkedHashMap<String,java.math.BigDecimal>();
  boolean many=queue.path("entries").size()>1;if(many&&!"BUY".equals(terms.path("operation").asText()))throw AgentMandate.denied("这份多球员清单是买入任务；变更交易类型请先明确单个目标");
  for(JsonNode entry:queue.path("entries"))if("PENDING".equals(entry.path("status").asText())){String id=entry.path("playerId").asText();JsonNode p=trade.read(run,actor,node(Json.map("resource","player","id",id)));JsonNode registration=p.path("registration");if(!registration.hasNonNull("reservedOfferId"))AgentRecruitment.eligible(run,p);else {boolean ours=false;for(AgentOfferContinuity.Created old:AgentOfferContinuity.created(repo.steps(run.id)))if(registration.path("reservedOfferId").asText().equals(old.id)&&id.equals(old.player))ours=true;if(!ours)throw AgentMandate.denied("目标球员已被其他交易占用，请调整清单");}players.put(id,p);java.math.BigDecimal w=AgentDelegation.decimal(p.path("negotiationGuide").path(terms.path("operation").asText().startsWith("LOAN_")?"loanReferenceGBP":"permanentReferenceGBP")).multiply(new java.math.BigDecimal("1.25"));for(String fee:new String[]{"signingFee","agentFee"})if(!AgentDelegation.missing(terms,fee))w=w.add(AgentMandate.money(terms,fee));weights.put(id,w);weight=weight.add(w);}
  if(players.isEmpty())throw AgentMandate.denied("清单中的交易已经全部处理，不能重复创建");
  java.math.BigDecimal cap=AgentDelegation.missing(terms,"maxCashCommitment")?weight.min(available):AgentMandate.money(terms,"maxCashCommitment").min(available);
  if(many&&queue.has("remainingCashLimitGBP")){String revised=AgentTradeClarification.value("maxCashCommitment",latest);cap=(revised==null?AgentDelegation.decimal(queue.path("remainingCashLimitGBP")):new java.math.BigDecimal(revised).subtract(AgentTransferQueue.consumed(queue)).max(java.math.BigDecimal.ZERO)).min(available);}
  queue.put("totalCashLimitGBP",AgentDelegation.money(cap.add(AgentTransferQueue.consumed(queue)))).put("remainingCashLimitGBP",AgentDelegation.money(cap)).put("plannedAtUserSequence",run.lastUserSequence);java.math.BigDecimal assigned=java.math.BigDecimal.ZERO;int index=0;ArrayNode texts=Json.MAPPER.createArrayNode();
  for(JsonNode entry:queue.path("entries"))if("PENDING".equals(entry.path("status").asText())){String id=entry.path("playerId").asText();java.math.BigDecimal allocation=++index==players.size()?cap.subtract(assigned):weight.signum()==0?java.math.BigDecimal.ZERO:cap.multiply(weights.get(id)).divide(weight,2,java.math.RoundingMode.DOWN);assigned=assigned.add(allocation);ObjectNode input=terms.deepCopy();if(many&&!id.equals(selected.path("playerId").asText())&&entry.path("proposal").path("requirements").isObject())input=entry.path("proposal").path("requirements").deepCopy();if(many)input.put("maxCashCommitment",AgentDelegation.money(allocation));ObjectNode proposal=AgentDelegation.proposal(run,input,context,players.get(id),latest,allocation);if(many)((ObjectNode)proposal.path("requirements")).put("maxCashCommitment",AgentDelegation.money(allocation));AgentRun validation=new AgentRun();validation.lastUserSequence=run.lastUserSequence;AgentMandate.validate(proposal.path("requirements"),validation,repo.messages(run.id));((ObjectNode)entry).set("proposal",proposal);texts.add(entry.path("playerName").asText()+"：支出上限 "+AgentTradeFacts.amount(proposal.path("requirements").path("maxCashCommitment"))+"，年薪上限 "+AgentTradeFacts.amount(proposal.path("requirements").path("maxAnnualSalary")));}
  JsonNode next=AgentTransferQueue.pending(queue);ObjectNode mandate=next.path("proposal").path("requirements").deepCopy();AgentRecruitment.mandate(run,mandate,repo.steps(run.id));run.requirementsJson=mandate.toString();run.requirementsSequence=run.lastUserSequence;
  List<String> lines=new ArrayList<String>();for(JsonNode text:texts)lines.add(text.asText());queue.put("text","我会按项目数据拟定并推进谈判。"+String.join("；",lines)+"。"+(many?"整组剩余支出合计不超过 "+AgentTradeFacts.amount(queue.path("remainingCashLimitGBP"))+"，按清单逐笔办理。":"")+"未指定的合同拟定3年、主力定位、签字费和经纪费0；已明确条件保持原值。每笔成交前都等你最终确认。");return queue;
 }
 private void advanceQueue(AgentRun run,AgentApproval approval){
  if(!"settle".equals(approval.action))return;ObjectNode queue=AgentTransferQueue.current(run,repo.steps(run.id));if(queue==null)return;JsonNode selected=AgentRecruitment.current(run,repo.steps(run.id));if(selected==null)return;
  for(JsonNode e:queue.path("entries"))if(selected.path("playerId").asText().equals(e.path("playerId").asText())&&"PENDING".equals(e.path("status").asText())){((ObjectNode)e).put("status","COMPLETED").put("offerId",approval.targetId);if(e.path("proposal").isObject()){((ObjectNode)e).put("consumedAllocationGBP",e.path("proposal").path("requirements").path("maxCashCommitment").asText());queue.put("remainingCashLimitGBP",AgentDelegation.money(AgentDelegation.decimal(queue.path("remainingCashLimitGBP")).subtract(AgentMandate.money(e.path("proposal").path("requirements"),"maxCashCommitment")).max(java.math.BigDecimal.ZERO)));}}
  queue.remove("text");step(run,"queue_advanced",node(Json.map("approvalId",approval.id)),queue,"SUCCEEDED");JsonNode next=AgentTransferQueue.pending(queue);if(next==null)return;
  step(run,"queue_selected",Json.MAPPER.createObjectNode(),AgentTransferQueue.selection(run,queue,next),"SUCCEEDED");run.stepsThisTurn=0;
  if(queue.path("plannedAtUserSequence").asInt()==run.lastUserSequence&&next.path("proposal").path("requirements").isObject()){run.requirementsJson=next.path("proposal").path("requirements").toString();run.requirementsSequence=run.lastUserSequence;run.status="READY";note(run,"继续处理清单中的 "+next.path("playerName").asText()+"，沿用这名球员的已分配预算。下一笔仍需单独确认。");}else {run.requirementsJson=null;run.requirementsSequence=0;run.status="WAITING_INPUT";note(run,"清单还保留 "+next.path("playerName").asText()+"。条件已更新，下一笔须重新核对整组预算。");}
 }
 private ObjectNode snapshot(AgentRun run,Actor actor,String action,String target){ObjectNode snap=trade.snapshot(run,actor,action,target);JsonNode selected=AgentRecruitment.current(run,repo.steps(run.id));if("settle".equals(action)&&AgentPurchaseRight.bound(selected)){if(!AgentPurchaseRight.ownsOffer(repo.steps(run.id),target)){snap.set("executionBlocker",node(Json.map("message","该报价不是本购买任务创建的，不能串用其他谈判的条件")));return snap;}ObjectNode state=trade.purchaseRightState(run,actor,selected,target);snap.set("purchaseRight",state);if(!state.path("available").asBoolean())snap.set("executionBlocker",node(Json.map("message",state.path("reason"))));}return snap;}
 private JsonNode confirmation(AgentRun r,Actor actor,String action,String target){ObjectNode snapshot=snapshot(r,actor,action,target);if(snapshot.has("executionBlocker")){invalidate(r);r.status="WAITING_INPUT";note(r,"尚未生成确认卡，原交易条件保留。"+snapshot.path("executionBlocker").path("message").asText());return node(Json.map("status",r.status,"blocked",snapshot.path("executionBlocker")));}AgentApproval a=new AgentApproval();a.id=uuid();a.runId=r.id;a.ownerId=actor.id;a.action=action;a.targetId=target;a.status="PENDING";a.snapshotJson=snapshot.toString();a.snapshotHash=Passwords.digest(Json.canonical(snapshot));a.payloadJson=snapshot.path("command").toString();a.createdAt=System.currentTimeMillis();a.expiresAt=a.createdAt+15*60*1000;repo.save(a);r.pendingApprovalId=a.id;r.status="WAITING_CONFIRMATION";return node(Json.map("approvalId",a.id,"status",r.status,"expiresAt",a.expiresAt,"snapshot",snapshot));}
 public void finish(String id,String lease,Actor actor,AgentModelGateway.Reply reply,JsonNode external){
  AgentRun r=owned(id,actor,true);if(!active(r,lease))return;
  if(!AgentProviders.fingerprint(settings(actor)).equals(r.settingsFingerprint)){invalidate(r);r.status="PAUSED";note(r,"模型配置发生变化，本轮回复未执行，请继续任务。");return;}
  AgentSafety.reply(reply);ObjectNode assistant=reply.message;JsonNode calls=assistant.path("tool_calls");boolean handoff=AgentRecruitment.current(r,repo.steps(id))!=null,scouting=!handoff&&(AgentScoutingContext.active(r,repo.steps(id),calls)||AgentScoutingContext.requested(r,repo.messages(id)));boolean tradeExplanation=AgentTradeFacts.requested(r,repo.messages(id));
  String userText=AgentRecruitment.latestText(r,repo.messages(id));
  if(tradeExplanation||calls.size()==1&&"trade_explain".equals(calls.get(0).path("function").path("name").asText()))assistant=AgentScoutingContext.retext(assistant,"");
  if(tradeExplanation&&!scouting&&calls.size()==0){
   ObjectNode blocked=assistant.deepCopy();blocked.put("clarificationRejected",true).put("content","交易解释须调用trade_explain，不能以普通文字结束。具体交易须先读取实际报价再用OFFER和offerId；只解释资金及规则才用CONTEXT。只读请求不得写报价、修改授权或成交。");message(r,"assistant",null,blocked,null);step(r,"trade_explanation_gate",Json.MAPPER.createObjectNode(),node(Json.map("code","VERIFIED_TRADE_EXPLANATION_REQUIRED","businessWrites",false)),"FAILED");r.inputTokens+=reply.inputTokens;r.outputTokens+=reply.outputTokens;r.stepsThisTurn++;
   int rejected=0;for(AgentStep step:repo.steps(id))if(step.sequenceNumber>r.lastUserSequence&&"trade_explanation_gate".equals(step.toolName))rejected++;r.status=rejected>=3?"PAUSED":"READY";if(rejected>=3)note(r,"模型未能生成可核对的交易说明，任务已暂停；原条件保留，尚未执行交易。");r.leaseId=null;r.leaseUntil=0;return;
  }
  String requestedSeason=AgentRealStatistics.explicitSeason(AgentRecruitment.latestText(r,repo.messages(id)));
  if(calls.size()==0&&requestedSeason!=null&&!cloud.football.ingestion.real.RealIds.SEASON.equals(requestedSeason)&&AgentRealStatistics.requested(AgentRecruitment.latestText(r,repo.messages(id)))){
   ObjectNode availabilityArgs=Json.MAPPER.createObjectNode();availabilityArgs.put("mode","QUERY").put("seasonId",requestedSeason);JsonNode availability=realStatistics.read(r,actor,availabilityArgs);ObjectNode wire=AgentProjectAnswers.canonical(availability);message(r,"assistant",wire.path("content").asText(),wire,null);step(r,"verified_real_season",availabilityArgs,availability,"SUCCEEDED");r.inputTokens+=reply.inputTokens;r.outputTokens+=reply.outputTokens;r.stepsThisTurn++;r.status="WAITING_INPUT";r.leaseId=null;r.leaseUntil=0;r.updatedAt=System.currentTimeMillis();repo.flush();return;
  }
  boolean factualQuestion=AgentDialogue.factQuestion(r,repo.messages(id),repo.steps(id));
  if(calls.size()>0)assistant=AgentScoutingContext.retext(assistant,"");
  if(calls.size()==0&&(AgentRealStatistics.requested(userText)||AgentContractSearch.requested(userText)||factualQuestion||scouting&&(AgentScoutingContext.latest(r,repo.steps(id),true)==null||AgentScoutingContext.combinedRequest(userText)&&AgentScoutingContext.currentReport(r,repo.steps(id),"candidates")==null))){answerGate(r,reply,factualQuestion);return;}
  if(scouting&&calls.size()==0){ScoutingAnswer answer=scoutingAnswer(r,actor,AgentScoutingContext.latest(r,repo.steps(id),true),userText);assistant=AgentScoutingContext.canonical(answer.text(),answer.report);}
  if(handoff&&calls.size()==0&&AgentTradeClarification.gate(r,repo.messages(id))){
   ObjectNode missing=AgentTradeClarification.missingQuestion(r,repo.messages(id),repo.steps(id));
   if(missing!=null){note(r,missing.path("text").asText());step(r,"verified_missing_terms",Json.MAPPER.createObjectNode(),missing,"SUCCEEDED");r.inputTokens+=reply.inputTokens;r.outputTokens+=reply.outputTokens;r.stepsThisTurn++;r.status="WAITING_INPUT";r.leaseId=null;r.leaseUntil=0;return;}
   JsonNode failed=AgentTradeClarification.state(r,repo.steps(id)).path("latestFailedTrade");
   if(failed.hasNonNull("blockedStepId")){
    ObjectNode args=Json.MAPPER.createObjectNode();args.putArray("missingFields");args.putArray("conflicts");args.put("blockedStepId",failed.path("blockedStepId").asText());JsonNode question=null;
    try{question=AgentTradeClarification.question(r,args,repo.messages(id),repo.steps(id));}catch(DomainException invalidReference){/* Keep the ordinary clarification gate for stale or parameter errors. */}
    if(question!=null){note(r,question.path("text").asText());step(r,"verified_trade_blocker",args,question,"SUCCEEDED");r.inputTokens+=reply.inputTokens;r.outputTokens+=reply.outputTokens;r.stepsThisTurn++;r.status="WAITING_INPUT";r.leaseId=null;r.leaseUntil=0;return;}
   }
   ObjectNode blocked=assistant.deepCopy();blocked.put("rejectedText",blocked.path("content").asText()).put("clarificationRejected",true).put("content","服务器已拦截无依据的普通文字结束。先set_requirements完整提取本轮条件；用户委托你决定时调用delegate_trade拟定，不要重复追问。条件齐全则工具推进；确有未委托的缺失或冲突才clarify_trade。不要再次征求开始授权，不能自行改条件或跳过最终确认。");
   message(r,"assistant",null,blocked,null);step(r,"clarification_gate",Json.MAPPER.createObjectNode(),node(Json.map("code","STRUCTURED_CLARIFICATION_REQUIRED","businessWrites",false)),"FAILED");r.inputTokens+=reply.inputTokens;r.outputTokens+=reply.outputTokens;r.stepsThisTurn++;
   int rejected=0;List<AgentStep> attempts=repo.steps(id);long currentStart=AgentTransferQueue.startSequence(r,attempts);for(AgentMessage m:repo.messages(id))if("system".equals(m.role))currentStart=Math.max(currentStart,m.sequenceNumber);for(AgentStep step:attempts)if(step.sequenceNumber>currentStart&&"clarification_gate".equals(step.toolName))rejected++;
   r.status=rejected>=3?"PAUSED":"READY";if(rejected>=3)note(r,"模型未能按已记录条件继续推进，任务已暂停；原条件保留，尚未成交。可以检查操作记录后继续。");r.leaseId=null;r.leaseUntil=0;return;
  }
  if(handoff&&calls.size()==0&&!AgentScoutingContext.trading(r))assistant.put("recruitmentQuestion",true);message(r,"assistant",assistant.path("content").asText(),assistant,null);r.inputTokens+=reply.inputTokens;r.outputTokens+=reply.outputTokens;r.stepsThisTurn++;

  if(calls.size()==0){r.status="WAITING_INPUT";r.leaseId=null;r.leaseUntil=0;if(r.pendingApprovalId==null&&java.util.regex.Pattern.compile("(?:已经?|现已)[^。！？；.;!?未不无\\n]{0,12}(?:生成|准备|创建)[^。！？；.;!?未不无\\n]{0,10}(?:最终)?确认卡").matcher(assistant.path("content").asText()).find())note(r,"尚未生成有效确认卡，本轮没有成交或付款。需要执行时请先明确交易条件；只有你确认有效卡片后才会执行。");return;}
  if(calls.size()!=1){for(JsonNode c:calls)toolMessage(r,c,node(Json.map("error","每轮只允许一个工具调用；本轮未执行任何动作")));r.status="READY";r.leaseId=null;return;}
  JsonNode call=calls.get(0);String name=call.path("function").path("name").asText();JsonNode args=AgentModelGateway.parse(call.path("function").path("arguments").asText());JsonNode result;ScoutingAnswer scoutingReport=null;String scoutingQuestion=null;JsonNode tradeReport=null,questionReport=null;
  if("trade_read".equals(name)){ObjectNode queued=AgentTransferQueue.current(r,repo.steps(id));if(queued!=null&&queued.path("selectedAtUserSequence").asInt()==r.lastUserSequence&&AgentScoutingContext.kind(args.path("resource").asText()))throw AgentMandate.denied("用户已选定清单，直接读取player/context核对当前资料，不重新排名或覆盖目标；缺少整组条件才澄清，有委托用delegate_trade");args=AgentScoutingContext.metricContext(r,AgentScoutingContext.bindReference(r,args,repo.messages(id),repo.steps(id)),repo.steps(id));result=trade.read(r,actor,args);}
  else if("trade_explain".equals(name)){String latestText=AgentRecruitment.latestText(r,repo.messages(id));if(AgentFollowupFacts.statusRequested(latestText)&&!"FOLLOWUPS".equals(args.path("mode").asText()))throw new DomainException("AGENT_CLARIFICATION_REQUIRED","用户要求实际后续状态，必须用FOLLOWUPS，不能用CONTEXT资金说明或OFFER报价方案代替");JsonNode next=AgentFollowupFacts.collection(latestText)?AgentFollowupFacts.continuation(r,repo.steps(id)):null;if(next!=null&&(!"FOLLOWUPS".equals(args.path("mode").asText())||!AgentFollowupCards.filters(next).equals(AgentFollowupCards.filters(args))||next.path("page").asInt()!=args.path("page").asInt(1)||args.has("targetId")))throw new DomainException("AGENT_CLARIFICATION_REQUIRED","清单未完成，继续使用参数 "+next.toString());if(AgentTradeFacts.specific(r,repo.messages(id))&&!Arrays.asList("OFFER","FOLLOWUPS").contains(args.path("mode").asText()))throw new DomainException("AGENT_CLARIFICATION_REQUIRED","用户要求解释具体交易，须使用OFFER或FOLLOWUPS读取实际目标，不能只给通用规则");if("FOLLOWUPS".equals(args.path("mode").asText())&&args.has("targetId")&&AgentFollowupFacts.collection(AgentRecruitment.latestText(r,repo.messages(id))))throw new DomainException("AGENT_CLARIFICATION_REQUIRED","用户要求多个后续事项，须省略targetId读取对应类型清单；不能只解释一项。有多页时按页继续，不能把一页当全部");tradeReport=trade.explain(r,actor,args);result=tradeReport;JsonNode followups=tradeReport.path("basis").path("followups");boolean more=followups.isObject()&&AgentFollowupFacts.collection(AgentRecruitment.latestText(r,repo.messages(id)))&&AgentFollowupFacts.continuationAfter(r,repo.steps(id),args,tradeReport)!=null;if(!more&&!AgentTradeFacts.continueTrading(r,repo.messages(id)))r.status="WAITING_INPUT";}
  else if("answer_question".equals(name)){questionReport=answers.answer(r,actor,args);result=questionReport;r.status="WAITING_INPUT";}
  else if("query_real_statistics".equals(name)){result=realStatistics.read(r,actor,args,AgentRecruitment.latestText(r,repo.messages(id)),repo.steps(id));if(!"METRICS".equals(args.path("mode").asText())){questionReport=result;r.status="WAITING_INPUT";}}
  else if("search_contracts".equals(name)){questionReport=answers.searchContracts(r,actor,args,repo.messages(id),repo.steps(id));result=questionReport;r.status="WAITING_INPUT";}
  else if("recruitment_select".equals(name)){result=selectCandidate(r,actor,args,false);reorderQueue(r,result);}
  else if("delegate_trade".equals(name)){result=delegateTrade(r,actor,args);scoutingQuestion=result.path("text").asText(null);}
  else if("clarify_trade".equals(name)){result=AgentTradeClarification.question(r,args,repo.messages(id),repo.steps(id));r.status="WAITING_INPUT";scoutingQuestion=result.path("text").asText();}
  else if("scouting_reply".equals(name)){
   if(factualQuestion&&"CLARIFY".equals(args.path("mode").asText()))throw new DomainException("AGENT_TOOL_ARGUMENTS","这是当前资料追问，不是重新选人的请求；请用answer_question回答所问字段，指代沿用历史对象，不要询问选人目标。");
   if(handoff&&"CLARIFY".equals(args.path("mode").asText()))throw AgentMandate.denied("选定对象后请用clarify_trade核对具体缺失条件，不能用通用球探问题重复询问");
   String mode=Requests.text(args,"mode");
   if("CLARIFY".equals(mode)){if(args.has("reportId"))throw new DomainException("INVALID_INPUT","澄清问题不使用历史报告");String question=Requests.text(args,"questionKind");if("METRIC".equals(question))scoutingQuestion=AgentScoutingMetrics.clarify(Requests.text(args,"metricGroup"));else{if(args.has("metricGroup"))throw new DomainException("INVALID_INPUT","metricGroup仅用于METRIC澄清");scoutingQuestion=AgentScoutingFacts.clarify(question);}result=node(Json.map("clarification",true,"questionKind",question,"metricGroup",args.path("metricGroup"),"latestUserSequence",r.lastUserSequence));}
   else if("EXPLAIN".equals(mode)){if(handoff&&AgentTradeClarification.gate(r,repo.messages(id)))throw new DomainException("AGENT_TOOL_ARGUMENTS","用户已经选定交易对象，请保留原文条件并登记需求，不能以球探报告结束交易任务");if(args.has("questionKind")||args.has("metricGroup"))throw new DomainException("INVALID_INPUT","解释报告不接受澄清问题");AgentScoutingContext.Selection selected=AgentScoutingContext.latest(r,repo.steps(id),true);String reportId=Requests.text(args,"reportId");if(selected==null||!reportId.equals(selected.report.path("reportId").asText()))throw new DomainException("AGENT_SCOUTING_STALE","只能解释本轮最新报告，请重新查询并使用其reportId");scoutingReport=scoutingAnswer(r,actor,selected,userText);result=node(Json.map("verified",true,"reportId",scoutingReport.report.path("reportId"),"latestUserSequence",r.lastUserSequence,"explanation",scoutingReport.explanation));}
   else throw new DomainException("INVALID_INPUT","解释模式须为EXPLAIN或CLARIFY");r.status="WAITING_INPUT";
  }
  else if("set_requirements".equals(name)){if(r.requirementsJson==null||r.requirementsSequence!=r.lastUserSequence||AgentModelGateway.parse(r.requirementsJson).path("unresolved").size()>0)args=AgentOptionalTerms.bind(args,repo.messages(id));AgentMandate.validate(args,r,repo.messages(id));AgentPurchaseRight.authorization(r,args,AgentRecruitment.current(r,repo.steps(id)),repo.messages(id));AgentRecruitment.mandate(r,args,repo.steps(id));if(r.requirementsJson==null||r.requirementsSequence!=r.lastUserSequence||AgentModelGateway.parse(r.requirementsJson).path("unresolved").size()>0){r.requirementsJson=args.toString();r.requirementsSequence=r.lastUserSequence;}result=node(Json.map("recorded",true,"unresolved",args.path("unresolved")));}
  else if("prepare_trade".equals(name)){AgentSafety.writable(r,repo.messages(id));AgentRecruitment.guard(r,repo.steps(id));AgentTransferQueue.guard(r,repo.steps(id));JsonNode selectedRight=AgentRecruitment.current(r,repo.steps(id));if(AgentPurchaseRight.bound(selectedRight)&&!"create".equals(args.path("operation").asText())&&!AgentPurchaseRight.ownsOffer(repo.steps(id),args.path("offerId").asText()))throw AgentRecruitment.clarify("该报价不是本购买任务创建的，请回到原任务操作，不能串用其他谈判的条件");if(AgentPurchaseRight.bound(selectedRight)&&!Arrays.asList("cancel","withdraw").contains(args.path("operation").asText())){ObjectNode state=trade.purchaseRightState(r,actor,selectedRight,args.path("offerId").asText(null));if(!state.path("available").asBoolean())throw AgentRecruitment.clarify(state.path("reason").asText());if(state.has("fixedFeeGBP")&&new java.math.BigDecimal(state.path("fixedFeeGBP").asText()).compareTo(AgentMandate.money(AgentMandate.ready(r),"maxCashCommitment"))>0)throw new DomainException("INSUFFICIENT_BUDGET","总现金预算低于已约定回购转会费；不能擅自提高预算或改低固定价格");}if("create".equals(args.path("operation").asText()))for(AgentOfferContinuity.Created old:AgentOfferContinuity.created(repo.steps(id))){JsonNode existing=trade.read(r,actor,node(Json.map("resource","offer","id",old.id)));if(AgentOfferContinuity.active(existing.path("status").asText()))throw AgentRecruitment.clarify("本对话已有未结束报价"+old.id+"；同一对象应调整原报价，换人后先取消旧报价并释放占用，不能重复创建");AgentOfferContinuity.retry(r,args,old,repo.messages(id));}JsonNode previous=AgentOfferContinuity.cancellation(r,args,repo.steps(id));String key="agent-"+r.id.substring(6)+"-"+r.nextSequence;if((negotiations!=null&&negotiations.reconnect(r,actor,args))||useBuyNegotiation(r,args,previous)){result=Json.MAPPER.valueToTree(negotiations.forwardFromAgent(r,actor,args));r.status="WAITING_INPUT";note(r,"已进入买入谈判。可以查看代谈进度、亲自谈或中途接管；成交前仍由你确认。");}else result=previous==null?trade.prepare(r,actor,args,key):trade.cancelSuperseded(r,actor,args,key,previous);}
  else if("request_confirmation".equals(name)){
   AgentSafety.writable(r,repo.messages(id));AgentRecruitment.guard(r,repo.steps(id));AgentTransferQueue.guard(r,repo.steps(id));String action=Requests.text(args,"action"),target=AgentTradeTools.id(args,"targetId");Object managed=negotiations==null?null:negotiations.reviewForAgent(r,actor,target);if(managed!=null){result=node(managed);r.status="WAITING_INPUT";note(r,"请在买入谈判中核对当前方案并最终确认。原报价和条件保留，尚未成交。");}else result=confirmation(r,actor,action,target);
  }else if("web_search".equals(name)||"web_fetch".equals(name)){
   if(external==null)throw new DomainException("AGENT_PROVIDER_ERROR","搜索未返回结果");result=external;for(JsonNode e:external.path("evidence")){AgentEvidence evidence=new AgentEvidence();evidence.id=uuid();evidence.runId=id;evidence.sourceType="EXTERNAL_UNVERIFIED";evidence.url=e.path("url").asText();evidence.title=e.path("title").asText();evidence.publishedAt=AgentModelGateway.clip(e.path("publishedAt").asText(),80);evidence.content=e.path("content").asText();evidence.retrievedAt=System.currentTimeMillis();repo.save(evidence);}
  }else throw new DomainException("FORBIDDEN","模型请求了未开放的能力");
  step(r,name,args,result,"SUCCEEDED");
  if("trade_read".equals(name)&&"candidates".equals(args.path("resource").asText())&&AgentRecruitment.current(r,repo.steps(id))==null){JsonNode named=AgentRecruitment.namedCurrent(r,repo.messages(id),repo.steps(id));if(named!=null){ObjectNode select=Json.MAPPER.createObjectNode().put("playerId",named.path("id").asText()).put("sourceQuote",AgentRecruitment.latestText(r,repo.messages(id)));JsonNode selected=selectCandidate(r,actor,select,false);step(r,"recruitment_select",select,selected,"SUCCEEDED");}}
  toolMessage(r,call,result);
  if(!handoff&&"trade_read".equals(name)&&AgentScoutingContext.completeCombinedRead(userText,result)){
   scoutingReport=scoutingAnswer(r,actor,AgentScoutingContext.currentReport(r,repo.steps(id),"candidates"),userText);
   r.status="WAITING_INPUT";
  }
  if(questionReport!=null){ObjectNode wire=AgentProjectAnswers.canonical(questionReport);message(r,"assistant",wire.path("content").asText(),wire,null);}if(tradeReport!=null){ObjectNode wire=AgentTradeFacts.canonical(tradeReport);message(r,"assistant",wire.path("content").asText(),wire,null);}if(scoutingReport!=null)message(r,"assistant",scoutingReport.text(),AgentScoutingContext.canonical(scoutingReport.text(),scoutingReport.report),null);if(scoutingQuestion!=null){ObjectNode wire=Json.MAPPER.createObjectNode();wire.put("role","assistant").put("content",scoutingQuestion).put("scoutingQuestion",args.path("questionKind").asText());message(r,"assistant",scoutingQuestion,wire,null);}if("RUNNING".equals(r.status))r.status="READY";r.leaseId=null;r.leaseUntil=0;r.updatedAt=System.currentTimeMillis();repo.flush();
 }
 private boolean useBuyNegotiation(AgentRun r,JsonNode args,JsonNode previous){
  if(negotiations==null)return false;if(negotiations.hasForRun(r))return true;
  if(previous!=null||!"create".equals(args.path("operation").asText()))return false;
  JsonNode m=AgentMandate.ready(r);if(!"BUY".equals(m.path("operation").asText())||m.path("allowedPlayerIds").size()!=1||m.path("allowClauses").asBoolean())return false;
  ObjectNode q=AgentTransferQueue.current(r,repo.steps(r.id));if(q!=null&&q.path("entries").size()!=1)return false;
  JsonNode selection=AgentRecruitment.current(r,repo.steps(r.id));return selection==null||!"PURCHASE_RIGHT".equals(selection.path("sourceKind").asText());
 }
 public void failed(String id,String lease,Actor actor,AgentModelGateway.Reply reply,String code,String hint){failed(id,lease,actor,reply,code,hint,0,0);}
 public void failed(String id,String lease,Actor actor,AgentModelGateway.Reply reply,String code,String hint,long retryAt,int httpStatus){
  AgentRun r=owned(id,actor,true);if(!active(r,lease))return;JsonNode error=node(Json.map("error",Json.map("code",code,"message",hint,"retryAt",retryAt,"httpStatus",httpStatus,"settingsFingerprint",r.settingsFingerprint),"committed",false));
  if(reply!=null&&reply.message.path("tool_calls").size()==1){ObjectNode assistant=AgentTradeFacts.requested(r,repo.messages(id))||"trade_explain".equals(reply.message.path("tool_calls").path(0).path("function").path("name").asText())||AgentScoutingContext.active(r,repo.steps(id),reply.message.path("tool_calls"))||AgentScoutingContext.requested(r,repo.messages(id))?AgentScoutingContext.retext(reply.message,""):reply.message;message(r,"assistant",assistant.path("content").asText(),assistant,null);JsonNode c=reply.message.path("tool_calls").get(0);step(r,c.path("function").path("name").asText(),AgentModelGateway.parse(c.path("function").path("arguments").asText()),error,"FAILED");toolMessage(r,c,error);r.inputTokens+=reply.inputTokens;r.outputTokens+=reply.outputTokens;r.status="READY";r.stepsThisTurn++;}
  else {r.status="ERROR";step(r,"provider_request",node(Json.map("phase","model")),error,"FAILED");note(r,hint+"。原交易条件和已有记录保留，处理后可手动继续。");}
  if(AgentProviderFailure.stops(code)){r.status="ERROR";if(reply!=null)note(r,hint+"。本轮自动调用已停止，原条件保留，处理后可手动继续。");}
  if("AGENT_TOOL_ARGUMENTS".equals(code)){
   long since=r.lastUserSequence;for(AgentMessage m:repo.messages(id))if("system".equals(m.role))since=Math.max(since,m.sequenceNumber);
   int attempts=0;for(AgentStep s:repo.steps(id))if(s.sequenceNumber>since&&"FAILED".equals(s.status)&&s.resultJson!=null&&code.equals(AgentModelGateway.parse(s.resultJson).path("error").path("code").asText()))attempts++;
   if(attempts>=3){r.status="PAUSED";note(r,"查询参数连续整理失败，已暂停。你的问题和条件已保留，可以继续重试或补充说明。");}
  }
  if("FORBIDDEN".equals(code)){r.status="PAUSED";note(r,"本轮操作被拒绝，已停止重试，原条件和进度保留："+hint);}
  if("AGENT_SECURITY_BLOCKED".equals(code)){r.status="PAUSED";note(r,"安全检查已拦截本轮请求，交易未执行："+hint);}
  r.leaseId=null;r.leaseUntil=0;r.updatedAt=System.currentTimeMillis();
 }
 public Object confirm(String id,String approval,Actor actor,boolean accept){
  AgentRun r=owned(id,actor,true);AgentApproval a=repo.approval(approval);if(a==null||!id.equals(a.runId)||!actor.id.equals(a.ownerId))throw new DomainException("NOT_FOUND","确认请求不存在");
  if(Arrays.asList("COMPLETED","ALREADY_COMPLETED").contains(a.status))return view(id,actor);
  if(!approval.equals(r.pendingApprovalId)||!"PENDING".equals(a.status)||!"WAITING_CONFIRMATION".equals(r.status))throw new DomainException("VERSION_CONFLICT","该确认已失效，请生成新的确认");
  if(!accept){a.status="REJECTED";invalidate(r);r.status="WAITING_INPUT";note(r,"已拒绝本次执行，现有报价保留。请告诉我需要如何调整。");return view(id,actor);}
  if(a.expiresAt<System.currentTimeMillis()){a.status="EXPIRED";r.pendingApprovalId=null;r.status="WAITING_INPUT";note(r,"确认已过期，尚未执行。请让我重新核对当前方案。");return view(id,actor);}
  String recovery=trade.recoveryStatus(r,actor,a.action,a.targetId);
  if("COMPLETED".equals(recovery)){a.status="ALREADY_COMPLETED";r.pendingApprovalId=null;r.status="COMPLETED";r.leaseId=null;r.leaseUntil=0;step(r,"recovered_concurrent_completion",node(Json.map("approvalId",a.id,"targetId",a.targetId)),node(Json.map("alreadyCompleted",true,"executedAgain",false)),"SUCCEEDED");note(r,"该操作已在另一会话或手动流程完成，本次没有再次执行。交易和资金以当前存档记录为准。");return view(id,actor);}
  if(!"PENDING".equals(recovery)){a.status="STALE";r.pendingApprovalId=null;r.status="WAITING_INPUT";note(r,"目标交易或待办状态已变化，旧确认失效，本次未执行。请重新核对方案。");return view(id,actor);}
  ObjectNode current=snapshot(r,actor,a.action,a.targetId);
  if(current.has("executionBlocker")){a.status="STALE";r.pendingApprovalId=null;r.status="WAITING_INPUT";note(r,"旧确认已失效，本次未执行，原交易条件保留。"+current.path("executionBlocker").path("message").asText());return view(id,actor);}
  if(!a.snapshotHash.equals(Passwords.digest(Json.canonical(current)))){a.status="STALE";r.pendingApprovalId=null;r.status="WAITING_INPUT";note(r,"条款、资金、归属或日期相关状态发生变化，旧确认已失效，尚未执行。请让我重新核对。");return view(id,actor);}
  JsonNode result=trade.commit(r,actor,a.action,a.targetId,current,"agent-confirm-"+a.id);a.status="COMPLETED";a.resultJson=result.toString();a.consumedAt=System.currentTimeMillis();r.pendingApprovalId=null;r.status="COMPLETED";r.leaseId=null;r.leaseUntil=0;
  step(r,"confirmed_"+a.action,node(Json.map("approvalId",a.id,"targetId",a.targetId)),result,"SUCCEEDED");note(r,"exercise_clause".equals(a.action)?"购买权申请已记录。本次没有付款，也没有改变球员归属；后续仍须另行谈判、签约并确认成交。":Arrays.asList("pay_obligation","settle_clause").contains(a.action)?"这笔付款已完成，余额、预留义务和付款记录已更新。球员归属及合同保持不变。":"return".equals(a.action)?"已按确认归还租借，效力球队及合同按原存档规则恢复。本次没有付款或退款，既有付款义务保留。":"已按你确认的方案执行完成。交易、资金和归属结果已写入当前存档，可在交易页面查看。");advanceQueue(r,a);repo.flush();return view(id,actor);
 }
}
