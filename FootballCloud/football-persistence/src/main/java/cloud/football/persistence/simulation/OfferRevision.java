package cloud.football.persistence.simulation;

import javax.persistence.*;
import java.math.BigDecimal;

/** Immutable snapshot of one submitted club or personal-contract proposal. */
@Entity @Table(name="sim_offer_revision") public class OfferRevision {
 @Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId,offerId;
 @Column(nullable=false,length=30) public String stage,createdBy,responseType;
 public int roundNumber;
 @Lob public String payloadJson;
 @Column(precision=18,scale=2) public BigDecimal effectiveValue,targetValue;
 @Column(length=40) public String ruleVersion;
 public long randomSeed,createdAt;
}
