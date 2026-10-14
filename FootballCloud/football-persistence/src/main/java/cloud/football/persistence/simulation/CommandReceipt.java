package cloud.football.persistence.simulation;
import javax.persistence.*;
@Entity @Table(name="sim_command_receipt") public class CommandReceipt {
 @Id @Column(length=64) public String id;
 @Column(nullable=false,length=80) public String actorId,scenarioId;
 @Column(nullable=false,length=80) public String commandType,idempotencyKey;
 @Column(nullable=false,length=64) public String requestHash;
 @Lob @Column(columnDefinition="LONGTEXT") public String responseJson;
 public int responseStatus; public long recordedAt;
}
