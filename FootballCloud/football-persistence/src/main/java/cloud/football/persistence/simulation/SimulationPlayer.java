package cloud.football.persistence.simulation;
import javax.persistence.*;
@Entity @Table(name="sim_player") public class SimulationPlayer {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId;
 @Column(nullable=false,length=160) public String subjectRef,identityKey,displayName;
 @Column(nullable=false,length=12) public String originType;
 @Column(length=1000) public String evidenceRef;
}
