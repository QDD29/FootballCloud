package cloud.football.persistence.simulation;
import javax.ejb.Stateless;import javax.persistence.*;import java.util.*;
@Stateless public class SimulationRepository {
 @PersistenceContext(unitName="FootballPU") private EntityManager em;
 public Scenario scenario(String id,boolean lock){return lock?em.find(Scenario.class,id,LockModeType.PESSIMISTIC_WRITE):em.find(Scenario.class,id);}
 public SimulationClub club(String id){return em.find(SimulationClub.class,id);}public SimulationPlayer player(String id){return em.find(SimulationPlayer.class,id);}
 public Registration registration(String id){return em.find(Registration.class,id);}public TransferOffer offer(String id){return em.find(TransferOffer.class,id);}
 public TransferOffer lockedOffer(String id){TransferOffer offer=em.find(TransferOffer.class,id);if(offer!=null)em.refresh(offer,LockModeType.PESSIMISTIC_WRITE);return offer;}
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
 public void save(Scenario value){em.persist(value);}
 public void save(SimulationClub value){em.persist(value);}
 public void save(SimulationPlayer value){em.persist(value);}
 public void save(Registration value){em.persist(value);}
 public void save(ClubManager value){em.persist(value);}
 public void save(ShortlistEntry value){em.persist(value);}
 public void save(TransferOffer value){em.persist(value);}
 public void save(Transfer value){em.persist(value);}
 public void save(LoanAgreement value){em.persist(value);}
 public void save(MembershipHistory value){em.persist(value);}
 public void save(TransferEvent value){em.persist(value);}
 public void save(CommandReceipt value){em.persist(value);}
}
