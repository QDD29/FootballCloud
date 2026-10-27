package cloud.football.service.simulation;

import cloud.football.persistence.simulation.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Read-only dates from the actual signing event. Wall-clock signedAt is only an event key. */
public final class SimulationContractDates {
 private SimulationContractDates(){}
 public static final class Dates {
  public final Long startAt,endAt,daysRemaining;public final String source,evidenceId;
  Dates(Long start,Long end,long clock,String source,String evidence){this(start,end,clock,source,evidence,ZoneOffset.UTC);}
  Dates(Long start,Long end,long clock,String source,String evidence,ZoneId zone){startAt=start;endAt=end;daysRemaining=end==null?null:ChronoUnit.DAYS.between(Instant.ofEpochMilli(clock).atZone(zone).toLocalDate(),Instant.ofEpochMilli(end).atZone(zone).toLocalDate());this.source=source;evidenceId=evidence;}
 }
 public static Dates resolve(PlayerContract contract,String playingClub,long clock,List<Transfer> transfers,Map<String,List<OfferAsset>> assets,List<LoanAgreement> loans,ZoneId zone){Dates dates=resolve(contract,playingClub,clock,transfers,assets,loans);return new Dates(dates.startAt,dates.endAt,clock,dates.source,dates.evidenceId,zone);}
 public static Dates resolve(PlayerContract contract,String playingClub,long clock,List<Transfer> transfers,Map<String,List<OfferAsset>> assets,List<LoanAgreement> loans){
  if(contract==null||!"ACTIVE".equals(contract.status)||!Objects.equals(contract.clubId,playingClub)||contract.years<1||contract.years>5||contract.signedAt<=0)return unknown(clock);
  Map<Long,Dates> matches=new HashMap<Long,Dates>();
  for(Transfer t:transfers){if(!Objects.equals(t.scenarioId,contract.scenarioId)||t.completedAt<=0)continue;
   boolean main=Objects.equals(t.playerId,contract.playerId)&&Objects.equals(t.toClub,contract.clubId)&&t.recordedAt==contract.signedAt,asset=false;
   List<OfferAsset> rows=assets.get(t.id);if(rows!=null)for(OfferAsset a:rows)if(Objects.equals(a.scenarioId,contract.scenarioId)&&Objects.equals(a.playerId,contract.playerId)&&Objects.equals(a.toClub,contract.clubId)&&a.createdAt==contract.signedAt&&"COMPLETED".equals(a.status))asset=true;
   if(!main&&!asset)continue;long end=Instant.ofEpochMilli(t.completedAt).atZone(ZoneOffset.UTC).plusYears(contract.years).toInstant().toEpochMilli();String source="SIMULATED_TRANSFER_AND_TERM";
   if(main&&"LOAN".equals(t.type)){LoanAgreement found=null;for(LoanAgreement l:loans)if(Objects.equals(l.scenarioId,contract.scenarioId)&&Objects.equals(l.transferId,t.id)&&Objects.equals(l.playerId,contract.playerId))found=l;if(found==null)return unknown(clock);if("ACTIVE".equals(found.status)){if(found.endsAt<=t.completedAt)return unknown(clock);end=Math.min(end,found.endsAt);source="SIMULATED_LOAN_END";}else if(!"BOUGHT_OUT".equals(found.status))continue;}
   Dates d=new Dates(t.completedAt,end,clock,source,t.id);Dates prior=matches.put(t.completedAt,d);if(prior!=null&&!prior.endAt.equals(d.endAt))return unknown(clock);
  }
  return matches.size()==1?matches.values().iterator().next():unknown(clock);
 }
 private static Dates unknown(long clock){return new Dates(null,null,clock,"UNKNOWN",null);}
}
