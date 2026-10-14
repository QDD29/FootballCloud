package cloud.football.persistence.identity;
import javax.persistence.*;
@Entity @Table(name="usr_account") public class UserAccount {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,unique=true,length=80) public String username;
 @Column(nullable=false,length=300) public String passwordHash;
 @Column(nullable=false,length=24) public String role;
 public boolean active=true; public boolean mustChangePassword=true;
 public int failedAttempts; public long lockedUntil;
 @Version public long version;
}
