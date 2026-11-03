package cloud.football.persistence.personal;

import javax.persistence.*;
import java.math.BigDecimal;

/** A private, independently progressing simulation attached to exactly one lineup. */
@Entity @Table(name="usr_lineup_save", uniqueConstraints={
 @UniqueConstraint(columnNames={"scenarioId"}), @UniqueConstraint(columnNames={"commandId"})})
public class LineupSave {
 @Id @Column(length=80) public String lineupId;
 @Column(nullable=false,length=80) public String ownerId,scenarioId,clubId;
 @Column(nullable=false,length=150) public String teamName;
 @Column(nullable=false,length=12) public String sourceType;
 @Column(nullable=false,length=120) public String sourceContextId;
 @Column(nullable=false,precision=18,scale=2) public BigDecimal initialBudget;
 @Column(length=80) public String clonedFrom;
 @Column(length=80) public String activatedFromLineupId;
 @Column(nullable=false,length=64) public String commandId,requestHash;
 public boolean archived;
 public long createdAt,updatedAt;
 @Version public long version;
}
