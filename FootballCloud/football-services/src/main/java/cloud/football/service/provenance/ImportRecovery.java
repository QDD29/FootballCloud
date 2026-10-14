package cloud.football.service.provenance;

import cloud.football.persistence.provenance.PublicationRepository;
import java.util.logging.Logger;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.ejb.Singleton;
import javax.ejb.Startup;

/** Single-node restart boundary: old asynchronous workers cannot be resumed safely. */
@Singleton @Startup
public class ImportRecovery {
    private static final Logger LOG=Logger.getLogger(ImportRecovery.class.getName());
    @EJB private PublicationRepository repository;

    @PostConstruct
    public void markInterruptedFailed() {
        int recovered=repository.recoverInterrupted();
        if(recovered>0)LOG.warning("Marked "+recovered+" interrupted import batch(es) FAILED; old versions remain isolated");
    }
}
