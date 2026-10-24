package cloud.football.persistence.simulation;
import javax.persistence.*;
import java.math.BigDecimal;

/** Explicit user simulation settings. Never substitutes for real contract facts. */
@Entity @Table(name="sim_player_profile") public class SimulationPlayerProfile {
 @Id @Column(length=80) public String playerId;
 @Column(nullable=false,length=80) public String scenarioId;
 @Column(nullable=false,length=20) public String contractStatus="UNKNOWN";
 public Integer age;
 @Column(precision=18,scale=2) public BigDecimal annualSalary,simulatedValue,releaseClauseAmount;
 @Column(nullable=false,length=20) public String source="SIMULATED";
 @Column(length=1000) public String reason;
 public long updatedAt;
 @Version public long version;
}
