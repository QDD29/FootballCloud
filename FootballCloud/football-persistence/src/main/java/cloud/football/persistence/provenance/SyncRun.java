package cloud.football.persistence.provenance;
import javax.persistence.*;
@Entity @Table(name="meta_sync_run") public class SyncRun {
 @Id @Column(length=80) public String id;
 @Column(length=24,nullable=false) public String status="FETCHING";
 @Column(length=80) public String createdBy,releaseId,baseReleaseId,parentId;
 @Column(length=64) public String sourceHash;
 @Column(length=500) public String message;
 @Lob public String payloadJson,sourceJson,changesJson;
 public long startedAt,finishedAt,publishAt;
 public int completedPlayers,totalPlayers;
 public boolean held;
 @Version public long version;
}
