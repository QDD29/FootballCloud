package cloud.football.persistence.provenance;
import javax.persistence.*;
@Entity @Table(name="meta_validation_issue") public class ValidationIssue {
@Id @Column(length=80) public String id;
 @Column(length=80,nullable=false) public String batchId;
 @Column(length=50,nullable=false) public String code;
 @Column(length=1000) public String detail,evidence,decision,reviewer;
 @Column(length=30,nullable=false) public String status="OPEN";
 @Version public long version;
}
