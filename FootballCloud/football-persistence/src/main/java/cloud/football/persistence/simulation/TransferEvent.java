package cloud.football.persistence.simulation;
import javax.persistence.*;
@Entity @Table(name="sim_event") public class TransferEvent {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId;
 @Column(length=80) public String offerId,transferId,playerId,actorId,actingClub,requestId;
 @Column(length=30) public String beforeState,afterState,operation;
 @Column(length=1000) public String reason;
 @Column(length=20) public String dataOrigin;
 @Lob public String eventPayload;
 public Long randomSeed;
 public long simulationTime,recordedAt;
}
