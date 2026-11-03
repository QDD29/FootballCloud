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
   return Json.ok(request,Json.map("items",page.items,"total",page.total,"page",page.page,"pageSize",page.pageSize,"sources",data.sources,"availability",data.availability,"errors",data.errors,"teams",teams(data),"seasons",data.seasons,"metricDefinitions",data.metricDefinitions,"attributeDefinitions",data.attributeDefinitions));}
  if(request.path.startsWith("/player-profiles/")&&request.path.substring(17).indexOf('/')<0)return Json.ok(request,loader.detail(data,request.path.substring(17)));
  throw new DomainException("NOT_FOUND","球员资料接口不存在");
 }
 private java.util.List<Object> teams(PlayerProfileLoader.Data data){java.util.Map<String,Object> out=new java.util.TreeMap<>();
  for(java.util.Map<String,Object> r:data.realRows){java.util.List<?> ids=r.get("realTeamIds") instanceof java.util.List?(java.util.List<?>)r.get("realTeamIds"):java.util.Collections.emptyList(),names=r.get("realTeamNames") instanceof java.util.List?(java.util.List<?>)r.get("realTeamNames"):java.util.Collections.emptyList();for(int i=0;i<ids.size();i++)out.put("REAL:"+ids.get(i),Json.map("id",ids.get(i),"name",i<names.size()?names.get(i):ids.get(i),"source","REAL"));}
  for(java.util.Map<String,Object> r:data.gameRows)if(r.get("gameTeamId")!=null)out.put("GAME:"+r.get("gameTeamId"),Json.map("id",r.get("gameTeamId"),"name",r.get("gameTeamName"),"source","GAME"));return new java.util.ArrayList<>(out.values());
 }

}
