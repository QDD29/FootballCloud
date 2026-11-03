package cloud.football.persistence.simulation;
import javax.ejb.Stateless;import javax.persistence.*;import java.util.*;
@Stateless public class SimulationRepository {
 @PersistenceContext(unitName="FootballPU") private EntityManager em;
 public Scenario scenario(String id,boolean lock){return lock?em.find(Scenario.class,id,LockModeType.PESSIMISTIC_WRITE):em.find(Scenario.class,id);}
 public SimulationClub club(String id){return em.find(SimulationClub.class,id);}public SimulationPlayer player(String id){return em.find(SimulationPlayer.class,id);}
 public Registration registration(String id){return em.find(Registration.class,id);} public Registration lockedRegistration(String id){return em.find(Registration.class,id,LockModeType.PESSIMISTIC_WRITE);}public TransferOffer offer(String id){return em.find(TransferOffer.class,id);}
 public TransferOffer lockedOffer(String id){TransferOffer offer=em.find(TransferOffer.class,id);if(offer!=null)em.refresh(offer,LockModeType.PESSIMISTIC_WRITE);return offer;}
 public ClubManager manager(String club,String user){return em.find(ClubManager.class,club+"|"+user);}public ShortlistEntry shortlist(String id){return em.find(ShortlistEntry.class,id);}
 public CommandReceipt receipt(String id){return em.find(CommandReceipt.class,id);}
 public TradeContext tradeContext(String id){return em.find(TradeContext.class,id);}
 public FinanceAccount finance(String clubId,boolean lock){return lock?em.find(FinanceAccount.class,clubId,LockModeType.PESSIMISTIC_WRITE):em.find(FinanceAccount.class,clubId);}
 public OfferTerms terms(String offerId){return em.find(OfferTerms.class,offerId);}
 public SimulationPlayerProfile profile(String playerId){return em.find(SimulationPlayerProfile.class,playerId);}
 public List<SimulationPlayerProfile> profiles(String scenarioId){return em.createQuery("select p from SimulationPlayerProfile p where p.scenarioId=:s",SimulationPlayerProfile.class).setParameter("s",scenarioId).getResultList();}
 public List<OfferAsset> assets(String transferId){return em.createQuery("select a from OfferAsset a where a.transferId=:t order by a.id",OfferAsset.class).setParameter("t",transferId).getResultList();}
 public List<OfferRevision> revisions(String offerId){return em.createQuery("select v from OfferRevision v where v.offerId=:o order by v.createdAt,v.roundNumber",OfferRevision.class).setParameter("o",offerId).getResultList();}
 public PlayerContract contract(String playerId){return em.find(PlayerContract.class,playerId);}
 public List<PlayerContract> contracts(String scenarioId){return em.createQuery("select c from PlayerContract c where c.scenarioId=:s",PlayerContract.class).setParameter("s",scenarioId).getResultList();}
 public java.math.BigDecimal annualSalaryCommitment(String scenarioId,String clubId){java.math.BigDecimal total=em.createQuery("select sum(coalesce(c.salaryCommitment,c.annualSalary)) from PlayerContract c where c.scenarioId=:s and c.clubId=:c and c.status='ACTIVE'",java.math.BigDecimal.class).setParameter("s",scenarioId).setParameter("c",clubId).getSingleResult();return total==null?java.math.BigDecimal.ZERO:total;}
 public TradeObligation obligation(String id,boolean lock){return lock?em.find(TradeObligation.class,id,LockModeType.PESSIMISTIC_WRITE):em.find(TradeObligation.class,id);}
 public List<TradeObligation> obligations(String scenarioId,String clubId){return em.createQuery("select o from TradeObligation o where o.scenarioId=:s and o.clubId=:c order by o.createdAt,o.sequenceNumber",TradeObligation.class).setParameter("s",scenarioId).setParameter("c",clubId).getResultList();}
 public List<FinanceEntry> financeEntries(String scenarioId,String clubId){return em.createQuery("select e from FinanceEntry e where e.scenarioId=:s and e.clubId=:c order by e.recordedAt desc",FinanceEntry.class).setParameter("s",scenarioId).setParameter("c",clubId).getResultList();}
 public List<TradeClause> clauses(String transferId){return em.createQuery("select c from TradeClause c where c.transferId=:t order by c.id",TradeClause.class).setParameter("t",transferId).getResultList();}
 public List<Scenario> scenarios(List<String> workspaces){if(workspaces.isEmpty())return Collections.emptyList();return em.createQuery("select s from Scenario s where s.workspaceId in :w order by s.name",Scenario.class).setParameter("w",workspaces).getResultList();}
 public List<SimulationClub> clubs(String s){return em.createQuery("select c from SimulationClub c where c.scenarioId=:s order by c.name",SimulationClub.class).setParameter("s",s).getResultList();}
 public List<SimulationPlayer> players(String s){return em.createQuery("select p from SimulationPlayer p where p.scenarioId=:s order by p.displayName",SimulationPlayer.class).setParameter("s",s).getResultList();}
 public List<TransferOffer> offers(String s){return em.createQuery("select o from TransferOffer o where o.scenarioId=:s order by o.id",TransferOffer.class).setParameter("s",s).getResultList();}
 public List<Transfer> transfers(String s){return em.createQuery("select t from Transfer t where t.scenarioId=:s order by t.completedAt desc",Transfer.class).setParameter("s",s).getResultList();}
 public List<TransferEvent> events(String s){return em.createQuery("select e from TransferEvent e where e.scenarioId=:s order by e.recordedAt",TransferEvent.class).setParameter("s",s).getResultList();}
 public List<TransferEvent> offerEvents(String offerId){return em.createQuery("select e from TransferEvent e where e.offerId=:o order by e.recordedAt",TransferEvent.class).setParameter("o",offerId).getResultList();}
 public List<LoanAgreement> loans(String s){return em.createQuery("select l from LoanAgreement l where l.scenarioId=:s and l.status='ACTIVE'",LoanAgreement.class).setParameter("s",s).getResultList();}
 public List<LoanAgreement> loanHistory(String s){return em.createQuery("select l from LoanAgreement l where l.scenarioId=:s order by l.startsAt,l.id",LoanAgreement.class).setParameter("s",s).getResultList();}
 public List<ShortlistEntry> shortlists(String s,String c){return em.createQuery("select l from ShortlistEntry l where l.scenarioId=:s and l.actingClub=:c",ShortlistEntry.class).setParameter("s",s).setParameter("c",c).getResultList();}
 public List<MembershipHistory> history(String s,String p){return em.createQuery("select h from MembershipHistory h where h.scenarioId=:s and h.playerId=:p order by h.validFrom",MembershipHistory.class).setParameter("s",s).setParameter("p",p).getResultList();}
 public void closeHistory(String s,String p,long at){for(MembershipHistory h:history(s,p))if(h.validTo==null){h.validTo=Math.max(at,h.validFrom);if(at<h.validFrom){String note="SYSTEM_CLOCK_CLOSURE:"+java.time.Instant.ofEpochMilli(at);String prior=h.initializationEvidence;String combined=prior==null||prior.isEmpty()?note:prior+" | "+note;if(combined.length()<=1000)h.initializationEvidence=combined;}}}
 public void delete(TransferOffer o){OfferTerms terms=em.find(OfferTerms.class,o.id);if(terms!=null)em.remove(terms);em.remove(o);}public void delete(ShortlistEntry s){em.remove(s);}public void flush(){em.flush();}
 public void save(TrainingSession value){em.persist(value);}
 public void save(TrainingBonus value){em.persist(value);}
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
 public void save(FinanceAccount value){em.persist(value);}
 public void save(FinanceEntry value){em.persist(value);}
 public void save(TradeObligation value){em.persist(value);}
 public void save(OfferTerms value){em.persist(value);}
 public void save(SimulationPlayerProfile value){em.persist(value);}
 public void save(OfferAsset value){em.persist(value);}
 public void save(OfferRevision value){em.persist(value);}
 public void save(PlayerContract value){em.persist(value);}
 public void save(TradeClause value){em.persist(value);}
 public void save(TradeContext value){em.persist(value);}
}
