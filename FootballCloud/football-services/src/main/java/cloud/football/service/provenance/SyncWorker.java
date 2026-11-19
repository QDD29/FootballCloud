package cloud.football.service.provenance;
import javax.ejb.*;import java.util.logging.*;
@Stateless public class SyncWorker {
 @EJB private FplClient client;@EJB private SyncStore store;
 @Asynchronous @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED) public void execute(String id){try{store.fetched(id,client.download((done,total)->store.progress(id,done,total)));}catch(Exception e){Logger.getLogger(getClass().getName()).log(Level.WARNING,"Football sync failed: "+id,e);boolean network=false;for(Throwable cause=e;cause!=null;cause=cause.getCause())if(cause instanceof java.io.IOException)network=true;store.failed(id,network);}}
}
