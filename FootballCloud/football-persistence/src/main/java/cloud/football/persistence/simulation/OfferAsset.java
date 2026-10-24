package cloud.football.persistence.simulation;

import javax.persistence.*;
import java.math.BigDecimal;

/** Snapshot of an exchange player actually included in a settled offer. */
@Entity @Table(name="sim_offer_asset") public class OfferAsset {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId,offerId,transferId,playerId,fromClub,toClub;
 @Column(precision=18,scale=2) public BigDecimal valuationSnapshot,annualSalary;
 public Integer contractYears;
 @Column(length=30) public String squadRole,status,source;
 public boolean contractAccepted;
 public long createdAt;
}
