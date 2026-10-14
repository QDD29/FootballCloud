package cloud.football.persistence.identity;
import javax.persistence.*;
@Entity @Table(name="usr_session") public class UserSession {
 @Id @Column(length=64) public String tokenHash;
 @Column(nullable=false,length=80) public String userId;
 public long expiresAt; public boolean revoked;
}
