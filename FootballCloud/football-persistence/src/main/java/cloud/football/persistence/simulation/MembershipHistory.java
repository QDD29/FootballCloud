package cloud.football.persistence.simulation;
import javax.persistence.*;
@Entity @Table(name="sim_membership_history") public class MembershipHistory {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId,playerId;
 @Column(length=80) public String owningClub,playingClub,transferRef;
 public long validFrom;public Long validTo;
 @Column(length=30) public String reason;
 @Column(length=1000) public String initializationEvidence;
}
