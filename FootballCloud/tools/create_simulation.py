from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
def write(p,s):
 p=ROOT/p;p.parent.mkdir(parents=True,exist_ok=True)
 if p.exists():raise RuntimeError(str(p))
 p.write_text(s,encoding='utf-8')

entities={
'Scenario':('sim_scenario','''@Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String workspaceId,ownerId;
 @Column(nullable=false,length=150) public String name;
 @Column(nullable=false,length=80) public String catalogPublicationId;
 @Column(length=80) public String gameSnapshotId;
 @Column(nullable=false,length=80) public String identityMappingVersion;
 public long simulationClock; @Version public long version;
 @Column(length=20) public String ruleVersion="SIM_V1";'''),
'SimulationClub':('sim_club','''@Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId;
 @Column(nullable=false,length=160) public String sourceTeamId,name;
 @Column(length=120) public String leagueId,seasonId;'''),
'SimulationPlayer':('sim_player','''@Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId;
 @Column(nullable=false,length=160) public String subjectRef,identityKey,displayName;
 @Column(nullable=false,length=12) public String originType;
 @Column(length=1000) public String evidenceRef;'''),
'Registration':('sim_registration','''@Id @Column(length=80) public String playerId;
 @Column(nullable=false,length=80) public String scenarioId;
 @Column(length=80) public String owningClub,playingClub,activeLoanId,reservedOfferId;
 @Version public long version;'''),
'ClubManager':('sim_club_manager','''@Id @Column(length=180) public String id;
 @Column(nullable=false,length=80) public String scenarioId,clubId,userId;
 public boolean active=true; @Version public long version;'''),
'ShortlistEntry':('sim_shortlist','''@Id @Column(length=180) public String id;
 @Column(nullable=false,length=80) public String scenarioId,actingClub,playerId;
 @Column(length=1000) public String note;'''),
'TransferOffer':('sim_offer','''@Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId,playerId,fromClub,toClub;
 @Column(nullable=false,length=20) public String type,status;
 @Column(precision=18,scale=2) public java.math.BigDecimal fee;
 @Column(length=3) public String currency="GBP";
 public long expiresAt; public Long loanEndAt;
 @Version public long version;'''),
'Transfer':('sim_transfer','''@Id @Column(length=80) public String id;
 @Column(nullable=false,unique=true,length=80) public String offerId;
 @Column(nullable=false,length=80) public String scenarioId,playerId,fromClub,toClub;
 @Column(length=120) public String fromLeague,toLeague;
 @Column(nullable=false,length=20) public String type;
 @Column(precision=18,scale=2) public java.math.BigDecimal fee;
 @Column(length=3) public String currency="GBP";
 public long completedAt,recordedAt;'''),
'LoanAgreement':('sim_loan','''@Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId,playerId,transferId,ownerClub,borrowerClub;
 public long startsAt,endsAt; public Long returnedAt;
 @Column(length=20) public String status;'''),
'MembershipHistory':('sim_membership_history','''@Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId,playerId;
 @Column(length=80) public String owningClub,playingClub,transferRef;
 public long validFrom;public Long validTo;
 @Column(length=30) public String reason;'''),
'TransferEvent':('sim_event','''@Id @Column(length=80) public String id;
 @Column(nullable=false,length=80) public String scenarioId;
 @Column(length=80) public String offerId,transferId,playerId,actorId,actingClub,requestId;
 @Column(length=30) public String beforeState,afterState,operation;
 @Column(length=1000) public String reason;
 public long simulationTime,recordedAt;'''),
'CommandReceipt':('sim_command_receipt','''@Id @Column(length=64) public String id;
 @Column(nullable=false,length=80) public String actorId,scenarioId;
 @Column(nullable=false,length=80) public String commandType,idempotencyKey;
 @Column(nullable=false,length=64) public String requestHash;
 @Lob @Column(columnDefinition="LONGTEXT") public String responseJson;
 public int responseStatus; public long recordedAt;''')}
for name,(table,fields) in entities.items():write('football-persistence/src/main/java/cloud/football/persistence/simulation/'+name+'.java','package cloud.football.persistence.simulation;\nimport javax.persistence.*;\n@Entity @Table(name="'+table+'") public class '+name+' {\n '+fields+'\n}\n')

write('football-persistence/src/main/java/cloud/football/persistence/simulation/SimulationRepository.java','''package cloud.football.persistence.simulation;
import javax.ejb.Stateless;import javax.persistence.*;import java.util.*;
@Stateless public class SimulationRepository {
 @PersistenceContext(unitName="FootballPU") private EntityManager em;
 public Scenario scenario(String id,boolean lock){return lock?em.find(Scenario.class,id,LockModeType.PESSIMISTIC_WRITE):em.find(Scenario.class,id);}
 public SimulationClub club(String id){return em.find(SimulationClub.class,id);}public SimulationPlayer player(String id){return em.find(SimulationPlayer.class,id);}
 public Registration registration(String id){return em.find(Registration.class,id);}public TransferOffer offer(String id){return em.find(TransferOffer.class,id);}
 public ClubManager manager(String club,String user){return em.find(ClubManager.class,club+"|"+user);}public ShortlistEntry shortlist(String id){return em.find(ShortlistEntry.class,id);}
 public CommandReceipt receipt(String id){return em.find(CommandReceipt.class,id);}
 public List<Scenario> scenarios(List<String> workspaces){if(workspaces.isEmpty())return Collections.emptyList();return em.createQuery("select s from Scenario s where s.workspaceId in :w order by s.name",Scenario.class).setParameter("w",workspaces).getResultList();}
 public List<SimulationClub> clubs(String s){return em.createQuery("select c from SimulationClub c where c.scenarioId=:s order by c.name",SimulationClub.class).setParameter("s",s).getResultList();}
 public List<SimulationPlayer> players(String s){return em.createQuery("select p from SimulationPlayer p where p.scenarioId=:s order by p.displayName",SimulationPlayer.class).setParameter("s",s).getResultList();}
 public List<TransferOffer> offers(String s){return em.createQuery("select o from TransferOffer o where o.scenarioId=:s order by o.id",TransferOffer.class).setParameter("s",s).getResultList();}
 public List<Transfer> transfers(String s){return em.createQuery("select t from Transfer t where t.scenarioId=:s order by t.completedAt desc",Transfer.class).setParameter("s",s).getResultList();}
 public List<TransferEvent> events(String s){return em.createQuery("select e from TransferEvent e where e.scenarioId=:s order by e.recordedAt",TransferEvent.class).setParameter("s",s).getResultList();}
 public List<LoanAgreement> loans(String s){return em.createQuery("select l from LoanAgreement l where l.scenarioId=:s and l.status='ACTIVE'",LoanAgreement.class).setParameter("s",s).getResultList();}
 public List<ShortlistEntry> shortlists(String s,String c){return em.createQuery("select l from ShortlistEntry l where l.scenarioId=:s and l.actingClub=:c",ShortlistEntry.class).setParameter("s",s).setParameter("c",c).getResultList();}
 public List<MembershipHistory> history(String s,String p){return em.createQuery("select h from MembershipHistory h where h.scenarioId=:s and h.playerId=:p order by h.validFrom",MembershipHistory.class).setParameter("s",s).setParameter("p",p).getResultList();}
 public void closeHistory(String s,String p,long at){for(MembershipHistory h:history(s,p))if(h.validTo==null)h.validTo=at;}
 public void delete(TransferOffer o){em.remove(o);}public void delete(ShortlistEntry s){em.remove(s);}public void flush(){em.flush();}
''' + ''.join(' public void save('+n+' value){em.persist(value);}\n' for n in entities) + '}\n')

write('football-domain/src/main/java/cloud/football/domain/simulation/TransferRules.java','''package cloud.football.domain.simulation;
import java.math.BigDecimal;import java.time.Instant;import java.util.*;import cloud.football.domain.DomainException;
public final class TransferRules {
 private TransferRules(){}
 public static long instant(String value){try{return Instant.parse(value).toEpochMilli();}catch(Exception e){throw new DomainException("INVALID_INPUT","时间须为带Z的ISO-8601 UTC时间");}}
 public static BigDecimal fee(String text){try{BigDecimal n=new BigDecimal(text);if(n.signum()<0||n.scale()>2||n.precision()-n.scale()>16)throw new NumberFormatException();return n.setScale(2);}catch(Exception e){throw new DomainException("INVALID_INPUT","费用须为非负GBP金额，最多两位小数");}}
 public static void state(String actual,String... allowed){if(!Arrays.asList(allowed).contains(actual))throw new DomainException("TRANSFER_STATE_CONFLICT","当前状态"+actual+"不允许此操作");}
 public static void version(long actual,long expected){if(actual!=expected)throw new DomainException("VERSION_CONFLICT","版本已变化，请刷新");}
 public static void ownership(String from,String current,String loan,String reserved,String offer){if(current==null)throw new DomainException("UNKNOWN_MEMBERSHIP","模拟初始归属待确认");if(!from.equals(current))throw new DomainException("OWNERSHIP_CHANGED","模拟归属已变化");if(loan!=null)throw new DomainException("ACTIVE_LOAN","活跃租借不能再交易");if(reserved!=null&&!reserved.equals(offer))throw new DomainException("PLAYER_RESERVED","球员已被其他接受报价占用");}
 public static void terms(String type,BigDecimal fee,long expires,Long loanEnd,long now){if(!Arrays.asList("PERMANENT","LOAN").contains(type))throw new DomainException("INVALID_INPUT","交易类型无效");if(fee==null)throw new DomainException("INVALID_INPUT","提交前须填写模拟费用");if(expires<=now)throw new DomainException("TRANSFER_STATE_CONFLICT","报价已到期");if("LOAN".equals(type)&&(loanEnd==null||loanEnd<=now))throw new DomainException("INVALID_INPUT","租借结束时间须晚于成交时间");}
 public static void clock(long current,long next){if(next<=current)throw new DomainException("INVALID_INPUT","模拟时间必须向前推进");}
}
''')
write('football-domain/src/test/java/cloud/football/domain/simulation/TransferRulesTest.java','''package cloud.football.domain.simulation;
import org.junit.Test;import static org.junit.Assert.*;import java.math.BigDecimal;
public class TransferRulesTest {
 @Test public void explicitFreeFee(){assertEquals(new BigDecimal("0.00"),TransferRules.fee("0"));}
 @Test(expected=cloud.football.domain.DomainException.class)public void refusesNegative(){TransferRules.fee("-1");}
 @Test(expected=cloud.football.domain.DomainException.class)public void refusesFractionalPence(){TransferRules.fee("1.001");}
 @Test(expected=cloud.football.domain.DomainException.class)public void refusesReserved(){TransferRules.ownership("a","a",null,"other","offer");}
 @Test(expected=cloud.football.domain.DomainException.class)public void refusesLoanResale(){TransferRules.ownership("a","a","loan",null,"offer");}
 @Test(expected=cloud.football.domain.DomainException.class)public void draftCannotComplete(){TransferRules.state("DRAFT","ACCEPTED");}
 @Test(expected=cloud.football.domain.DomainException.class)public void refusesRewind(){TransferRules.clock(100,99);}
 @Test(expected=cloud.football.domain.DomainException.class)public void rejectsUnknownOwnership(){TransferRules.ownership("a",null,null,null,"offer");}
}
''')
print('Simulation entities and rules written')
