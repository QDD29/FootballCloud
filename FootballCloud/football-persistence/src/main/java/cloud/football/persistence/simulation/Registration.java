package cloud.football.persistence.simulation;
import javax.persistence.*;
@Entity @Table(name="sim_registration") public class Registration {
 @Id @Column(length=80) public String playerId;
 @Column(nullable=false,length=80) public String scenarioId;
 @Column(length=80) public String owningClub,playingClub,activeLoanId,reservedOfferId;
 @Version public long version;
}
