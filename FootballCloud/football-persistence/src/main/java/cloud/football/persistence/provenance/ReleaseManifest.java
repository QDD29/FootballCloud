package cloud.football.persistence.provenance;
import javax.persistence.*;
@Entity @Table(name="meta_release") public class ReleaseManifest {
@Id @Column(length=80) public String id;
 @Column(length=80) public String realPublicationId,catalogPublicationId,gameSnapshotId;
 @Column(length=80) public String identityMappingVersion;
 @Column(length=80,nullable=false) public String createdBy;
 public long createdAt;
}
