package cloud.football.persistence.agent;

import javax.persistence.*;

/** One conversation and its resumable task, scoped to one private lineup save. */
@Entity @Table(name="usr_agent_run")
public class AgentRun {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String ownerId,lineupId,scenarioId,clubId;
 @Column(nullable=false,length=160) public String title;
 @Column(nullable=false,length=32) public String status;
 @Lob @Column(columnDefinition="LONGTEXT") public String requirementsJson;
 @Column(length=80) public String leaseId,pendingApprovalId;
 @Column(length=64) public String settingsFingerprint;
 public long leaseUntil,createdAt,updatedAt,lastUserSequence,requirementsSequence;
 public long inputTokens,outputTokens;
 public int nextSequence,stepsThisTurn;
 @Version public long version;
}
