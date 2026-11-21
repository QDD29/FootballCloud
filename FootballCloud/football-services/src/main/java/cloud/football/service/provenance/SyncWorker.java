package cloud.football.service.provenance;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.Asynchronous;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;

@Stateless
public class SyncWorker {
    @EJB private FplClient client;
    @EJB private SyncStore store;

    @Asynchronous
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public void execute(String id) {
        try {
            ObjectNode source = client.download((completed, total) -> store.progress(id, completed, total));
            store.fetched(id, source);
        } catch (Exception failure) {
            Logger.getLogger(getClass().getName()).log(Level.WARNING, "Football sync failed: " + id, failure);
            store.failed(id, networkFailure(failure));
        }
    }

    private static boolean networkFailure(Throwable failure) {
        boolean network = false;
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof IOException) {
                network = true;
            }
        }
        return network;
    }
}
