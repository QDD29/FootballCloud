package cloud.football.persistence.simulation;
import cloud.football.domain.identity.Passwords;
import java.math.BigDecimal;
import javax.persistence.*;
@Entity @Table(name="sim_training_bonus",indexes={@Index(name="ix_training_bonus_player",columnList="scenarioId,playerId")})
public class TrainingBonus {
 @Id @Column(length=64) public String id;
 @Column(nullable=false,length=80) public String scenarioId,playerId;
 @Column(nullable=false,length=50) public String attributeCode;
 @Column(nullable=false,precision=7,scale=4) public BigDecimal bonus;
 @Version public long version;
 public static String key(String scenarioId,String playerId,String attributeCode) {
  if(scenarioId==null||playerId==null||attributeCode==null)throw new IllegalArgumentException("Training bonus key fields are required");
  return Passwords.digest(scenarioId+"|"+playerId+"|"+attributeCode);
 }
}
