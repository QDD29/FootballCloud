package cloud.football.persistence.agent;

import javax.persistence.*;

@Entity @Table(name="usr_agent_evidence")
public class AgentEvidence {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String runId;
 @Column(nullable=false,length=32) public String sourceType;
 @Column(length=1000) public String url;
 @Column(length=500) public String title;
 @Column(length=80) public String publishedAt;
 @Lob @Column(columnDefinition="LONGTEXT") public String content;
 public long retrievedAt;
}
