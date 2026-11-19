// 用途：处理定时同步设置、待审批次和管理员操作。
package cloud.football.service.provenance;
import cloud.football.contracts.*;import cloud.football.domain.DomainException;import cloud.football.service.support.*;import javax.ejb.*;
@Stateless @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED) public class SyncServiceBean {
 @EJB private SyncStore store;@EJB private SyncWorker worker;
 public ApiResponse handle(ApiRequest r,Actor actor){Object out;
  if("/data-status".equals(r.path)){Requests.method(r,"GET");out=store.status(false);}
  else if("/data-status/check".equals(r.path)){Requests.method(r,"POST");String id=store.claimVisit(Json.body(r).path("retry").asBoolean(false));if(id!=null)worker.execute(id);java.util.Map<String,Object> result=store.status(false);result.put("started",id!=null);out=result;}
  else{Requests.maintainer(actor);
   if("/admin/sync".equals(r.path)){Requests.method(r,"GET");out=store.status(true);}
   else if("/admin/sync/settings".equals(r.path)){Requests.method(r,"PUT");out=store.configure(Json.body(r),actor,r.requestId);}
   else if("/admin/sync/overrides/clear".equals(r.path)){Requests.method(r,"POST");out=store.clearOverrides(Json.body(r),actor,r.requestId);}
   else if("/admin/sync/runs".equals(r.path)){if("GET".equals(r.method))out=store.history(r);else{Requests.method(r,"POST");String id=store.claim(false,actor.id);if(id==null)throw new DomainException("VERSION_CONFLICT","已有同步正在运行");worker.execute(id);out=Json.map("id",id);}}
   else if(r.path.matches("/admin/sync/runs/[^/]+/records")){Requests.method(r,"GET");out=store.records(r.path.split("/")[4],r);}
   else if(r.path.matches("/admin/sync/runs/[^/]+/(publish|hold|resume|reject|correct)")){Requests.method(r,"POST");String[] parts=r.path.split("/");out="publish".equals(parts[5])?store.publish(parts[4],Json.body(r),actor,r.requestId):store.action(parts[4],parts[5],Json.body(r),actor,r.requestId);}
   else throw new DomainException("NOT_FOUND","同步接口不存在");
  }return Json.ok(r,out);
 }
}
