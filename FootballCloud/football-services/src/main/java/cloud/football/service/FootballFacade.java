// 用途：接收远程调用，解析身份、注入发布版本并分派到业务模块。
package cloud.football.service;
import cloud.football.contracts.*;import cloud.football.domain.*;import cloud.football.service.catalog.CatalogServiceBean;import cloud.football.service.real.RealServiceBean;import cloud.football.service.game.GameServiceBean;import cloud.football.service.identity.IdentityServiceBean;import cloud.football.service.personal.PersonalServiceBean;import cloud.football.service.provenance.PublicationServiceBean;import cloud.football.service.simulation.*;import cloud.football.service.support.*;
import cloud.football.service.analytics.AnalyticsServiceBean;
import javax.ejb.*;import java.util.*;import java.util.logging.*;
@Stateless(name="FootballFacade") @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class FootballFacade implements FootballRemote {
 @EJB private cloud.football.service.provenance.SyncServiceBean sync;
 @EJB private cloud.football.service.training.TrainingAssistant trainingAssistant;
 @EJB private cloud.football.service.agent.AgentServiceBean agent;
 @EJB private cloud.football.service.personal.LineupSaveServiceBean lineupSaves;
 @EJB private cloud.football.service.training.TrainingServiceBean training;
 @EJB private AnalyticsServiceBean analytics;@EJB private IdentityServiceBean identity;@EJB private CatalogServiceBean catalog;@EJB private RealServiceBean real;@EJB private GameServiceBean game;@EJB private PersonalServiceBean personal;@EJB private ScenarioServiceBean scenarios;@EJB private TransferServiceBean transfers;@EJB private TradeExtrasServiceBean tradeExtras;@EJB private TradeProfileServiceBean tradeProfiles;@EJB private TradeRosterServiceBean tradeRoster;@EJB private PublicationServiceBean publication;
 @EJB private cloud.football.service.player.PlayerProfileServiceBean playerProfiles;
 @EJB private cloud.football.service.injury.InjuryServiceBean injury; @EJB private cloud.football.service.injury.InjuryRosterServiceBean injuryRoster;
 private static final Logger LOG=Logger.getLogger(FootballFacade.class.getName());
 public ApiResponse execute(ApiRequest r){long started=System.currentTimeMillis();if(r==null)return new ApiResponse(400,"{\"error\":{\"code\":\"INVALID_INPUT\"}}");if(r.requestId==null)r.requestId=UUID.randomUUID().toString();try{if(r.path==null||r.method==null||r.path.length()>1000)throw new DomainException("INVALID_INPUT","请求路径无效");Actor actor=identity.resolve(r.sessionToken);if(r.expectedActorId!=null&&!r.expectedActorId.isEmpty()&&!r.path.equals("/session")&&!r.path.equals("/me")&&(actor==null||!r.expectedActorId.equals(actor.id)))throw new DomainException("UNAUTHENTICATED","账号已切换，请重新读取登录状态");if(actor!=null&&actor.mustChangePassword&&!r.method.equals("GET")&&!r.path.equals("/me/password")&&!r.path.equals("/session")&&!r.path.equals("/data-status/check"))throw new DomainException("FORBIDDEN","初始密码须先修改");publication.inject(r,actor);if(r.method.equals("POST")&&r.path.equals("/game/player-comparisons")){com.fasterxml.jackson.databind.JsonNode payload=Json.body(r);if(payload.hasNonNull("snapshotId"))publication.checkPublished(payload.get("snapshotId").asText(),"GAME");}ApiResponse result;
  if(r.path.equals("/health")){result=Json.ok(r,Json.map("status","UP","layer","WildFly EJB / JPA / MySQL","release",publication.active()));}
  else if(r.path.equals("/data-status")||r.path.equals("/data-status/check")||r.path.equals("/admin/sync")||r.path.startsWith("/admin/sync/"))result=sync.handle(r,actor);
  else if(r.path.matches("/me/lineup-saves/[^/]+/training/assistant"))result=trainingAssistant.handle(r,actor);
  else if(r.path.startsWith("/agent/"))result=agent.handle(r,actor);
  else if(r.path.startsWith("/analytics/"))result=analytics.handle(r,actor);
  else if(r.path.equals("/registration")||r.path.equals("/session")||r.path.equals("/me")||r.path.equals("/me/password")||r.path.startsWith("/admin/users")||r.path.startsWith("/workspaces/"))result=identity.handle(r,actor);
  else if(r.path.equals("/player-profiles")||r.path.startsWith("/player-profiles/"))result=playerProfiles.handle(r,actor);
  else if(r.path.startsWith("/injury/"))result=injury.handle(r,actor);
  else if(r.path.startsWith("/game/")||r.path.startsWith("/admin/game/")||r.path.endsWith("/game-links"))result=game.handle(r,actor);
  else if(r.path.matches("/me/lineup-saves/[^/]+/training(/.*)?"))result=training.handle(r,actor);
  else if(r.path.matches("/me/lineup-saves/[^/]+/injuries(/.*)?"))result=injuryRoster.handle(r,actor);
  else if(r.path.equals("/me/lineup-saves")||r.path.startsWith("/me/lineup-saves/"))result=lineupSaves.handle(r,actor);
  else if(r.path.startsWith("/me/"))result=personal.handle(r,actor);
  else if(r.path.startsWith("/admin/")||r.path.equals("/releases/active")){result=publication.handle(r,actor);if(result.status==200&&r.method.equals("POST")&&r.path.equals("/admin/imports")){com.fasterxml.jackson.databind.JsonNode data=Json.MAPPER.readTree(result.json).path("data");if("VALIDATING".equals(data.path("status").asText())){ApiRequest start=new ApiRequest();start.method="POST";start.path="/admin/imports/"+data.get("id").asText()+"/start";start.requestId=r.requestId;result=publication.handle(start,actor);publication.dispatchImport(data.get("id").asText());}}}
  else if(r.path.matches("/scenarios/[^/]+/(context|roster)"))result=tradeRoster.handle(r,actor);
  else if(r.path.matches("/scenarios/[^/]+/profiles/[^/]+"))result=tradeProfiles.handle(r,actor);
  else if(r.path.matches("/scenarios/[^/]+/extras(/.*)?"))result=tradeExtras.handle(r,actor);
  else if(r.path.startsWith("/offers/")||r.path.matches("/scenarios/[^/]+/(offers|transfers|clock|commands|finance|valuation|rules|obligations|loans)(/.*)?")||r.path.matches("/scenarios/[^/]+/players/[^/]+/memberships"))result=transfers.handle(r,actor);
  else if(r.path.startsWith("/scenarios"))result=scenarios.handle(r,actor);
  else if(r.path.startsWith("/matches")||r.path.equals("/standings")||r.path.equals("/leaderboards")||r.path.endsWith("/statistics"))result=real.handle(r,actor);
  else if(r.path.startsWith("/provenance/")){Requests.method(r,"GET");String ref=r.path.substring(12);r.path=ref.startsWith("GAME:")?"/game/players/"+ref+"/attributes":ref.contains(":MATCH:")?"/matches/"+ref:ref.contains(":TEAM:")?"/teams/"+ref:"/players/"+ref;result=ref.startsWith("GAME:")?game.handle(r,actor):ref.contains(":MATCH:")?real.handle(r,actor):catalog.handle(r,actor);}
  else result=catalog.handle(r,actor);
  LOG.info("requestId="+r.requestId+" method="+r.method+" path="+r.path+" status="+result.status+" ms="+(System.currentTimeMillis()-started));return result;
 }catch(Exception failure){Throwable cause=failure;for(int i=0;i<15&&cause!=null;i++,cause=cause.getCause()){if(cause instanceof DomainException){DomainException e=(DomainException)cause;return Json.error(r,status(e.code),e.code,e.getMessage());}}LOG.log(Level.SEVERE,"requestId="+r.requestId+" failed",failure);return Json.error(r,503,"SERVICE_UNAVAILABLE","业务服务暂不可用，请凭请求号检查服务日志");}}
 private int status(String code){if(code.equals("UNAUTHENTICATED"))return 401;if(code.equals("FORBIDDEN"))return 403;if(code.equals("NOT_FOUND"))return 404;if(code.equals("INVALID_INPUT"))return 400;if(code.contains("CONFLICT")||code.equals("OWNERSHIP_CHANGED")||code.equals("PLAYER_RESERVED")||code.equals("ACTIVE_LOAN")||code.equals("BUDGET_LOCKED"))return 409;return 422;}
}
