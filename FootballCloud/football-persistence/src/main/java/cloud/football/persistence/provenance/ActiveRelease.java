package cloud.football.persistence.provenance;
import javax.persistence.*;
@Entity @Table(name="meta_active_release") public class ActiveRelease {
@Id @Column(length=20) public String id="active";
 @Column(length=80) public String releaseId;
 @Version public long version;
}
