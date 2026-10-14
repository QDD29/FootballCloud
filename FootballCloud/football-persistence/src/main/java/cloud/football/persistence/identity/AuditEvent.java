package cloud.football.persistence.identity;
import javax.persistence.*;
@Entity @Table(name="usr_audit_event") public class AuditEvent {
 @Id @Column(length=80) public String id;
 @Column(length=80) public String actorId;
 @Column(length=120) public String operation;
 @Column(length=200) public String objectId;
 @Column(length=80) public String requestId;
 public long recordedAt;
 @Column(length=24) public String result;
}
