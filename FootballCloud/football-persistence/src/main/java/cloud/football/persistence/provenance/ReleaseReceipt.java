package cloud.football.persistence.provenance;
import javax.persistence.*;
@Entity @Table(name="meta_release_receipt") public class ReleaseReceipt {
@Id @Column(length=64) public String id;
 @Column(length=64,nullable=false) public String requestHash;
 @Lob @Column(columnDefinition="LONGTEXT") public String resultJson;
}
