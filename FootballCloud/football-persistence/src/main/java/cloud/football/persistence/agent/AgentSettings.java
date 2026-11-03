package cloud.football.persistence.agent;

import javax.persistence.*;

@Entity @Table(name="usr_agent_settings")
public class AgentSettings {
 @Id @Column(length=80) public String ownerId;
 @Column(nullable=false,length=32) public String provider;
 @Column(nullable=false,length=160) public String modelName;
 @Column(nullable=false,length=500) public String baseUrl;
 @Lob @Column(columnDefinition="LONGTEXT") public String encryptedKey;
 public boolean webEnabled=true;
 public int maxSteps=24;
 public long updatedAt;
 @Version public long version;
}
