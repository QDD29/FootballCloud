// 用途：处理交易助手设置、会话与确认流程。
package cloud.football.service.agent;

import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.service.identity.IdentityServiceBean;
import cloud.football.service.support.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import javax.ejb.*;

/** Network calls never hold a database transaction or a scenario lock. */
@Stateless @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class AgentServiceBean {
 @EJB private BuyNegotiationService negotiations;
 @EJB private AgentStore store;
 @EJB private AgentModelGateway model;
 @EJB private IdentityServiceBean identity;
 public ApiResponse handle(ApiRequest request,Actor actor){
  Requests.authenticated(actor);if(request.path.startsWith("/agent/negotiations"))return negotiations.handle(request,actor);JsonNode body=Json.body(request);String[] p=request.path.split("/");Object result;
  if("/agent/settings".equals(request.path)){if("GET".equals(request.method))result=store.settingsView(actor);else{Requests.method(request,"PUT");result=store.write(null,null,actor,request.sessionToken,"settings",body);}}
  else if("/agent/settings/models".equals(request.path)){Requests.method(request,"POST");result=model.listModels(store.authorizedModelSettings(actor,request.sessionToken,body));revalidate(actor,request.sessionToken);}
  else if("/agent/settings/test".equals(request.path)){Requests.method(request,"POST");ArrayNode messages=Json.MAPPER.createArrayNode();messages.addObject().put("role","user").put("content","请只回复：连接成功");AgentModelGateway.Reply reply=model.complete(store.authorizedSettings(actor,request.sessionToken,body),"这是模型连接测试。不要调用工具。",messages,Json.MAPPER.createArrayNode());revalidate(actor,request.sessionToken);result=Json.map("connected",true,"reply",AgentModelGateway.clip(reply.message.path("content").asText(),300));}
  else if("/agent/followups".equals(request.path)){Requests.method(request,"GET");com.fasterxml.jackson.databind.node.ObjectNode args=Json.MAPPER.createObjectNode().put("mode","FOLLOWUPS");for(String key:new String[]{"targetKind","targetId","playerId","status","dueStatus"})if(request.parameter(key)!=null)args.put(key,request.parameter(key));String page=request.parameter("page");if(page!=null){try{args.put("page",Integer.parseInt(page));}catch(NumberFormatException bad){throw new DomainException("INVALID_INPUT","页码须为整数");}}result=store.followups(actor,request.parameter("lineupId"),args);}
  else if("/agent/followups/purchase".equals(request.path)){Requests.method(request,"POST");result=store.write(null,null,actor,request.sessionToken,"start_purchase",body);}
  else if("/agent/followups/prepare".equals(request.path)){Requests.method(request,"POST");result=store.write(null,null,actor,request.sessionToken,"prepare_followup",body);}
  else if("/agent/runs".equals(request.path)){if("GET".equals(request.method))result=store.list(actor,request.parameter("lineupId"));else{Requests.method(request,"POST");result=store.write(null,null,actor,request.sessionToken,"create",body);}}
  else if(p.length>=4&&"runs".equals(p[2])){
   String id=p[3];if(p.length==4){Requests.method(request,"GET");result=store.view(id,actor);}
   else {Requests.method(request,"POST");String action=p[4];
    if(p.length==5&&"messages".equals(action))result=store.write(id,null,actor,request.sessionToken,"messages",body);
    else if(p.length==5&&"step".equals(action)){advance(id,actor,request.sessionToken);result=store.view(id,actor);}
    else if(p.length==5&&java.util.Arrays.asList("pause","resume","takeover").contains(action))result=store.write(id,null,actor,request.sessionToken,action,body);
    else if(p.length==7&&"approvals".equals(action)&&java.util.Arrays.asList("confirm","reject").contains(p[6]))result=store.write(id,p[5],actor,request.sessionToken,p[6],body);
    else throw new DomainException("NOT_FOUND","Agent 接口不存在");
   }
  }else throw new DomainException("NOT_FOUND","Agent 接口不存在");
  return Json.ok(request,result);
 }
 private Actor revalidate(Actor before,String token){Actor current=Requests.authenticated(identity.resolve(token));if(!before.id.equals(current.id)||current.mustChangePassword)throw new DomainException("FORBIDDEN","当前登录状态已改变，本轮未执行");return current;}
 private void advance(String id,Actor actor,String token){
  AgentStore.Work work=store.authorizedClaim(id,actor,token);if(work==null)return;AgentModelGateway.Reply reply=null;
  try{reply=model.complete(work.settings,AgentTools.system()+"\n当前服务器执行状态（优先于历史记录）："+work.state+"。pendingApprovalId 为空表示没有有效确认卡片；不能让用户点击旧卡片，方案已准备好时须调用 request_confirmation 生成新卡片。",work.messages,AgentTools.schemas());revalidate(actor,token);AgentSafety.reply(reply);JsonNode external=null;
   if(reply.message.path("tool_calls").size()==1){JsonNode call=reply.message.path("tool_calls").get(0);String name=call.path("function").path("name").asText();if("web_search".equals(name)||"web_fetch".equals(name)){JsonNode safeArgs=store.authorizedWeb(id,actor,token,name,AgentModelGateway.parse(call.path("function").path("arguments").asText()));external=model.web(work.settings,name,safeArgs);}}
   store.authorizedFinish(id,work.lease,actor,token,reply,external);
  }catch(Exception error){DomainException domain=null;for(Throwable e=error;e!=null;e=e.getCause())if(e instanceof DomainException){domain=(DomainException)e;break;}
   // If the transaction committed but its response was lost, the cleared lease makes this a no-op.
   try{store.authorizedFailed(id,work.lease,actor,token,reply,domain==null?"AGENT_EXECUTION_FAILED":domain.code,domain==null?"本轮执行失败，请重新读取交易状态后继续":domain.getMessage(),domain instanceof AgentProviderFailure?((AgentProviderFailure)domain).retryAt:0,domain instanceof AgentProviderFailure?((AgentProviderFailure)domain).httpStatus:0);}
   catch(Exception denied){store.abandon(id,work.lease,actor);throw denied;}
   if(domain!=null&&("UNAUTHENTICATED".equals(domain.code)||"FORBIDDEN".equals(domain.code))){store.abandon(id,work.lease,actor);throw domain;}
  }
 }
}
