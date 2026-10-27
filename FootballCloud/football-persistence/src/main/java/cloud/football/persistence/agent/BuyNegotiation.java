package cloud.football.persistence.agent;

import javax.persistence.*;

/** Private policy and buyer limits are never serialized as an entity to clients. */
@Entity @Table(name="usr_buy_negotiation",uniqueConstraints=@UniqueConstraint(columnNames={"offerId"}))
public class BuyNegotiation {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String ownerId,lineupId,scenarioId,clubId,playerId,offerId;
 @Column(length=80) public String sourceRunId,leaseId,approvalId;
 @Column(nullable=false,length=32) public String status,stage,control;
 @Column(nullable=false,length=64) public String requestHash;
 @Column(length=64) public String approvalHash,settingsFingerprint;
 @Lob @Column(columnDefinition="LONGTEXT") public String limitsJson,policyJson,dialogueJson,counterJson,proposalJson,requestsJson;
 @Column(length=500) public String errorMessage;
 public long leaseUntil,createdAt,updatedAt,approvalUntil;
 public int clubRounds,playerRounds;
 @Version public long version;
}
