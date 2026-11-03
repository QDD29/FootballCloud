package cloud.football.persistence.agent;

import javax.persistence.*;

@Entity @Table(name="usr_agent_approval")
public class AgentApproval {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String runId,ownerId;
 @Column(nullable=false,length=32) public String action,status;
 @Column(nullable=false,length=80) public String targetId;
 @Column(nullable=false,length=64) public String snapshotHash;
 @Lob @Column(columnDefinition="LONGTEXT") public String snapshotJson,payloadJson,resultJson;
 public long createdAt,expiresAt,consumedAt;
 @Version public long version;
}
