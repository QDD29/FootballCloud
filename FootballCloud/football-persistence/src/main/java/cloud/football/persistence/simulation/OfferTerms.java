package cloud.football.persistence.simulation;

import javax.persistence.*;
import java.math.BigDecimal;

@Entity @Table(name="sim_offer_terms") public class OfferTerms {
 @Id @Column(length=80) public String offerId;
 @Column(nullable=false,length=80) public String scenarioId;
 @Column(nullable=false,precision=18,scale=2) public BigDecimal upfrontAmount=BigDecimal.ZERO;
 @Lob public String installmentsJson,exchangePlayerIdsJson,exchangeAssetsJson,clausesJson;
 @Lob public String engineConfigJson;
 @Column(precision=18,scale=2) public BigDecimal annualSalary,signingFee,agentFee,valuationAmount,aiTargetAmount;
 public Integer contractYears;
 @Column(length=30) public String squadRole,valuationSource,aiResponse;
 @Column(length=80) public String cashPayerClub;
 @Column(precision=5,scale=2) public BigDecimal borrowerSalarySharePercent;
 public boolean useReleaseClause;
 @Column(precision=18,scale=2) public BigDecimal releaseClauseSnapshot;
 @Column(length=40) public String valuationRuleVersion;
 public int clubRound,contractRound;
 @Version public long version;
}
