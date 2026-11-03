package cloud.football.persistence.simulation;

import javax.persistence.*;
import java.math.BigDecimal;

@Entity @Table(name="sim_player_contract") public class PlayerContract {
 @Id @Column(length=80) public String playerId;
 @Column(nullable=false,length=80) public String scenarioId,clubId;
 @Column(nullable=false,precision=18,scale=2) public BigDecimal annualSalary,signingFee,agentFee;
 @Column(precision=18,scale=2) public BigDecimal salaryCommitment;
 public int years;
 @Column(nullable=false,length=30) public String squadRole,status,source;
 public long signedAt;
 @Version public long version;
}
