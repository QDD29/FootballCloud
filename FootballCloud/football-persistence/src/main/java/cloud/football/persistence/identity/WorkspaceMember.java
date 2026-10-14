package cloud.football.persistence.identity;
import javax.persistence.*;
@Entity @Table(name="usr_workspace_member") public class WorkspaceMember {
 @Id @Column(length=180) public String id;
 @Column(nullable=false,length=80) public String workspaceId;
 @Column(nullable=false,length=80) public String userId;
 @Column(nullable=false,length=20) public String role;
 public boolean active=true; @Version public long version;
}
