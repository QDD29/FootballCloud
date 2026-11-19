package cloud.football.persistence.provenance;
import javax.persistence.*;
@Entity @Table(name="meta_sync_settings") public class SyncSettings {
 @Id @Column(length=20) public String id="football";
 public boolean enabled=true,autoPublish=true;
 @Column(length=100,nullable=false) public String times="04:00";
 @Column(length=60,nullable=false) public String timeZone="Asia/Shanghai";
 public int reviewMinutes=10;
 public long nextRunAt,lastCheckedAt,lastSuccessAt;
 @Column(length=80) public String runningId;
 @Lob public String overridesJson="{}";
 @Version public long version;
}
