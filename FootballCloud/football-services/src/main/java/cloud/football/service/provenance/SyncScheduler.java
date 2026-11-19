package cloud.football.service.provenance;
import javax.ejb.*;import javax.annotation.PostConstruct;import java.util.logging.*;
@Singleton @Startup @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED) public class SyncScheduler {
 @EJB private SyncStore store;@EJB private SyncWorker worker;
 @PostConstruct public void recover(){store.recover();}
 @Schedule(hour="*",minute="*",second="15",persistent=false) public void tick(){
  try{for(String id:store.due())try{store.publish(id,null,null,"sync-timer");}catch(Exception e){store.defer(id);Logger.getLogger(getClass().getName()).log(Level.WARNING,"Sync publication deferred: "+id,e);}
   String id=store.claim(true,"SYSTEM_SYNC");if(id!=null)worker.execute(id);
  }catch(Exception e){Logger.getLogger(getClass().getName()).log(Level.WARNING,"Sync schedule unavailable",e);}
 }
}
