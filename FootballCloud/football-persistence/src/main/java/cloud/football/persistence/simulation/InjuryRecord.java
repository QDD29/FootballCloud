package cloud.football.persistence.simulation;

import javax.persistence.*;

/**
 * One injury/recovery record of a personal lineup save. It carries no medical meaning and never touches
 * published REAL statistics: it only marks "this player of my own squad is unavailable until finishesAt".
 */
@Entity @Table(name="sim_injury", uniqueConstraints={
 @UniqueConstraint(columnNames={"lineupId","playerId"})})
public class InjuryRecord {
 @Id @Column(length=80) public String id;
 @Column(length=80) public String scenarioId,clubId;
 @Column(nullable=false,length=80) public String lineupId,playerId;
 /** REST / LIGHT / STRIKE. */
 @Column(nullable=false,length=20) public String tier;
 /** RECOVERING / READY. */
 @Column(nullable=false,length=20) public String status;
 public long startsAt,finishesAt;
 public Long completedAt;
 @Column(nullable=false,length=80) public String createdBy;
 @Version public long version;
}
