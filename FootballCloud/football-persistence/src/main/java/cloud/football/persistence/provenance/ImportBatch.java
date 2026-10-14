package cloud.football.persistence.provenance;
import javax.persistence.*;
@Entity @Table(name="meta_import_batch") public class ImportBatch {
@Id @Column(length=80) public String id;
 @Column(length=64,nullable=false,unique=true) public String importKey;
 @Column(length=80,nullable=false) public String artifactId;
 @Column(length=20,nullable=false) public String type,status;
 @Column(length=80,nullable=false) public String dataVersion;
 @Column(length=50,nullable=false) public String parserVersion,ruleVersion;
 @Lob @Column(columnDefinition="LONGTEXT") public String countsJson;
 @Column(length=1000) public String errorMessage;
 public long createdAt;public Long finishedAt;@Version public long version;
}
