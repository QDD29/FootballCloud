package cloud.football.persistence.simulation;
import javax.persistence.*;
@Entity @Table(name="sim_training_session", indexes={@Index(name="ix_training_history",columnList="scenarioId,playerId,startedAt")}, uniqueConstraints={@UniqueConstraint(name="ux_training_active",columnNames={"activeKey"})})
public class TrainingSession {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId,lineupId,playerId,clubId;
 @Column(nullable=false,length=20) public String status;
 @Column(length=161) public String activeKey;
 @Column(nullable=false,length=20) public String direction,tier;
 @Column(nullable=false,length=40) public String ruleVersion;
 @Column(nullable=false,length=64) public String previewHash;
 @Lob @Column(nullable=false) public String baselineJson,plannedJson,evidenceJson;
 @Lob public String actualJson;
 @Column(nullable=false) public long startedAt,finishesAt;
 public Long completedAt;
 @Version public long version;
}
