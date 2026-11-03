package cloud.football.persistence.simulation;
import javax.persistence.*;
@Entity @Table(name="sim_loan") public class LoanAgreement {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId,playerId,transferId,ownerClub,borrowerClub;
 public long startsAt,endsAt; public Long returnedAt;
 @Column(length=20) public String status;
 @Column(length=20) public String buyoutType;
 @Column(precision=18,scale=2) public java.math.BigDecimal buyoutAmount,borrowerSalarySharePercent;
 @Lob public String parentContractJson;
}
