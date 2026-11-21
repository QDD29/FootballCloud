package cloud.football.service.provenance;

import cloud.football.persistence.provenance.ImportBatch;
import cloud.football.persistence.provenance.PublicationRepository;
import cloud.football.persistence.provenance.SourceArtifact;
import cloud.football.service.catalog.CatalogServiceBean;
import cloud.football.service.game.GameServiceBean;
import cloud.football.service.real.RealServiceBean;
import cloud.football.service.support.Json;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.Asynchronous;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;

@Stateless
public class ImportWorker {
    @EJB private PublicationRepository repo;
    @EJB private RealServiceBean real;
    @EJB private GameServiceBean game;
    @EJB private CatalogServiceBean catalog;

    @Asynchronous
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public void execute(String batchId) {
        ImportBatch batch = repo.batch(batchId);
        SourceArtifact artifact = repo.artifact(batch.artifactId);
        try {
            Map<?, ?> counts = importArtifact(batch, artifact);
            Object pending = counts.get("pendingAttribution");
            String status = pending instanceof Number && ((Number) pending).intValue() > 0
                ? "REVIEW_REQUIRED" : "READY";
            repo.finish(batch.id, status, Json.stringify(counts), null);
        } catch (Exception e) {
            Logger.getLogger(getClass().getName()).log(Level.SEVERE, "Import failed batch=" + batchId, e);
            repo.finish(batch.id, "FAILED", null, "导入校验或持久化失败；批次未发布，请按批次号查看服务日志");
        }
    }

    private Map<?, ?> importArtifact(ImportBatch batch, SourceArtifact artifact) {
        Path file = Paths.get(artifact.localPath);
        if (!SafeArchives.hash(file).equals(artifact.packageHash)) {
            throw new IllegalStateException("Artifact changed after registration");
        }
        if (artifact.type.equals("GAME")) {
            return game.importZip(file, batch.dataVersion, artifact.packageHash);
        }
        Path staging = Paths.get(System.getProperty("football.staging")).resolve(batch.id);
        Path root = SafeArchives.extract(file, staging);
        if (artifact.type.equals("REAL")) {
            return real.importDirectory(SafeArchives.locateReal(root), batch.dataVersion, artifact.packageHash);
        }
        return catalog.importDirectory(root, batch.dataVersion, artifact.packageHash);
    }
}
