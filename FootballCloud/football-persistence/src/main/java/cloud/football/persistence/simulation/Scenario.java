package cloud.football.persistence.simulation;
import javax.persistence.*;
@Entity @Table(name="sim_scenario") public class Scenario {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String workspaceId,ownerId;
 @Column(nullable=false,length=150) public String name;
 @Column(nullable=false,length=80) public String catalogPublicationId;
 @Column(length=80) public String gameSnapshotId;
 @Column(nullable=false,length=80) public String identityMappingVersion;
 public long simulationClock; @Version public long version;
 /** Legacy clock above is historical metadata. These request-scoped OS clock facts never reach SQL. */
 @Transient public Long currentTimeMillis;
 @Transient public String currentTimeZone;
 @Column(length=20) public String ruleVersion="SIM_V1";
}
