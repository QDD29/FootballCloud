package cloud.football.service.player;
import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.service.support.*;
import javax.ejb.*;
@Stateless @LocalBean
public class PlayerProfileServiceBean implements DomainEndpoint {
 @EJB private PlayerProfileLoader loader;
 public ApiResponse handle(ApiRequest request,Actor actor){
  Requests.method(request,"GET");PlayerProfileLoader.Data data=loader.load(request);
  if("/player-profiles".equals(request.path)){PlayerProfileQuery.Query query=PlayerProfileQuery.parse(request.query,data.allowedRealMetrics,data.allowedFcCodes);PlayerProfileQuery.Page page=PlayerProfileQuery.select(PlayerProfileQuery.merge(data.realRows,data.gameRows,data.confirmedGameToReal),query);
   return Json.ok(request,Json.map("items",page.items,"total",page.total,"page",page.page,"pageSize",page.pageSize,"sources",data.sources,"availability",data.availability,"seasons",data.seasons,"metricDefinitions",data.metricDefinitions));}
  if(request.path.startsWith("/player-profiles/")&&request.path.substring(17).indexOf('/')<0)return Json.ok(request,loader.detail(data,request.path.substring(17)));
  throw new DomainException("NOT_FOUND","球员资料接口不存在");
 }
}
