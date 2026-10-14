package cloud.football.persistence.provenance;
import javax.persistence.*;
@Entity @Table(name="meta_artifact") public class SourceArtifact {
@Id @Column(length=80) public String id;
 @Column(length=20,nullable=false) public String type;
 @Column(length=64,nullable=false) public String packageHash;
 @Column(length=1000,nullable=false) public String localPath;
 @Column(length=100) public String name;
 public long size,createdAt;
}
