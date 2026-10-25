package cloud.football.persistence.agent;

import javax.persistence.*;

@Entity @Table(name="usr_agent_message",uniqueConstraints=@UniqueConstraint(columnNames={"runId","sequenceNumber"}))
public class AgentMessage {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String runId;
 @Column(nullable=false,length=16) public String role;
 @Column(length=80) public String clientMessageId;
 @Lob @Column(columnDefinition="LONGTEXT") public String text;
 /** Provider continuation data is private: never returned by the user-facing API. */
 @Lob @Column(columnDefinition="LONGTEXT") public String wireJson;
 public int sequenceNumber;
 public long createdAt;
}
