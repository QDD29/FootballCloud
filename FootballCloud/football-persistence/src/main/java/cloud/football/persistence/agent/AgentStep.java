package cloud.football.persistence.agent;

import javax.persistence.*;

@Entity @Table(name="usr_agent_step")
public class AgentStep {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String runId;
 @Column(nullable=false,length=64) public String toolName;
 @Column(nullable=false,length=24) public String status;
 @Lob @Column(columnDefinition="LONGTEXT") public String argumentsJson,resultJson;
 public int sequenceNumber;
 public long createdAt;
}
